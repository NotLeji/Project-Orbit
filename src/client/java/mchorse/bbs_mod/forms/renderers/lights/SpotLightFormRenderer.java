package mchorse.bbs_mod.forms.renderers.lights;

import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.LightIcons;
import mchorse.bbs_mod.lezylight.render.LightGuide;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import net.minecraft.client.render.BufferBuilder;
import org.joml.Matrix4f;

/**
 * Gizmo and grab-handle renderer for {@link SpotLightForm}.
 */
public class SpotLightFormRenderer extends LightFormRenderer<SpotLightForm>
{
    private static void cone(BufferBuilder buffer, Matrix4f matrix, float length, float angleDegrees,
        float r, float g, float b, float a)
    {
        float radius = (float) (Math.tan(Math.toRadians(angleDegrees * 0.5F)) * length);

        circle(buffer, matrix, 0F, 0F, length, radius, 1F, 0F, 0F, 0F, 1F, 0F, r, g, b, a);

        line(buffer, matrix, 0F, 0F, 0F, radius, 0F, length, r, g, b, a);
        line(buffer, matrix, 0F, 0F, 0F, -radius, 0F, length, r, g, b, a);
        line(buffer, matrix, 0F, 0F, 0F, 0F, radius, length, r, g, b, a);
        line(buffer, matrix, 0F, 0F, 0F, 0F, -radius, length, r, g, b, a);
    }


    public SpotLightFormRenderer(SpotLightForm form)
    {
        super(form);
    }


    @Override
    protected Icon icon()
    {
        return LightIcons.SPOT;
    }


    @Override
    protected void buildGizmo(BufferBuilder buffer, Matrix4f matrix, float r, float g, float b, float a)
    {
        float length = Math.min(this.form.range.get(), 12F);

        cone(buffer, matrix, length, this.form.angle.get(), r, g, b, a);
        cone(buffer, matrix, length, this.form.effectiveInnerAngle(), r, g, b, a * 0.35F);
    }


    @Override
    protected void buildGrabHandles(BufferBuilder buffer, Matrix4f matrix, FormRenderingContext context)
    {
        float length = Math.min(this.form.range.get(), 12F);
        float grab = LightGuide.grabThickness(length);
        float outerR = (float) (Math.tan(Math.toRadians(this.form.angle.get() * 0.5F)) * length);
        int index = context.getPickingIndex();

        LightGuide.ringZ(buffer, matrix, 0F, 0F, length, outerR, grab, stencilR(index), stencilG(index), stencilB(index), 1F);
        context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_RADIUS);

        float inner = this.form.effectiveInnerAngle();

        if (inner < this.form.angle.get())
        {
            float innerR = (float) (Math.tan(Math.toRadians(inner * 0.5F)) * length);

            index = context.getPickingIndex();
            LightGuide.ringZ(buffer, matrix, 0F, 0F, length, innerR, grab, stencilR(index), stencilG(index), stencilB(index), 1F);
            context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_INNER);
        }

        index = context.getPickingIndex();
        LightGuide.discZ(buffer, matrix, 0F, 0F, length, Math.max(length * 0.1F, 0.05F),
            stencilR(index), stencilG(index), stencilB(index), 1F);
        context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_RANGE);
    }
}
