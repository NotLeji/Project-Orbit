package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/**
 * POV action clip holding keyframed status effect snapshots for top-right HUD and inventory sidebar display.
 */
public class StatusEffectsPovActionClip extends PovActionClip
{
    public final KeyframeChannel<String> effectsData = new KeyframeChannel<>("effects_data", KeyframeFactories.STRING);
    public final KeyframeChannel<Boolean> visible = new KeyframeChannel<>("effects_visible", KeyframeFactories.BOOLEAN);


    /**
     * Collects active {@link StatusEffectEntry} snapshots from {@code actions} at {@code exactTick}.
     */
    public static List<StatusEffectEntry> collectActiveEffects(RecordedPovActions actions, float exactTick, boolean includeHidden)
    {
        List<StatusEffectEntry> result = new ArrayList<>();

        if (actions == null)
        {
            return result;
        }

        for (Clip clip : actions.getClips((int) Math.floor(exactTick)))
        {
            if (clip.enabled.get() && clip instanceof StatusEffectsPovActionClip statusClip)
            {
                float rel = exactTick - statusClip.tick.get();

                if (includeHidden || statusClip.isEffectsVisible(rel))
                {
                    for (StatusEffectEntry entry : statusClip.getEffectsAt(rel))
                    {
                        if (includeHidden || entry.showIcon)
                        {
                            result.add(entry);
                        }
                    }
                }
            }
        }

        return result;
    }


    public static String serializeEntries(List<StatusEffectEntry> entries)
    {
        ListType list = new ListType();

        if (entries != null)
        {
            for (StatusEffectEntry entry : entries)
            {
                if (entry != null)
                {
                    list.add(entry.toData());
                }
            }
        }

        return DataToString.toString(list, true);
    }


    public static List<StatusEffectEntry> deserializeEntries(String raw)
    {
        List<StatusEffectEntry> entries = new ArrayList<>();

        if (raw == null || raw.isEmpty())
        {
            return entries;
        }

        try
        {
            BaseType parsed = DataToString.fromString(raw);

            if (parsed != null && parsed.isList())
            {
                for (BaseType element : parsed.asList())
                {
                    if (element.isMap())
                    {
                        entries.add(StatusEffectEntry.fromData(element.asMap()));
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
            /* Keep empty list on malformed keyframe string */
        }

        return entries;
    }


    public StatusEffectsPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_STATUS_EFFECTS);

        this.add(this.effectsData);
        this.add(this.visible);
    }


    public boolean isEffectsVisible(float relativeTick)
    {
        if (this.visible.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.visible.interpolate(relativeTick));
    }


    public List<StatusEffectEntry> getEffectsAt(float relativeTick)
    {
        if (this.effectsData.isEmpty())
        {
            return new ArrayList<>();
        }

        KeyframeSegment<String> segment = this.effectsData.find(relativeTick);
        String raw = segment != null ? segment.createInterpolated() : this.effectsData.interpolate(relativeTick);
        List<StatusEffectEntry> entries = deserializeEntries(raw);
        float keyTick = segment != null && segment.a != null ? segment.a.getTick() : 0F;
        int elapsed = Math.max(0, Math.round(relativeTick - keyTick));

        if (elapsed > 0)
        {
            for (StatusEffectEntry entry : entries)
            {
                if (entry.durationTicks >= 0)
                {
                    entry.durationTicks = Math.max(0, entry.durationTicks - elapsed);
                }
            }
        }

        return entries;
    }


    public void setEffectsAt(float relativeTick, List<StatusEffectEntry> entries)
    {
        constant(this.effectsData, relativeTick, serializeEntries(entries));
    }


    public Keyframe<String> getAnchorKeyframeAt(float relativeTick)
    {
        KeyframeSegment<String> segment = this.effectsData.find(relativeTick);

        return segment == null ? null : segment.a;
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_STATUS_EFFECTS;
    }


    @Override
    protected Clip create()
    {
        return new StatusEffectsPovActionClip();
    }
}
