package mchorse.bbs_mod.vfx.curve;

import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.ProjectMatrices;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.vfx.camera.FollowCurveClip;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * Client side of {@link FollowCurveClip}: samples the targeted curve actor at an arc-length offset
 * (advancing with the clip's progress) and drives the camera position there.
 */
public class FollowCurveClientClip extends FollowCurveClip
{
    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        List<IEntity> entities = this.getEntities(context);

        if (entities.isEmpty())
        {
            return;
        }

        IEntity entity = entities.get(0);

        if (entity == null)
        {
            return;
        }

        Form form = entity.getForm();
        Matrix4f world = ProjectMatrices.getMatrixForRenderWithRotation(entity, 0D, 0D, 0D, context.transition);
        Vector3f worldPos;
        Vector3f worldTangent;

        if (form instanceof CurveForm curve)
        {
            /* Keyframed arc-length offset along the curve (0..1). */
            float offset = (float) Math.max(0D, Math.min(1D, this.progress.interpolate(context.relativeTick + context.transition)));
            Vector3f localPos = new Vector3f();
            Vector3f localTangent = new Vector3f();

            curve.arcPoint(offset, localPos, localTangent);

            FormRenderer<?> renderer = FormUtilsClient.getRenderer(curve);

            if (renderer instanceof CurveFormRenderer curveRenderer)
            {
                world.mul(curveRenderer.formTransformMatrix(context.transition));
            }

            worldPos = world.transformPosition(new Vector3f(localPos));
            worldTangent = world.transformDirection(new Vector3f(localTangent));
        }
        else
        {
            /* Track any non-curve replay actor's live position and forward direction. */
            worldPos = world.transformPosition(new Vector3f(0F, 0F, 0F));

            Vector3f forward = new Vector3f(0F, 0F, 1F);

            if (form != null)
            {
                forward.rotateX(form.transform.get().rotate.x);
            }

            worldTangent = world.transformDirection(forward);
        }

        /* Positional nudge (the inherited offset point), in world space. */
        position.point.set(worldPos.x + this.offset.get().x, worldPos.y + this.offset.get().y, worldPos.z + this.offset.get().z);

        if (this.align.get() && worldTangent.lengthSquared() > 1e-9F)
        {
            worldTangent.normalize();

            Angle angle = Angle.angle(worldTangent.x, worldTangent.y, worldTangent.z);

            position.angle.yaw = angle.yaw;
            position.angle.pitch = angle.pitch;
        }
    }


    @Override
    protected Clip create()
    {
        return new FollowCurveClientClip();
    }
}
