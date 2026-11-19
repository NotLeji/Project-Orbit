package mchorse.bbs_mod.forms.renderers.lights;

import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.LightIcons;
import mchorse.bbs_mod.lezylight.render.LightGuide;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import net.minecraft.client.render.BufferBuilder;
import org.joml.Matrix4f;

/**
 * Gizmo and grab-handle renderer for {@link AreaLightForm}.
 */
public class AreaLightFormRenderer extends LightFormRenderer<AreaLightForm>
{
    public AreaLightFormRenderer(AreaLightForm form)
    {
        super(form);
    }


    @Override
    protected Icon icon()
    {
        return LightIcons.AREA;
    }


    @Override
    protected void buildGizmo(BufferBuilder buffer, Matrix4f matrix, float r, float g, float b, float a)
    {
        float w = this.form.width.get();
        float h = this.form.height.get();
        float hw = w * 0.5F;
        float hh = h * 0.5F;

        switch (this.form.getShape())
        {
            case RECT:
                line(buffer, matrix, -hw, -hh, 0F, hw, -hh, 0F, r, g, b, a);
                line(buffer, matrix, hw, -hh, 0F, hw, hh, 0F, r, g, b, a);
                line(buffer, matrix, hw, hh, 0F, -hw, hh, 0F, r, g, b, a);
                line(buffer, matrix, -hw, hh, 0F, -hw, -hh, 0F, r, g, b, a);
                break;

            case DISC:
                circle(buffer, matrix, 0F, 0F, 0F, hw, 1F, 0F, 0F, 0F, 1F, 0F, r, g, b, a);
                break;

            case TUBE:
            {
                float t = this.form.thickness.get() * 0.5F;

                circle(buffer, matrix, -hw, 0F, 0F, t, 0F, 1F, 0F, 0F, 0F, 1F, r, g, b, a);
                circle(buffer, matrix, hw, 0F, 0F, t, 0F, 1F, 0F, 0F, 0F, 1F, r, g, b, a);
                line(buffer, matrix, -hw, t, 0F, hw, t, 0F, r, g, b, a);
                line(buffer, matrix, -hw, -t, 0F, hw, -t, 0F, r, g, b, a);
                line(buffer, matrix, -hw, 0F, t, hw, 0F, t, r, g, b, a);
                line(buffer, matrix, -hw, 0F, -t, hw, 0F, -t, r, g, b, a);
                break;
            }

            case SPHERE:
            default:
                sphere(buffer, matrix, 0F, 0F, 0F, hw, r, g, b, a);
                break;
        }

        if (this.form.getShape() != AreaLightForm.Shape.SPHERE)
        {
            float len = Math.min(this.form.range.get() * 0.25F, Math.max(w, h) * 1.5F);
            float tip = len * 0.15F;

            line(buffer, matrix, 0F, 0F, 0F, 0F, 0F, len, r, g, b, a);
            line(buffer, matrix, 0F, 0F, len, tip, 0F, len - tip, r, g, b, a);
            line(buffer, matrix, 0F, 0F, len, -tip, 0F, len - tip, r, g, b, a);
            line(buffer, matrix, 0F, 0F, len, 0F, tip, len - tip, r, g, b, a);
            line(buffer, matrix, 0F, 0F, len, 0F, -tip, len - tip, r, g, b, a);

            if (this.form.twoSided.get())
            {
                line(buffer, matrix, 0F, 0F, 0F, 0F, 0F, -len * 0.5F, r, g, b, a * 0.5F);
            }

            float reach = Math.min(this.form.range.get(), 12F);

            if (reach > len)
            {
                line(buffer, matrix, 0F, 0F, len, 0F, 0F, reach, r, g, b, a * 0.35F);
            }

            circle(buffer, matrix, 0F, 0F, reach, Math.max(reach * 0.008F, 0.04F),
                1F, 0F, 0F, 0F, 1F, 0F, r, g, b, a * 0.35F);
        }
    }


    @Override
    protected void buildGrabHandles(BufferBuilder buffer, Matrix4f matrix, FormRenderingContext context)
    {
        float w = this.form.width.get();
        float h = this.form.height.get();
        float hw = w * 0.5F;
        float hh = h * 0.5F;
        float grab = LightGuide.grabThickness(Math.max(w, h));
        int index;

        switch (this.form.getShape())
        {
            case RECT:
                index = context.getPickingIndex();
                LightGuide.line(buffer, matrix, hw, -hh, 0F, hw, hh, 0F, grab, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_WIDTH);

                index = context.getPickingIndex();
                LightGuide.line(buffer, matrix, -hw, hh, 0F, hw, hh, 0F, grab, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_HEIGHT);
                break;

            case DISC:
                index = context.getPickingIndex();
                LightGuide.ringZ(buffer, matrix, 0F, 0F, 0F, hw, grab, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_WIDTH);
                break;

            case TUBE:
            {
                float t = this.form.thickness.get() * 0.5F;
                float cap = Math.max(t * 3F, Math.max(hw * 0.1F, 0.08F));

                index = context.getPickingIndex();
                LightGuide.discZ(buffer, matrix, hw, 0F, 0F, cap, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_WIDTH);

                index = context.getPickingIndex();
                LightGuide.discZ(buffer, matrix, -hw, 0F, 0F, cap, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_WIDTH);
                break;
            }

            case SPHERE:
            default:
                index = context.getPickingIndex();
                LightGuide.ring(buffer, matrix, 0F, 0F, 0F, hw, grab, 1F, 0F, 0F, 0F, 1F, 0F, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_WIDTH);

                index = context.getPickingIndex();
                LightGuide.ring(buffer, matrix, 0F, 0F, 0F, hw, grab, 1F, 0F, 0F, 0F, 0F, 1F, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_WIDTH);

                index = context.getPickingIndex();
                LightGuide.ring(buffer, matrix, 0F, 0F, 0F, hw, grab, 0F, 1F, 0F, 0F, 0F, 1F, stencilR(index), stencilG(index), stencilB(index), 1F);
                context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_WIDTH);
                break;
        }

        if (this.form.getShape() != AreaLightForm.Shape.SPHERE)
        {
            float reach = Math.min(this.form.range.get(), 12F);

            index = context.getPickingIndex();
            LightGuide.discZ(buffer, matrix, 0F, 0F, reach, Math.max(reach * 0.08F, 0.08F),
                stencilR(index), stencilG(index), stencilB(index), 1F);
            context.stencilMap.addPicking(this.form, LightGuideDrag.HANDLE_RANGE);
        }
    }
}
