package mchorse.bbs_mod.pov.hand;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Coordinates 3D world-space stencil picking, visual gizmo capture, and viewport click handling
 * for POV hands and attached bodyparts across both main and secondary film preview panes.
 */
public class PovHandPicking
{
    /**
     * Returns whether world-space POV hand/bodypart picking and gizmos are active for the focused
     * viewport of {@code panel}.
     */
    public static boolean isPovGizmoActive(UIProjectPanel panel)
    {
        if (panel == null
            || panel.getData() == null
            || panel.getController() == null
            || panel.povEditor == null
            || !panel.isPovEditorSelected()
            || panel.getReplay() == null
            || panel.isFlying())
        {
            return false;
        }

        UIProjectController controller = panel.getController();
        Character replay = panel.getReplay();
        IEntity entity = controller.getCurrentEntity();

        boolean worldSpaceActive = controller.editorController != null
            && controller.editorController.isWorldSpacePovHandsActiveInFocusedPane(replay, entity);
        boolean recording = BBSModClient.getVideoRecorder().isRecording();

        return shouldAllowGizmo(worldSpaceActive, recording);
    }


    public static boolean shouldAllowGizmo(boolean worldSpaceActive, boolean recording)
    {
        return worldSpaceActive && !recording;
    }


    /**
     * Renders the active replay's POV hands, bodyparts, and gizmo handles into {@code stencilMap}
     * in 3D world space.
     */
    public static void renderStencil(UIProjectController controller, WorldRenderContext renderContext, StencilMap stencilMap)
    {
        if (controller == null || !isPovGizmoActive(controller.panel))
        {
            return;
        }

        Character replay = controller.panel.getReplay();
        IEntity entity = controller.getCurrentEntity();

        if (replay == null || entity == null)
        {
            return;
        }

        UIContext uiContext = controller.getContext();
        float transition = controller.isPlaying() ? renderContext.tickCounter().getTickDelta(false) : (uiContext == null ? 0F : uiContext.getTransition());
        float cursor = controller.panel.getKeyframeCursor(transition);
        PovClip activeClip = PovCameraClips.getActivePovClip(controller.panel.getData().camera, (int) Math.floor(cursor));
        boolean cameraShake = activeClip == null || activeClip.cameraShake.get();
        Matrix4f gizmoView = new Matrix4f(RenderSystem.getModelViewMatrix())
            .mul(renderContext.matrixStack().peek().getPositionMatrix());

        PovHandRenderer.renderWorldSpace(
            renderContext,
            replay,
            entity,
            replay.getTick(cursor),
            transition,
            !controller.isPlaying(),
            cameraShake,
            stencilMap,
            (baseMatrix) ->
            {
                if (UIBaseMenu.shouldRenderAxes() && controller.panel.isPovEditorSelected())
                {
                    renderGizmoIntoStack(controller.panel, true, gizmoView, controller.panel.lastProjection, baseMatrix);
                }
            }
        );
    }


    /**
     * Captures the visual gizmo placement in 3D world space while {@link PovHandMatrices} holds
     * the live matrices rendered by {@link PovHandRenderer#renderWorldSpace}.
     */
    public static boolean captureWorldVisualGizmo(UIProjectPanel panel, Matrix4f gizmoView, Matrix4f baseMatrix)
    {
        if (!isPovGizmoActive(panel) || !UIBaseMenu.shouldRenderAxes())
        {
            return false;
        }

        return renderGizmoIntoStack(panel, false, gizmoView, panel.lastProjection, baseMatrix);
    }


    private static boolean renderGizmoIntoStack(UIProjectPanel panel, boolean stencil, Matrix4f gizmoView, Matrix4f projection, Matrix4f worldBaseMatrix)
    {
        if (panel.povEditor == null)
        {
            return false;
        }

        UIPropTransform editable = panel.povEditor.getEditableTransform();

        if (editable == null)
        {
            return false;
        }

        Pair<String, TransformSpace> target = panel.povEditor.getSelectedTargetBone();
        TransformSpace space = target != null ? target.b : editable.getSpace();
        Matrix4f matrix = PovBodyPartGizmoDrag.resolveWorldDisplayMatrix(panel, space, projection, worldBaseMatrix);

        if (matrix == null)
        {
            return false;
        }

        MatrixStack stack = new MatrixStack();

        stack.push();
        MatrixStackUtils.multiply(stack, MatrixStackUtils.stripScale(matrix));
        Gizmo.INSTANCE.reorientForSpace(stack, space, gizmoView, new Matrix3f());

        if (stencil)
        {
            if (!UIBaseMenu.isHideGizmoHeld())
            {
                Gizmo.INSTANCE.renderStencil(stack);
            }
        }
        else
        {
            Gizmo.INSTANCE.captureVisual(stack);
        }

        stack.pop();

        return true;
    }


    /**
     * Starts a POV gizmo drag when {@link UIPovEditor} is active in {@link UIProjectController#CAMERA_MODE_POV}.
     */
    public static boolean startGizmo(UIProjectPanel panel, UIContext context, int stencilIndex, float transition)
    {
        if (!isPovGizmoActive(panel) || !panel.isPovEditorSelected() || panel.povEditor == null)
        {
            return false;
        }

        UIPropTransform transform = panel.povEditor.getEditableTransform();

        if (transform == null)
        {
            return false;
        }

        Area viewport = panel.preview.getViewport();
        GizmoDrag drag = PovBodyPartGizmoDrag.build(panel, viewport, transform, transition);

        return Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, transform, drag);
    }


    /**
     * Handles a viewport click that picked a POV hand bone or attached POV bodypart.
     */
    public static boolean pickViewportForm(UIProjectPanel panel, UIContext context, Form form, String bone)
    {
        if (!isPovGizmoActive(panel) || Window.isAltPressed() || form == null)
        {
            return false;
        }

        boolean select = context.mouseButton == 0 || (context.mouseButton == 2 && Window.isCtrlPressed());
        boolean insert = context.mouseButton == 1;

        if (!select && !insert)
        {
            return false;
        }

        return panel.povEditor.pickFormFromViewport(form, bone, insert);
    }


    /**
     * Configures hotkey drag on the active {@link UIPovEditor} transform.
     */
    public static void configureHotkeyDrag(UIProjectPanel panel, UIContext context)
    {
        if (!isPovGizmoActive(panel) || !panel.isPovEditorSelected() || panel.povEditor == null)
        {
            return;
        }

        UIPropTransform transform = panel.povEditor.getEditableTransform();

        if (transform == null)
        {
            return;
        }

        float transition = context == null ? 0F : context.getTransition();

        transform.hotkeyDrag(() -> PovBodyPartGizmoDrag.build(panel, panel.preview.getViewport(), transform, transition));
    }
}
