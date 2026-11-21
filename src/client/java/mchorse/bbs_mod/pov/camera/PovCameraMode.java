package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import org.joml.Vector3d;

/**
 * Evaluates {@link UIFilmController#CAMERA_MODE_POV} preview camera placement with smooth sneak.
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

        Vector3d position = new Vector3d(entity.getPrevX(), entity.getPrevY(), entity.getPrevZ());

        position.lerp(new Vector3d(entity.getX(), entity.getY(), entity.getZ()), transition);
        position.y += eyeHeight;

        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);
        float headYaw = (float) Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition);

        camera.position.set(position);
        camera.rotation.set(MathUtils.toRad(pitch), MathUtils.toRad(headYaw) + MathUtils.PI, 0F);
    }
}
