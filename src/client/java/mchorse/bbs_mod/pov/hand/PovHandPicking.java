package mchorse.bbs_mod.pov.hand;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.pov.camera.PovFirstPersonModel;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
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
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * Coordinates stencil picking, visual gizmo capture, and viewport click handling for first-person
 * POV hands and attached bodyparts when {@link UIFilmController#CAMERA_MODE_POV} is active.
 */
public class PovHandPicking
{
    /**
     * Returns whether first-person POV hand/bodypart picking and gizmos are active in {@code panel}.
     */
    public static boolean isPovGizmoActive(UIFilmPanel panel)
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

        if (PovFirstPersonModel.shouldSuppressFloatingHands(0F))
        {
            return false;
        }

        int mode = panel.getController().getPovMode();

        if (mode == UIFilmController.CAMERA_MODE_POV)
        {
            return true;
        }

        if (mode == UIFilmController.CAMERA_MODE_CAMERA)
        {
            float cursor = panel.getCursor();
            PovClip activeClip = PovCameraClips.getActivePovClip(panel.getData().camera, (int) Math.floor(cursor));

            return activeClip != null
                && activeClip.isHandsActive(cursor - activeClip.tick.get())
                && PovCameraClips.resolveReplay(panel.getData(), activeClip) == panel.getReplay();
        }

        return false;
    }


    /**
     * Returns the projection matrix matching the POV hand pass when POV gizmos are active, or {@code null}.
     */
    public static Matrix4f getActiveProjection(UIFilmPanel panel)
    {
        return isPovGizmoActive(panel) && panel.povEditor.getEditableTransform() != null
            ? PovHandRenderer.createHandProjection(PovHandRenderer.getGameAspect())
            : null;
    }


    /**
     * Renders the active replay's POV hands, bodyparts, and gizmo handles into {@code stencilMap}.
     */
    public static void renderStencil(UIFilmController controller, WorldRenderContext renderContext, StencilMap stencilMap)
    {
        if (controller == null || !isPovGizmoActive(controller.panel))
        {
            return;
        }

        Replay replay = controller.panel.getReplay();
        IEntity entity = controller.getCurrentEntity();

        if (replay == null)
        {
            return;
        }

        UIContext uiContext = controller.getContext();
        float transition = controller.isPlaying() ? renderContext.tickCounter().getTickDelta(false) : (uiContext == null ? 0F : uiContext.getTransition());
        float cursor = controller.panel.getKeyframeCursor(transition);
        Camera cam = renderContext.camera();
        VertexConsumerProvider.Immediate consumers = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4fStack mvStack = RenderSystem.getModelViewStack();

        RenderSystem.setProjectionMatrix(PovHandRenderer.createHandProjection(PovHandRenderer.getGameAspect()), VertexSorter.BY_Z);
        mvStack.pushMatrix();
        mvStack.identity();
        RenderSystem.applyModelViewMatrix();

        MatrixStack handStack = new MatrixStack();

        PovHandRenderer.setRenderingStencil(true);

        try
        {
            PovHandRenderer.renderInContext(
                replay,
                entity,
                replay.getTick(cursor),
                transition,
                handStack,
                consumers,
                LightmapTextureManager.MAX_LIGHT_COORDINATE,
                cam.getYaw(),
                cam.getPitch(),
                stencilMap
            );
            consumers.draw();

            if (UIBaseMenu.shouldRenderAxes() && controller.panel.isPovEditorSelected())
            {
                renderGizmoIntoStack(controller.panel, handStack, true);
            }
        }
        finally
        {
            PovHandRenderer.setRenderingStencil(false);
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        }
    }


    /**
     * Captures the visual gizmo placement in {@code 70°} hand space when {@code UIPovEditor}
     * is editing in {@link UIFilmController#CAMERA_MODE_POV}.
     */
    public static boolean captureVisualGizmo(UIFilmPanel panel)
    {
        if (!isPovGizmoActive(panel) || !panel.isPovEditorSelected() || !UIBaseMenu.shouldRenderAxes())
        {
            return false;
        }

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4fStack mvStack = RenderSystem.getModelViewStack();

        RenderSystem.setProjectionMatrix(PovHandRenderer.createHandProjection(PovHandRenderer.getGameAspect()), VertexSorter.BY_Z);
        mvStack.pushMatrix();
        mvStack.identity();
        RenderSystem.applyModelViewMatrix();

        try
        {
            return renderGizmoIntoStack(panel, new MatrixStack(), false);
        }
        finally
        {
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        }
    }


    private static boolean renderGizmoIntoStack(UIFilmPanel panel, MatrixStack stack, boolean stencil)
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
        Matrix4f matrix = PovBodyPartGizmoDrag.resolveDisplayMatrix(panel, space);

        if (matrix == null)
        {
            return false;
        }

        stack.push();
        MatrixStackUtils.multiply(stack, MatrixStackUtils.stripScale(matrix));
        Gizmo.INSTANCE.reorientForSpace(stack, space, new Matrix4f(), new Matrix3f());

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
     * Starts a POV gizmo drag when {@link UIPovEditor} is active in {@link UIFilmController#CAMERA_MODE_POV}.
     */
    public static boolean startGizmo(UIFilmPanel panel, UIContext context, int stencilIndex, float transition)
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
    public static boolean pickViewportForm(UIFilmPanel panel, UIContext context, Form form, String bone)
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
    public static void configureHotkeyDrag(UIFilmPanel panel, UIContext context)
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
