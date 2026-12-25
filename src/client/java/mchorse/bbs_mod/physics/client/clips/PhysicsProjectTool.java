package mchorse.bbs_mod.physics.client.clips;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.api.client.editor.ProjectEditorTool;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.film.ProjectControllerContext;
import mchorse.bbs_mod.film.ProjectTarget;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.util.math.MatrixStack;
import mchorse.bbs_mod.physics.actions.ImpulseActionClip;

/** Move and radius tools share the film controller's lifecycle and undo context. */
public final class PhysicsProjectTool extends ProjectEditorTool
{
    private final UIProjectController controller;
    private final ImpulseGizmo gizmo;
    private final ImpulseRadiusHandle radius;

    public PhysicsProjectTool(UIProjectController controller)
    {
        this.controller = controller;
        this.gizmo = new ImpulseGizmo(controller.panel);
        this.radius = new ImpulseRadiusHandle(controller);
        this.add(this.gizmo, this.radius);
        this.setVisible(false);
    }

    @Override
    public ProjectTarget target(ProjectTarget original)
    {
        ImpulseActionClip clip = ImpulseGizmo.selected(this.controller.panel);

        return clip == null ? null : this.gizmo.select(clip);
    }

    @Override
    public Boolean startGizmo(UIContext context, int stencilIndex)
    {
        ImpulseActionClip clip = ImpulseGizmo.selected(this.controller.panel);

        if (clip == null)
        {
            return null;
        }

        this.gizmo.select(clip);

        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(this.controller.panel.getCamera(), this.controller.panel.preview.getViewport());

        return !this.controller.panel.isFlying() && drag != null
            && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.gizmo, drag) && this.gizmo.isEditing();
    }

    @Override
    public boolean click(UIContext context)
    {
        return this.radius.click(context);
    }

    @Override
    public boolean release(UIContext context)
    {
        return this.radius.release(context);
    }

    @Override
    public boolean key(UIContext context)
    {
        return this.radius.key(context);
    }

    @Override
    public void updateTool(UIContext context)
    {
        this.radius.update(context);
    }

    @Override
    public void renderTool(WorldRenderContext context)
    {
        this.radius.render(context);
    }

    @Override
    public void stopTool()
    {
        this.radius.finish(false);
    }

    public static boolean drawGizmo(ProjectControllerContext context, StencilMap stencil, MatrixStack stack)
    {
        String target = context.gizmoTarget.bone();

        if (target == null || !target.startsWith(ImpulseGizmo.TARGET_PREFIX) || context.replay == null)
        {
            return false;
        }

        for (ImpulseActionClip clip : context.replay.actions.getClips(ImpulseActionClip.class))
        {
            if (!target.equals(ImpulseGizmo.TARGET_PREFIX + clip.getId()))
            {
                continue;
            }

            Point point = clip.point.get();

            stack.push();

            try
            {
                stack.translate(point.x - context.camera.getPos().x, point.y - context.camera.getPos().y, point.z - context.camera.getPos().z);

                if (stencil == null)
                {
                    Gizmo.INSTANCE.captureVisual(stack, ImpulseGizmo.MASK);
                }
                else
                {
                    Gizmo.INSTANCE.renderStencil(stack, ImpulseGizmo.MASK);
                }
            }
            finally
            {
                stack.pop();
            }

            RenderSystem.enableDepthTest();

            return true;
        }

        return true;
    }
}
