package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.misc.TrackerFrame;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import org.joml.Vector3d;

/**
 * Evaluates {@link UIFilmController#CAMERA_MODE_POV} preview camera placement with smooth sneak
 * and optional per-replay {@code hardcoreLook} head-bone tracking.
 */
public class PovCameraMode
{
    public static void apply(UIFilmController controller, Camera camera, float transition)
    {
        if (controller == null || camera == null)
        {
            return;
        }

        IEntity entity = controller.getCurrentEntity();

        if (entity == null)
        {
            return;
        }

        Replay replay = controller.panel.replayEditor != null ? controller.panel.replayEditor.getReplay() : null;
        float exactTick = controller.panel.getCursor() + controller.panel.getRunner().getTransition(transition);
        Form form = entity.getForm();
        double eyeHeight = replay != null
            ? PovSmoothSneak.computeEyeHeight(replay, form, exactTick)
            : PovSmoothSneak.computeStandingEyeHeight(form);

        PovClip activeClip = PovFirstPersonModel.resolveActiveEditorClip(controller.panel, controller.panel.getData(), replay, exactTick);
        boolean firstPersonModel = activeClip != null && PovFirstPersonModel.isFirstPersonModelActive(activeClip, exactTick - activeClip.tick.get());

        if (replay != null && replay.povHardcoreLook.get() && form != null)
        {
            MatrixCache matrices = FormUtilsClient.getRenderer(form).collectMatrices(entity, transition);
            String headBone = PovHeadLookEvaluator.findHeadBone(matrices.keySet());

            if (headBone != null)
            {
                TrackerFrame frame = TrackerFrame.resolve(
                    controller.getEntities(),
                    entity,
                    headBone,
                    camera.position.x,
                    camera.position.y,
                    camera.position.z,
                    transition
                );

                if (frame != null)
                {
                    double scaleY = Math.max(0.001D, form.transform.get().scale.y);
                    double eyeDiff = (eyeHeight - 1.5D) / scaleY;
                    Vector3d eye = frame.position(new Point(0D, eyeDiff, 0D));
                    Angle angles = frame.angles(new Point(0D, 0D, 0D));

                    if (firstPersonModel)
                    {
                        PovFirstPersonModel.applyEyeOffset(eye, angles.yaw);
                    }

                    camera.position.set(eye);
                    camera.rotation.set(MathUtils.toRad(angles.pitch), MathUtils.toRad(angles.yaw), MathUtils.toRad(angles.roll));

                    return;
                }
            }
        }

        Vector3d position = new Vector3d(entity.getPrevX(), entity.getPrevY(), entity.getPrevZ());

        position.lerp(new Vector3d(entity.getX(), entity.getY(), entity.getZ()), transition);
        position.y += eyeHeight;

        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);
        float headYaw = (float) Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition);

        if (firstPersonModel)
        {
            PovFirstPersonModel.applyEyeOffset(position, headYaw + 180F);
        }

        camera.position.set(position);
        camera.rotation.set(MathUtils.toRad(pitch), MathUtils.toRad(headYaw) + MathUtils.PI, 0F);
    }
}
