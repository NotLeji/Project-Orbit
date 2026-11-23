package mchorse.bbs_mod.pov.hand;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.client.BBSRendering;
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
     * Returns whether first-person POV hand/bodypart picking and gizmos are active in {@code panel}
     * (either in 1P 70-degree hand space or in 3D world space for dual-preview secondary panes).
     */
    public static boolean isPovGizmoActive(UIFilmPanel panel)
    {
        return isScreenSpacePovGizmoActive(panel) || isWorldSpacePovGizmoActive(panel);
    }


    /**
     * Returns whether POV hand gizmos are active in the {@code 70°} screen-space hand pass.
     */
    public static boolean isScreenSpacePovGizmoActive(UIFilmPanel panel)
    {
        if (!hasEditablePovState(panel) || PovFirstPersonModel.shouldSuppressFloatingHands(0F))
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
     * Returns whether POV hand gizmos are active in 3D world space (Camera 2 / secondary pane
     * displaying world-space POV hands while the other dual-preview pane shows POV).
     */
    public static boolean isWorldSpacePovGizmoActive(UIFilmPanel panel)
    {
        if (!hasEditablePovState(panel) || isScreenSpacePovGizmoActive(panel) || !BBSRendering.isDualPreviewActive())
        {
            return false;
        }

        UIFilmController controller = panel.getController();
        Replay replay = panel.getReplay();
        IEntity entity = controller.getCurrentEntity();

        return controller.editorController != null
            && controller.editorController.isWorldSpacePovHandsActiveInFocusedPane(replay, entity);
    }


    private static boolean hasEditablePovState(UIFilmPanel panel)
    {
        return panel != null
            && panel.getData() != null
            && panel.getController() != null
            && panel.povEditor != null
            && panel.isPovEditorSelected()
            && panel.getReplay() != null
            && !panel.isFlying();
    }


    /**
     * Returns the projection matrix matching the {@code 70°} screen-space POV hand pass, or {@code null}
     * (so world-space POV gizmos in Camera 2 use the scene camera projection).
     */
    public static Matrix4f getActiveProjection(UIFilmPanel panel)
    {
        return isScreenSpacePovGizmoActive(panel) && panel.povEditor.getEditableTransform() != null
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

        if (isWorldSpacePovGizmoActive(controller.panel))
        {
            if (entity == null)
            {
                return;
            }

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
                        renderGizmoIntoStack(controller.panel, new MatrixStack(), true, gizmoView, controller.panel.lastProjection, baseMatrix);
                    }
                }
            );

            return;
        }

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
                renderGizmoIntoStack(controller.panel, handStack, true, null, null, null);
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
     * is editing in {@link UIFilmController#CAMERA_MODE_POV} or an active POV clip.
     */
    public static boolean captureVisualGizmo(UIFilmPanel panel)
    {
        if (!isScreenSpacePovGizmoActive(panel) || !panel.isPovEditorSelected() || !UIBaseMenu.shouldRenderAxes())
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
            return renderGizmoIntoStack(panel, new MatrixStack(), false, null, null, null);
        }
        finally
        {
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        }
    }


    /**
     * Captures the visual gizmo placement in 3D world space while {@link PovHandMatrices} holds
     * the live matrices rendered by {@link PovHandRenderer#renderWorldSpace}.
     */
    public static boolean captureWorldVisualGizmo(UIFilmPanel panel, Matrix4f gizmoView, Matrix4f baseMatrix)
    {
        if (!isWorldSpacePovGizmoActive(panel) || !panel.isPovEditorSelected() || !UIBaseMenu.shouldRenderAxes())
        {
            return false;
        }

        return renderGizmoIntoStack(panel, new MatrixStack(), false, gizmoView, panel.lastProjection, baseMatrix);
    }


    private static boolean renderGizmoIntoStack(UIFilmPanel panel, MatrixStack stack, boolean stencil, Matrix4f gizmoView, Matrix4f projection, Matrix4f worldBaseMatrix)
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
        Matrix4f matrix = worldBaseMatrix != null
            ? PovBodyPartGizmoDrag.resolveWorldDisplayMatrix(panel, space, projection, worldBaseMatrix)
            : PovBodyPartGizmoDrag.resolveDisplayMatrix(panel, space);

        if (matrix == null)
        {
            return false;
        }

        stack.push();
        MatrixStackUtils.multiply(stack, MatrixStackUtils.stripScale(matrix));
        Gizmo.INSTANCE.reorientForSpace(stack, space, worldBaseMatrix != null ? gizmoView : new Matrix4f(), new Matrix3f());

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
