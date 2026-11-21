package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.misc.TrackerFrame;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.LookTrack;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.Locale;
import java.util.Set;

/**
 * Evaluates {@link PovClip} head-look tracking, hardcore head-bone tracking, and 1P/3P collision.
 */
public class PovHeadLookEvaluator
{
    private static final double THIRD_PERSON_DISTANCE = 4.0D;
    private static final double WALL_MARGIN = 0.15D;


    public static void register()
    {
        PovClip.setHeadLookEvaluator(PovHeadLookEvaluator::apply);
    }


    /**
     * Resolves a head bone path using exact, case-insensitive, slash/dot suffix, and trailing rules.
     */
    public static String findHeadBone(Set<String> boneNames)
    {
        if (boneNames == null || boneNames.isEmpty())
        {
            return null;
        }

        if (boneNames.contains("head"))
        {
            return "head";
        }

        String caseInsensitive = null;
        String suffixed = null;
        String trailing = null;

        for (String name : boneNames)
        {
            if (name == null)
            {
                continue;
            }

            String lower = name.toLowerCase(Locale.ROOT);

            if (lower.equals("head") && caseInsensitive == null)
            {
                caseInsensitive = name;
            }
            else if ((lower.endsWith("/head") || lower.endsWith(".head")) && suffixed == null)
            {
                suffixed = name;
            }
            else if (lower.endsWith("head") && trailing == null)
            {
                trailing = name;
            }
        }

        if (caseInsensitive != null)
        {
            return caseInsensitive;
        }

        if (suffixed != null)
        {
            return suffixed;
        }

        return trailing;
    }


    public static void apply(PovClip clip, ClipContext context, Position position)
    {
        if (clip == null || context == null || position == null)
        {
            return;
        }

        if (!PovCameraClips.isTopPovClip(context.clips, clip, context.ticks))
        {
            return;
        }

        float relativeTick = context.relativeTick + context.transition;
        float fov = clip.getEffectiveFov(context);

        position.angle.fov = fov;

        if (!clip.isHeadLookActive(relativeTick))
        {
            return;
        }

        Film film = context.clips != null && context.clips.getParent() instanceof Film f ? f : null;
        Replay replay = PovCameraClips.resolveReplay(film, clip);
        IEntity entity = resolveEntity(context, replay, clip.selector.get());

        if (entity == null)
        {
            return;
        }

        float exactTick = context.ticks + context.transition;
        Form form = entity.getForm();
        double eyeHeight = replay != null
            ? PovSmoothSneak.computeEyeHeight(replay, form, exactTick)
            : PovSmoothSneak.computeStandingEyeHeight(form);

        Vector3d eye = null;
        Angle angles = null;

        if (clip.isHardcoreLookActive(relativeTick) && form != null && context instanceof CameraClipContext cameraContext)
        {
            MatrixCache matrices = FormUtilsClient.getRenderer(form).collectMatrices(entity, context.transition);
            String headBone = findHeadBone(matrices.keySet());

            if (headBone != null)
            {
                TrackerFrame frame = TrackerFrame.resolve(
                    cameraContext.entities,
                    entity,
                    headBone,
                    position.point.x,
                    position.point.y,
                    position.point.z,
                    context.transition
                );

                if (frame != null)
                {
                    double scaleY = Math.max(0.001D, form.transform.get().scale.y);
                    double eyeDiff = (eyeHeight - 1.5D) / scaleY;

                    eye = frame.position(new Point(0D, eyeDiff, 0D));
                    angles = frame.angles(new Point(0D, 0D, 0D));
                }
            }
        }

        if (eye == null || angles == null)
        {
            float replayTick = replay != null ? replay.getTick(exactTick) : exactTick;

            eye = interpolateKeyframeEye(replay, replayTick, entity, eyeHeight, context.transition);
            angles = interpolateKeyframeAngle(replay, replayTick, entity, fov, context.transition);
        }

        applyPerspective(clip.getEffectivePerspective(relativeTick), clip.isFirstPersonModelActive(relativeTick), eye, angles, fov, position);
    }


    private static Vector3d interpolateKeyframeEye(Replay replay, float replayTick, IEntity entity, double eyeHeight, float transition)
    {
        if (replay == null || replay.keyframes == null)
        {
            return interpolateEntityEye(entity, eyeHeight, transition);
        }

        ReplayKeyframes keyframes = replay.keyframes;
        double x = keyframes.x.isEmpty() ? Lerps.lerp(entity.getPrevX(), entity.getX(), transition) : keyframes.x.interpolate(replayTick);
        double y = keyframes.y.isEmpty() ? Lerps.lerp(entity.getPrevY(), entity.getY(), transition) : keyframes.y.interpolate(replayTick);
        double z = keyframes.z.isEmpty() ? Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition) : keyframes.z.interpolate(replayTick);

