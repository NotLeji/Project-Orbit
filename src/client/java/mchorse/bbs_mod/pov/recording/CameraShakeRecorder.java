package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.pov.actions.CameraShakePovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Captures vanilla hurt-tilt and death-tilt into {@link CameraShakePovActionClip} tracks
 * with {@code tick - 1} hold keyframes and clean baking bounds.
 */
public class CameraShakeRecorder
{
    private CameraShakePovActionClip activeClip;
    private int lastHurtTime;
    private int lastMaxHurtTime;
    private float lastDamageTiltYaw;
    private int lastDeathTime;
    private int lastWrittenHurtRel = -1;
    private int lastWrittenDeathRel = -1;


    /**
     * Captures player hurt/death shake state at {@code tick} when enabled in {@link BBSSettings}.
     */
    public void capture(ClientPlayerEntity player, RecordedPovActions actions, int tick)
    {
        if (player == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeCameraShake != null && !BBSSettings.povBakeCameraShake.get())
        {
            this.closeActiveClip(tick);

            return;
        }

        this.recordState(actions, tick, player.hurtTime, player.maxHurtTime, player.getDamageTiltYaw(), player.deathTime);
    }


    /**
     * Records hurt/death state directly into {@code actions} at {@code tick}.
     */
    public void recordState(RecordedPovActions actions, int tick, int hurtTime, int maxHurtTime, float damageTiltYaw, int deathTime)
    {
        if (actions == null)
        {
            return;
        }

        boolean shaking = hurtTime > 0 || deathTime > 0;

        if (!shaking)
        {
            if (this.activeClip != null)
            {
                int rel = Math.max(0, tick - this.activeClip.tick.get());

                PovActionClip.constant(this.activeClip.hurtTime, (float) rel, 0);
                PovActionClip.constant(this.activeClip.deathTime, (float) rel, 0);
                PovActionClip.constant(this.activeClip.active, (float) rel, false);
                this.closeActiveClip(tick);
            }

            return;
        }

        int safeMaxHurt = Math.max(1, maxHurtTime);

        if (this.activeClip == null)
        {
            this.activeClip = new CameraShakePovActionClip();
            this.activeClip.tick.set(tick);
            this.activeClip.duration.set(1);
            this.activeClip.layer.set(RecordedPovActions.LAYER_CAMERA_SHAKE);

            PovActionClip.constant(this.activeClip.active, 0F, true);
            PovActionClip.constant(this.activeClip.intensity, 0F, 1F);
            PovActionClip.constant(this.activeClip.hurtTime, 0F, hurtTime);
            PovActionClip.constant(this.activeClip.maxHurtTime, 0F, safeMaxHurt);
            PovActionClip.constant(this.activeClip.damageTiltYaw, 0F, damageTiltYaw);
            PovActionClip.constant(this.activeClip.deathTime, 0F, deathTime);

            actions.addClip(this.activeClip);

            this.lastHurtTime = hurtTime;
            this.lastMaxHurtTime = safeMaxHurt;
            this.lastDamageTiltYaw = damageTiltYaw;
            this.lastDeathTime = deathTime;
            this.lastWrittenHurtRel = 0;
            this.lastWrittenDeathRel = 0;

            return;
        }

        int rel = Math.max(0, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(Math.max(this.activeClip.duration.get(), rel + 1));

        if (hurtTime != this.lastHurtTime)
        {
            if (hurtTime > this.lastHurtTime && rel > 0 && this.lastWrittenHurtRel < rel - 1)
            {
                PovActionClip.constant(this.activeClip.hurtTime, (float) (rel - 1), this.lastHurtTime);
            }

            PovActionClip.constant(this.activeClip.hurtTime, (float) rel, hurtTime);
            this.lastHurtTime = hurtTime;
            this.lastWrittenHurtRel = rel;
        }

        if (safeMaxHurt != this.lastMaxHurtTime)
        {
            PovActionClip.constant(this.activeClip.maxHurtTime, (float) rel, safeMaxHurt);
            this.lastMaxHurtTime = safeMaxHurt;
        }

        if (Math.abs(damageTiltYaw - this.lastDamageTiltYaw) > 0.001F)
        {
            PovActionClip.constant(this.activeClip.damageTiltYaw, (float) rel, damageTiltYaw);
            this.lastDamageTiltYaw = damageTiltYaw;
        }

        if (deathTime != this.lastDeathTime)
        {
            if (deathTime > this.lastDeathTime && rel > 0 && this.lastWrittenDeathRel < rel - 1)
            {
                PovActionClip.constant(this.activeClip.deathTime, (float) (rel - 1), this.lastDeathTime);
            }

            PovActionClip.constant(this.activeClip.deathTime, (float) rel, deathTime);
            this.lastDeathTime = deathTime;
            this.lastWrittenDeathRel = rel;
        }
    }


    /**
     * Finalizes any active camera shake clip to {@code endTick} cleanly.
     */
    public void ensureBakingBounds(RecordedPovActions actions, int endTick)
    {
        this.closeActiveClip(endTick);
    }


    private void closeActiveClip(int endTick)
    {
        if (this.activeClip == null)
        {
            return;
        }

        int dur = Math.max(1, endTick - this.activeClip.tick.get());

        this.activeClip.duration.set(dur);
        this.activeClip.trimToRecording(this.activeClip.tick.get() + dur);
        this.activeClip = null;
        this.lastWrittenHurtRel = -1;
        this.lastWrittenDeathRel = -1;
    }
}
