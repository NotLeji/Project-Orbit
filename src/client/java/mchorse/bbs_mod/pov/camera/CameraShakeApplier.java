package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.actions.CameraShakePovActionClip;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.overlay.PovOverlayRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.List;

/**
 * Evaluates active {@link CameraShakePovActionClip} tracks and applies symmetric vanilla
 * {@code tiltViewWhenHurt} / death roll to both the world camera and first-person hand matrices.
 */
public class CameraShakeApplier
{
    /**
     * Applies vanilla hurt-tilt and death-tilt transforms to {@code matrices}.
     * Callers pass {@code frozenDelta = 0F} whenever film playback is paused.
     */
    public static void applyHurtTilt(MatrixStack matrices, int hurtTime, int maxHurtTime, float damageTiltYaw, int deathTime, float intensity, float frozenDelta, float damageTiltScale)
    {
        if (matrices == null || intensity <= 0F)
        {
            return;
        }

        if (deathTime > 0)
        {
            float progress = Math.min(20F, deathTime + frozenDelta);
            float angle = (40F - 8000F / (progress + 200F)) * intensity;

            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(angle));
        }

        float remainingHurt = hurtTime - frozenDelta;

        if (remainingHurt < 0F)
        {
            return;
        }

        float normalized = remainingHurt / Math.max(1, maxHurtTime);
        float wave = MathHelper.sin(normalized * normalized * normalized * normalized * MathUtils.PI);
        float tiltAmount = -wave * 14F * damageTiltScale * intensity;

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-damageTiltYaw));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(tiltAmount));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(damageTiltYaw));
    }


    /**
     * Resolves the highest-layer enabled {@link CameraShakePovActionClip} for {@code replay} at {@code exactTick}.
     */
    public static CameraShakePovActionClip findActiveClip(Character replay, float exactTick)
    {
        if (replay == null || !replay.povCameraShake.get())
        {
            return null;
        }

        int intTick = (int) Math.floor(exactTick);
        List<Clip> clips = replay.povActions.getClips(intTick);
        CameraShakePovActionClip top = null;

        for (Clip clip : clips)
        {
            if (clip.enabled.get() && clip instanceof CameraShakePovActionClip shake)
            {
                float rel = exactTick - shake.tick.get();

                if (shake.isActiveAt(rel) && (top == null || shake.layer.get() >= top.layer.get()))
                {
                    top = shake;
                }
            }
        }

        return top;
    }


    /**
     * Applies active POV camera shake onto the world camera {@link MatrixStack}, returning {@code true}
     * when a POV replay was evaluated so vanilla hurt tilt can be overridden cleanly.
     */
    public static boolean applyToWorldCamera(MatrixStack matrices, float tickDelta)
    {
        ResolvedShake resolved = resolveCurrentShake(tickDelta);

        if (resolved == null)
        {
            return false;
        }

        applyResolved(matrices, resolved);

        return true;
    }


    /**
     * Applies the exact same camera shake symmetrically onto the first-person hand {@link MatrixStack}.
     */
    public static void applyToHand(MatrixStack matrices, Character replay, float exactTick, float transition, boolean paused, boolean clipAllowed)
    {
        if (!clipAllowed || replay == null || !replay.povCameraShake.get())
        {
            return;
        }

        float frozenDelta = paused ? 0F : transition;
        ResolvedShake resolved = resolveForReplay(replay, exactTick, frozenDelta);

        if (resolved == null)
        {
            return;
        }

        applyResolved(matrices, resolved);
    }


    private static int resolveFallbackHurtTime(Character replay, float exactTick)
    {
        if (replay == null || replay.keyframes.damage.isEmpty())
        {
            return 0;
        }

        long damage = Math.round(replay.keyframes.damage.interpolate(exactTick));

        return damage > 0L ? (int) Math.min(10L, damage) : 0;
    }


    private static ResolvedShake resolveForReplay(Character replay, float exactTick, float frozenDelta)
    {
        CameraShakePovActionClip clip = findActiveClip(replay, exactTick);

        if (clip != null)
        {
            return new ResolvedShake(clip, exactTick - clip.tick.get(), frozenDelta, 0, 10, 0F, 0);
        }

        LiveActorState liveActor = PovOverlayRenderer.resolveLiveActorState(replay);

        if (liveActor != null && (liveActor.hurtTime > 0 || liveActor.isDeadAt(exactTick)))
        {
            int deathTime = liveActor.isDeadAt(exactTick) ? Math.min(20, Math.max(1, liveActor.getDeathAge(exactTick))) : 0;

            return new ResolvedShake(null, 0F, frozenDelta, liveActor.hurtTime, Math.max(1, liveActor.maxHurtTime), liveActor.damageTiltYaw, deathTime);
        }

        int fallbackHurt = resolveFallbackHurtTime(replay, exactTick);

        return fallbackHurt > 0 ? new ResolvedShake(null, 0F, frozenDelta, fallbackHurt, 10, 0F, 0) : null;
    }


    private static void applyResolved(MatrixStack matrices, ResolvedShake resolved)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        float damageTiltScale = mc != null && mc.options != null ? mc.options.getDamageTiltStrength().getValue().floatValue() : 1F;

        if (resolved.clip == null)
        {
            applyHurtTilt(matrices, resolved.hurtTime, resolved.maxHurtTime, resolved.damageTiltYaw, resolved.deathTime, 1F, resolved.frozenDelta, damageTiltScale);

            return;
        }

        CameraShakePovActionClip clip = resolved.clip;
        float rel = resolved.relativeTick;

        applyHurtTilt(
            matrices,
            clip.resolveHurtTime(rel),
            clip.resolveMaxHurtTime(rel),
            clip.resolveDamageTiltYaw(rel),
            clip.resolveDeathTime(rel),
            clip.resolveIntensity(rel),
            resolved.frozenDelta,
            damageTiltScale
        );
    }


    private static ResolvedShake resolveCurrentShake(float tickDelta)
    {
        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null && playback.replay != null)
        {
            if (playback.povClip != null && !playback.povClip.cameraShake.get())
            {
                return null;
            }

            float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, tickDelta);
            float exactTick = playback.replay.getTick(cursor);
            float frozenDelta = playback.controller.paused ? 0F : tickDelta;

            return resolveForReplay(playback.replay, exactTick, frozenDelta);
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
        {
            Project film = filmPanel.getData();

            if (film == null || !filmPanel.isVisible())
            {
                return null;
            }

            int mode = filmPanel.getController().getRenderPovMode();
            float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), tickDelta);
            Character replay = null;

            if (mode == UIProjectController.CAMERA_MODE_POV)
            {
                replay = filmPanel.replayEditor != null ? filmPanel.replayEditor.getReplay() : film.getFirstPersonReplay();
            }
            else if (mode == UIProjectController.CAMERA_MODE_CAMERA)
            {
                PovClip activeClip = PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor));

                if (activeClip == null || !activeClip.cameraShake.get())
                {
                    return null;
                }

                replay = PovCameraClips.resolveReplay(film, activeClip);
            }

            if (replay == null)
            {
                return null;
            }

            float exactTick = replay.getTick(cursor);
            float frozenDelta = filmPanel.isRunning() ? tickDelta : 0F;

            return resolveForReplay(replay, exactTick, frozenDelta);
        }

        return null;
    }


    private record ResolvedShake(CameraShakePovActionClip clip, float relativeTick, float frozenDelta,
        int hurtTime, int maxHurtTime, float damageTiltYaw, int deathTime)
    {}
}
