package mchorse.bbs_mod.forms.renderers.lights;

import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.LightIcons;
import mchorse.bbs_mod.lezylight.render.LightGuide;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import net.minecraft.client.render.BufferBuilder;
import org.joml.Matrix4f;

/**
 * Gizmo and grab-handle renderer for {@link PointLightForm}.
 */
public class PointLightFormRenderer extends LightFormRenderer<PointLightForm>
{
    public PointLightFormRenderer(PointLightForm form)
    {
        super(form);
    }


    @Override
    protected Icon icon()
    {
        return LightIcons.POINT;
    }


    @Override
    protected void buildGizmo(BufferBuilder buffer, Matrix4f matrix, float r, float g, float b, float a)
    {
        float radius = Math.max(Light.capSourceRadius(this.form.sourceRadius.get(), this.form.range.get()), 0.15F);

        LightGuide.sphere(buffer, matrix, 0F, 0F, 0F, radius, r, g, b, a);

        float inner = radius * 1.4F;
        float outer = radius * 2.6F;

        LightGuide.wireLine(buffer, matrix, inner, 0F, 0F, outer, 0F, 0F, r, g, b, a);
        LightGuide.wireLine(buffer, matrix, -inner, 0F, 0F, -outer, 0F, 0F, r, g, b, a);
        LightGuide.wireLine(buffer, matrix, 0F, inner, 0F, 0F, outer, 0F, r, g, b, a);
        LightGuide.wireLine(buffer, matrix, 0F, -inner, 0F, 0F, -outer, 0F, r, g, b, a);
        LightGuide.wireLine(buffer, matrix, 0F, 0F, inner, 0F, 0F, outer, r, g, b, a);
        LightGuide.wireLine(buffer, matrix, 0F, 0F, -inner, 0F, 0F, -outer, r, g, b, a);
    }


    @Override
    protected void buildGrabHandles(BufferBuilder buffer, Matrix4f matrix, FormRenderingContext context)
    {
        float radius = Math.max(Light.capSourceRadius(this.form.sourceRadius.get(), this.form.range.get()), 0.15F);

        this.sphereGrabHandles(buffer, matrix, context, radius, LightGuide.grabThickness(radius), LightGuideDrag.HANDLE_RADIUS);
    }
}
