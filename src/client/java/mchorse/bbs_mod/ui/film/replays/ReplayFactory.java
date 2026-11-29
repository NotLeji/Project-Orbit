package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Ways of building a new replay inside a film from something that already exists: a point in the
 * world, the camera's flight, a model block, a cut-out structure. Pure data assembly — the list
 * that offers these keeps its dialogs and refreshes itself, this only knows films and replays.
 */
public class ReplayFactory
{
    /** A replay standing at the given spot, facing the given way. */
    public static Replay atPosition(Film film, Vector3d position, float pitch, float yaw)
    {
        return atPosition(film, position, pitch, yaw, 0);
    }


    /** A replay standing at the given spot at a chosen tick, facing the given way. */
    public static Replay atPosition(Film film, Vector3d position, float pitch, float yaw, int tick)
    {
        return atPosition(film.replays, position, pitch, yaw, tick);
    }


    /** A replay standing at the given spot at a chosen tick inside a replay list. */
    public static Replay atPosition(Replays replays, Vector3d position, float pitch, float yaw, int tick)
    {
        Replay replay = replays.addReplay();

        replay.category.set("");
        applyPlacement(replay.keyframes, position, pitch, yaw, tick);

        return replay;
    }


    /** Inserts initial position and facing keyframes into a replay keyframe group at a tick. */
    public static void applyPlacement(ReplayKeyframes keyframes, Vector3d position, float pitch, float yaw, int tick)
    {
        keyframes.x.insert(tick, position.x);
        keyframes.y.insert(tick, position.y);
        keyframes.z.insert(tick, position.z);

        keyframes.pitch.insert(tick, (double) pitch);
        keyframes.yaw.insert(tick, (double) yaw);
        keyframes.headYaw.insert(tick, (double) yaw);
        keyframes.bodyYaw.insert(tick, (double) yaw);
    }


    /** A replay stamped from a form template into the given category and tick. */
    public static Replay fromForm(Film film, Form form, String category, Vector3d position, float pitch, float yaw, int tick)
    {
        return fromForm(film.replays, form, category, position, pitch, yaw, tick);
    }


    /** A replay stamped from a form template into the given replay list, category, and tick. */
    public static Replay fromForm(Replays replays, Form form, String category, Vector3d position, float pitch, float yaw, int tick)
    {
        Replay replay = atPosition(replays, position, pitch, yaw, tick);

        replay.category.set(Replay.normalizeCategory(category));

        if (form != null)
        {
            replay.form.set(FormUtils.copy(form));
        }

        return replay;
    }


    /** A replay cloned from an existing template replay and moved to the stamped spot. */
    public static Replay fromTemplate(Film film, Replay template, Vector3d position, float pitch, float yaw, int tick)
    {
        return fromTemplate(film.replays, template, position, pitch, yaw, tick);
    }


    /** A replay cloned from an existing template replay inside a replay list and moved to the stamped spot. */
    public static Replay fromTemplate(Replays replays, Replay template, Vector3d position, float pitch, float yaw, int tick)
    {
        Replay replay = replays.addReplay();

        replay.copy(template);
        repositionTemplate(replay.keyframes, position, pitch, yaw, tick);

        return replay;
    }


    /** Moves cloned position/rotation keyframes to a stamped spot while preserving multi-keyframe curves. */
    public static void repositionTemplate(ReplayKeyframes keyframes, Vector3d position, float pitch, float yaw, int tick)
    {
        double yawDelta = keyframes.yaw.getKeyframes().isEmpty()
            ? yaw
            : yaw - keyframes.yaw.getKeyframes().get(0).getValue();

        repositionChannel(keyframes.x, position.x, tick);
        repositionChannel(keyframes.y, position.y, tick);
        repositionChannel(keyframes.z, position.z, tick);

        repositionChannel(keyframes.pitch, pitch, tick);
        shiftAngleChannel(keyframes.yaw, yawDelta, yaw, tick);
        shiftAngleChannel(keyframes.headYaw, yawDelta, yaw, tick);
        shiftAngleChannel(keyframes.bodyYaw, yawDelta, yaw, tick);
    }


    private static void repositionChannel(KeyframeChannel<Double> channel, double target, int tick)
    {
        if (channel.getKeyframes().size() <= 1)
        {
            channel.removeAll();
            channel.insert(tick, target);

            return;
        }

        double delta = target - channel.getKeyframes().get(0).getValue();

        for (Keyframe<Double> keyframe : channel.getKeyframes())
        {
            keyframe.setValue(keyframe.getValue() + delta);
        }
    }


