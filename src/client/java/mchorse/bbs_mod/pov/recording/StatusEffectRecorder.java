package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.StatusEffectEntry;
import mchorse.bbs_mod.pov.actions.StatusEffectsPovActionClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Captures deduplicated active {@link StatusEffectInstance} snapshots into
 * {@link StatusEffectsPovActionClip} tracks on layer {@code 4}.
 */
public class StatusEffectRecorder
{
    private StatusEffectsPovActionClip activeClip;
    private List<StatusEffectEntry> lastAnchorEntries = new ArrayList<>();
    private int lastAnchorTick = -1;


    /**
     * Captures live player status effects at {@code tick} when {@code bake_actions} is enabled.
     */
    public void capture(ClientPlayerEntity player, RecordedPovActions actions, int tick)
    {
        if (player == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            this.finish(actions, tick);

            return;
        }

        List<StatusEffectEntry> entries = new ArrayList<>();

        for (StatusEffectInstance inst : player.getStatusEffects())
        {
            if (inst == null || inst.getEffectType() == null)
            {
                continue;
            }

            String id = inst.getEffectType().getIdAsString();

            entries.add(new StatusEffectEntry(
                id,
                inst.getAmplifier(),
                inst.getDuration(),
                inst.isAmbient(),
                inst.shouldShowIcon(),
                inst.shouldShowParticles()
            ));
        }

        entries.sort(Comparator.comparing(e -> e.effectId));
        this.recordEntries(actions, tick, entries);
    }


    /**
     * Records a sorted list of {@link StatusEffectEntry} snapshots at {@code tick},
     * deduplicating normal {@code -1/tick} countdown ticks.
     */
    public void recordEntries(RecordedPovActions actions, int tick, List<StatusEffectEntry> entries)
    {
        if (actions == null)
        {
            return;
        }

        if (entries == null || entries.isEmpty())
        {
            this.finish(actions, tick);

            return;
        }

        if (this.activeClip == null)
        {
            this.activeClip = new StatusEffectsPovActionClip();
            this.activeClip.tick.set(tick);
            this.activeClip.duration.set(1);
            this.activeClip.layer.set(RecordedPovActions.LAYER_STATUS_EFFECTS);
            PovActionClip.constant(this.activeClip.visible, 0F, true);
            this.activeClip.setEffectsAt(0F, copyList(entries));
            actions.addClip(this.activeClip);

            this.lastAnchorEntries = copyList(entries);
            this.lastAnchorTick = tick;

            return;
        }

        int rel = Math.max(0, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(Math.max(this.activeClip.duration.get(), rel + 1));

        if (!this.matchesExpectedCountdown(entries, tick))
        {
            this.activeClip.setEffectsAt((float) rel, copyList(entries));
            this.lastAnchorEntries = copyList(entries);
            this.lastAnchorTick = tick;
        }
    }


    /**
     * Finalizes any active status-effect clip cleanly at {@code endTick}.
     */
    public void finish(RecordedPovActions actions, int endTick)
    {
        if (this.activeClip == null)
        {
            return;
        }

        int dur = Math.max(1, endTick - this.activeClip.tick.get());

        this.activeClip.duration.set(dur);
        this.activeClip.trimToRecording(this.activeClip.tick.get() + dur);
        this.activeClip = null;
        this.lastAnchorEntries.clear();
        this.lastAnchorTick = -1;
    }


    private boolean matchesExpectedCountdown(List<StatusEffectEntry> current, int tick)
    {
        if (current.size() != this.lastAnchorEntries.size())
        {
            return false;
        }

        int elapsed = Math.max(0, tick - this.lastAnchorTick);

        for (int i = 0; i < current.size(); i++)
        {
            StatusEffectEntry cur = current.get(i);
            StatusEffectEntry prev = this.lastAnchorEntries.get(i);

            if (!Objects.equals(cur.effectId, prev.effectId)
                || cur.amplifier != prev.amplifier
                || cur.ambient != prev.ambient
                || cur.showIcon != prev.showIcon
                || cur.showParticles != prev.showParticles)
            {
                return false;
            }

            if (prev.durationTicks >= 0)
            {
                int expected = Math.max(0, prev.durationTicks - elapsed);

                if (Math.abs(cur.durationTicks - expected) > 1)
                {
                    return false;
                }
            }
            else if (cur.durationTicks >= 0)
            {
                return false;
            }
        }

        return true;
    }


    private static List<StatusEffectEntry> copyList(List<StatusEffectEntry> list)
    {
        List<StatusEffectEntry> copy = new ArrayList<>(list.size());

        for (StatusEffectEntry entry : list)
        {
            copy.add(entry.copy());
        }

        return copy;
    }
}
