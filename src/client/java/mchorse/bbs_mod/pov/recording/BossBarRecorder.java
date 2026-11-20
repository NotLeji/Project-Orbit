package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.mixin.client.BossBarHudPovAccessor;
import mchorse.bbs_mod.pov.actions.BossBarPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ClientBossBar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Captures active client boss bars across seeded timeline layers {@code 12..20}.
 */
public class BossBarRecorder
{
    private static final float PERCENT_EPSILON = 0.001F;

    private final Map<UUID, TrackedBar> activeBars = new HashMap<>();


    /**
     * Captures all currently displayed {@link ClientBossBar} instances at {@code tick}.
     */
    public void capture(MinecraftClient mc, RecordedPovActions actions, int tick)
    {
        if (mc == null || mc.inGameHud == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeBossBars != null && !BBSSettings.povBakeBossBars.get())
        {
            this.finish(actions, tick);

            return;
        }

        if (!(mc.inGameHud.getBossBarHud() instanceof BossBarHudPovAccessor accessor))
        {
            return;
        }

        Map<UUID, ClientBossBar> bars = accessor.bbs$getBossBars();

        if (bars == null)
        {
            return;
        }

        List<UUID> vanished = new ArrayList<>();

        for (UUID id : this.activeBars.keySet())
        {
            if (!bars.containsKey(id))
            {
                vanished.add(id);
            }
        }

        for (UUID id : vanished)
        {
            this.closeBar(id, tick);
        }

        for (Map.Entry<UUID, ClientBossBar> entry : bars.entrySet())
        {
            ClientBossBar bar = entry.getValue();

            if (bar == null)
            {
                continue;
            }

            String name = bar.getName() == null ? "" : bar.getName().getString();
            float percent = MathUtils.clamp(bar.getPercent(), 0F, 1F);
            String color = bar.getColor() == null ? "pink" : bar.getColor().getName();
            String style = bar.getStyle() == null ? "progress" : bar.getStyle().getName();

            this.recordBar(actions, tick, entry.getKey(), name, percent, color, style);
        }
    }


    /**
     * Records or updates one boss bar tracked by {@code id} onto layers {@code 12..20}.
     */
    public void recordBar(RecordedPovActions actions, int tick, UUID id, String name, float percent, String color, String style)
    {
        if (actions == null || id == null)
        {
            return;
        }

        String safeName = name == null ? "" : name;
        String safeColor = color == null ? "pink" : color;
        String safeStyle = style == null ? "progress" : style;
        float safePercent = MathUtils.clamp(percent, 0F, 1F);
        TrackedBar tracked = this.activeBars.get(id);

        if (tracked == null)
        {
            BossBarPovActionClip clip = new BossBarPovActionClip();

            clip.tick.set(tick);
            clip.duration.set(1);
            clip.state.set(BossBarPovActionClip.STATE_CUSTOM);
            clip.layer.set(this.allocateBossBarLayer(actions, tick));

            PovActionClip.constant(clip.name, 0F, safeName);
            PovActionClip.linear(clip.percent, 0F, safePercent);
            PovActionClip.constant(clip.color, 0F, safeColor);
            PovActionClip.constant(clip.style, 0F, safeStyle);

            actions.addClip(clip);
            this.activeBars.put(id, new TrackedBar(clip, safeName, safePercent, safeColor, safeStyle));

            return;
        }

        BossBarPovActionClip clip = tracked.clip;
        int rel = Math.max(0, tick - clip.tick.get());

        clip.duration.set(Math.max(clip.duration.get(), rel + 1));

        if (!safeName.equals(tracked.lastName))
        {
            PovActionClip.constant(clip.name, (float) rel, safeName);
            tracked.lastName = safeName;
        }

        if (Math.abs(safePercent - tracked.lastPercent) > PERCENT_EPSILON)
        {
            PovActionClip.linear(clip.percent, (float) rel, safePercent);
            tracked.lastPercent = safePercent;
        }

        if (!safeColor.equals(tracked.lastColor))
        {
            PovActionClip.constant(clip.color, (float) rel, safeColor);
            tracked.lastColor = safeColor;
        }

        if (!safeStyle.equals(tracked.lastStyle))
        {
            PovActionClip.constant(clip.style, (float) rel, safeStyle);
            tracked.lastStyle = safeStyle;
        }
    }


    /**
     * Closes all open boss bar clips cleanly at {@code endTick}.
     */
    public void finish(RecordedPovActions actions, int endTick)
    {
        Iterator<Map.Entry<UUID, TrackedBar>> it = this.activeBars.entrySet().iterator();

        while (it.hasNext())
        {
            TrackedBar tracked = it.next().getValue();
            int dur = Math.max(1, endTick - tracked.clip.tick.get());

            tracked.clip.duration.set(dur);
            tracked.clip.trimToRecording(tracked.clip.tick.get() + dur);
            it.remove();
        }
    }


    private void closeBar(UUID id, int tick)
    {
        TrackedBar tracked = this.activeBars.remove(id);

        if (tracked == null)
        {
            return;
        }

        int dur = Math.max(1, tick - tracked.clip.tick.get());

        tracked.clip.duration.set(dur);
        tracked.clip.trimToRecording(tracked.clip.tick.get() + dur);
    }


    private int allocateBossBarLayer(RecordedPovActions actions, int tick)
    {
        for (int candidate = RecordedPovActions.LAYER_BOSS_BAR_MIN; candidate <= RecordedPovActions.LAYER_BOSS_BAR_MAX; candidate++)
        {
            boolean occupied = false;

            for (TrackedBar tracked : this.activeBars.values())
            {
                if (tracked.clip.layer.get() == candidate)
                {
                    occupied = true;

                    break;
                }
            }

            if (!occupied)
            {
                return candidate;
            }
        }

        BossBarPovActionClip probe = new BossBarPovActionClip();

        probe.tick.set(tick);
        probe.duration.set(1);

        return actions.findSeededLayer(probe);
    }


    private static final class TrackedBar
    {
        public final BossBarPovActionClip clip;
        public String lastName;
        public float lastPercent;
        public String lastColor;
        public String lastStyle;


        public TrackedBar(BossBarPovActionClip clip, String lastName, float lastPercent, String lastColor, String lastStyle)
        {
            this.clip = clip;
            this.lastName = lastName;
            this.lastPercent = lastPercent;
            this.lastColor = lastColor;
            this.lastStyle = lastStyle;
        }
    }
}