        return new Vector3d(x, y + eyeHeight, z);
    }


    private static Angle interpolateKeyframeAngle(Replay replay, float replayTick, IEntity entity, float fov, float transition)
    {
        if (replay == null || replay.keyframes == null)
        {
            return interpolateEntityAngle(entity, fov, transition);
        }

        ReplayKeyframes keyframes = replay.keyframes;
        BaseValue lookAtVal = keyframes.get(LookTrack.TRACK_LOOK_AT);

        if (lookAtVal instanceof KeyframeChannel<?> lookAtCh && !lookAtCh.isEmpty())
        {
            return interpolateEntityAngle(entity, fov, transition);
        }

        double headYaw = keyframes.headYaw.isEmpty()
            ? Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition)
            : keyframes.headYaw.interpolate(replayTick);
        double pitch = keyframes.pitch.isEmpty()
            ? Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition)
            : keyframes.pitch.interpolate(replayTick);
        BaseValue yawVal = keyframes.get(LookTrack.TRACK_LOOK_YAW);
        BaseValue pitchVal = keyframes.get(LookTrack.TRACK_LOOK_PITCH);

        if (yawVal instanceof KeyframeChannel<?> yawCh && !yawCh.isEmpty())
        {
            headYaw += ((Number) yawCh.interpolate(replayTick)).doubleValue();
        }

        if (pitchVal instanceof KeyframeChannel<?> pitchCh && !pitchCh.isEmpty())
        {
            pitch += ((Number) pitchCh.interpolate(replayTick)).doubleValue();
        }

        return new Angle((float) headYaw + 180F, (float) pitch, 0F, fov);
    }


    private static IEntity resolveEntity(ClipContext context, Replay replay, int selector)
    {
        if (!(context instanceof CameraClipContext cameraContext))
        {
            return null;
        }

        if (replay != null)
        {
            return cameraContext.entities.get(replay.getId());
        }

        if (selector >= 0 && selector < cameraContext.entities.size())
        {
            int index = 0;

            for (IEntity entity : cameraContext.entities.values())
            {
                if (index == selector)
                {
                    return entity;
                }

                index += 1;
            }
        }

        return null;
    }


    private static Vector3d interpolateEntityEye(IEntity entity, double eyeHeight, float transition)
    {
        Vector3d eye = new Vector3d(entity.getPrevX(), entity.getPrevY(), entity.getPrevZ());

        eye.lerp(new Vector3d(entity.getX(), entity.getY(), entity.getZ()), transition);
        eye.y += eyeHeight;

        return eye;
    }


    private static Angle interpolateEntityAngle(IEntity entity, float fov, float transition)
    {
        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);
        float headYaw = (float) Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition);

        return new Angle(headYaw + 180F, pitch, 0F, fov);
    }


    private static void applyPerspective(int perspective, boolean firstPersonModel, Vector3d eye, Angle angles, float fov, Position position)
    {
        if (perspective == 0)
        {
            Vector3d finalEye = new Vector3d(eye);

            if (firstPersonModel)
            {
                PovFirstPersonModel.applyEyeOffset(finalEye, angles.yaw);
            }

            position.point.set(finalEye.x, finalEye.y, finalEye.z);
            position.angle.set(angles.yaw, angles.pitch, angles.roll, fov);

            return;
        }

        Vector3f forward = Matrices.rotation(MathUtils.toRad(angles.pitch), MathUtils.PI - MathUtils.toRad(angles.yaw));
        Vector3d dir = perspective == 1
            ? new Vector3d(-forward.x, -forward.y, -forward.z)
            : new Vector3d(forward.x, forward.y, forward.z);
        double distance = THIRD_PERSON_DISTANCE;
        World world = MinecraftClient.getInstance().world;

        if (world != null)
        {
            BlockHitResult hit = RayTracing.rayTrace(world, RayTracing.fromVector3d(eye), RayTracing.fromVector3d(dir), THIRD_PERSON_DISTANCE);

            if (hit != null && hit.getType() == HitResult.Type.BLOCK)
            {
                distance = Math.max(0D, eye.distance(hit.getPos().x, hit.getPos().y, hit.getPos().z) - WALL_MARGIN);
            }
        }

        Vector3d cam = new Vector3d(eye).fma(distance, dir);

        position.point.set(cam.x, cam.y, cam.z);

        if (perspective == 1)
        {
            position.angle.set(angles.yaw, angles.pitch, angles.roll, fov);
        }
        else if (eye.distanceSquared(cam) > 1E-8D)
        {
            Angle lookBack = Angle.angle(eye.x - cam.x, eye.y - cam.y, eye.z - cam.z);

            position.angle.set(lookBack.yaw, lookBack.pitch, -angles.roll, fov);
        }
        else
        {
            position.angle.set(angles.yaw + 180F, -angles.pitch, -angles.roll, fov);
        }
    }
}
