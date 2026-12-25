package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.utils.MathUtils;
import org.joml.Vector3d;

/**
 * Evaluates {@link UIProjectController#CAMERA_MODE_POV} preview camera placement with smooth sneak.
 */
public class PovCameraMode
{
    public static void apply(UIProjectController controller, Camera camera, float transition)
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

        Character replay = controller.panel.replayEditor != null ? controller.panel.replayEditor.getReplay() : null;
        boolean controlling = entity == controller.getControlled();
        float cursor = PovPlaybackContext.getRunnerCursor(controller.panel.getRunner(), transition);
        float effectiveTransition = controlling ? transition : cursor - (int) Math.floor(cursor);
        Form form = entity.getForm();
        double eyeHeight = replay != null
            ? PovSmoothSneak.computeEyeHeight(replay, form, cursor)
            : PovSmoothSneak.computeStandingEyeHeight(form);

        float replayTick = replay != null ? replay.getTick(cursor) : cursor;
        Character evalReplay = controlling ? null : replay;
        Vector3d position = PovHeadLookEvaluator.interpolateKeyframeEye(evalReplay, replayTick, entity, eyeHeight, effectiveTransition);
        Angle angles = PovHeadLookEvaluator.interpolateKeyframeAngle(evalReplay, replayTick, entity, camera.fov, effectiveTransition);

        camera.position.set(position);
        camera.rotation.set(MathUtils.toRad(angles.pitch), MathUtils.toRad(angles.yaw), MathUtils.toRad(angles.roll));
    }
}