    private static void shiftAngleChannel(KeyframeChannel<Double> channel, double delta, double fallbackTarget, int tick)
    {
        if (channel.getKeyframes().isEmpty())
        {
            channel.insert(tick, fallbackTarget);

            return;
        }

        if (channel.getKeyframes().size() == 1)
        {
            double value = channel.getKeyframes().get(0).getValue() + delta;

            channel.removeAll();
            channel.insert(tick, value);

            return;
        }

        for (Keyframe<Double> keyframe : channel.getKeyframes())
        {
            keyframe.setValue(keyframe.getValue() + delta);
        }
    }

    /** The camera's flight baked into position and rotation keyframes, tick by tick. */
    public static Replay fromCamera(Film film, int duration)
    {
        Position position = new Position();
        Clips camera = film.camera;
        CameraClipContext context = new CameraClipContext();

        Replay replay = film.replays.addReplay();

        replay.category.set("");

        context.clips = camera;

        for (int i = 0; i < duration; i++)
        {
            context.clipData.clear();
            context.setup(i, 0F);

            for (Clip clip : context.clips.getClips(i))
            {
                context.apply(clip, position);
            }

            context.currentLayer = 0;

            float yaw = position.angle.yaw - 180;

            replay.keyframes.x.insert(i, position.point.x);
            replay.keyframes.y.insert(i, position.point.y);
            replay.keyframes.z.insert(i, position.point.z);
            replay.keyframes.yaw.insert(i, (double) yaw);
            replay.keyframes.headYaw.insert(i, (double) yaw);
            replay.keyframes.bodyYaw.insert(i, (double) yaw);
            replay.keyframes.pitch.insert(i, (double) position.angle.pitch);
        }

        return replay;
    }

    /** The model block's form as a replay, standing exactly where the block shows it. */
    public static Replay fromModelBlock(Film film, ModelBlockEntity modelBlock)
    {
        Replay replay = film.replays.addReplay();

        replay.category.set("");

        BlockPos blockPos = modelBlock.getPos();
        ModelProperties properties = modelBlock.getProperties();
        Transform transform = properties.getTransform().copy();
        double x = blockPos.getX() + transform.translate.x + 0.5D;
        double y = blockPos.getY() + transform.translate.y;
        double z = blockPos.getZ() + transform.translate.z + 0.5D;

        transform.translate.set(0, 0, 0);

        replay.shadow.set(properties.isShadow());
        replay.form.set(FormUtils.copy(properties.getForm()));
        replay.keyframes.x.insert(0, x);
        replay.keyframes.y.insert(0, y);
        replay.keyframes.z.insert(0, z);

        /* Mode-aware read: on a quaternion-mode transform the euler channels are
         * stale zeros — reading them raw would take the yaw-only path with yaw 0
         * and silently drop the block's whole rotation. */
        Vector3f rotation = transform.getEulerRotation(new Vector3f());

        if (!transform.isDefault())
        {
            if (
                rotation.x == 0 && rotation.z == 0 &&
                transform.scale.x == 1 && transform.scale.y == 1 && transform.scale.z == 1
            ) {
                double yaw = -Math.toDegrees(rotation.y);

                replay.keyframes.yaw.insert(0, yaw);
                replay.keyframes.headYaw.insert(0, yaw);
                replay.keyframes.bodyYaw.insert(0, yaw);
            }
            else
            {
                AnchorForm form = new AnchorForm();
                BodyPart part = new BodyPart("");

                part.setForm(replay.form.get());
                form.transform.set(transform);
                form.parts.addBodyPart(part);

                replay.form.set(form);
            }
        }

        return replay;
    }

    /** The cut region's form, dropped in at the very spot it was cut from. */
    public static Replay fromStructure(Film film, String id, BlockPos min, Vec3i size)
    {
        StructureForm form = new StructureForm();

        form.structure.set(id);
        form.name.set(id.substring(id.lastIndexOf('/') + 1));

        Replay replay = film.replays.addReplay();

        replay.category.set("");
        replay.form.set(form);

        /* The form centres its footprint and stands on its lowest layer, so this is the one
         * position at which the structure covers the blocks it was made from */
        replay.keyframes.x.insert(0, min.getX() + size.getX() / 2D);
        replay.keyframes.y.insert(0, (double) min.getY());
        replay.keyframes.z.insert(0, min.getZ() + size.getZ() / 2D);

        return replay;
    }
}
