package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.server.world.ServerWorld;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ActionRecorder
{
    private static volatile boolean suppressNativeChatAndCommands;

    private Film film;
    private ServerPlayerEntity entity;
    private ServerWorld world;
    private Clips clips = new Clips("...", BBSMod.getFactoryActionClips());
    private final Map<Integer, Clips> otherReplayClips = new LinkedHashMap<>();
    private int tick;
    private int countdown;
    private int initialTick;
    private int recordingReplayId = -1;

    /** The use clip still being held down, so its duration can keep growing. */
    private UseItemActionClip useClip;

    /** The last block interaction, until it's known whether it opened a container. */
    private InteractBlockActionClip interactClip;


    /**
     * Enables or disables suppression of native {@link ChatActionClip} and {@link CommandActionClip}
     * while client POV recording is active so chat is not double-recorded.
     */
    public static void setSuppressNativeChatAndCommands(boolean suppress)
    {
        suppressNativeChatAndCommands = suppress;
    }


    /**
     * Returns whether native chat/command action recording is suppressed for POV recording.
     */
    public static boolean isSuppressNativeChatAndCommands()
    {
        return suppressNativeChatAndCommands;
    }


    /**
     * Returns whether {@code clip} should be skipped while POV recording is active.
     */
    public static boolean shouldSuppressClip(ActionClip clip)
    {
        return suppressNativeChatAndCommands && (clip instanceof ChatActionClip || clip instanceof CommandActionClip);
    }


    /**
     * Merges preserved non-damage clips from {@code existing} at or after {@code startTick}
     * (shifted relative to {@code startTick}) with newly recorded clips in {@code recorded}.
     */
    public static Clips mergeOtherReplayClips(Clips existing, Clips recorded, int startTick)
    {
        Clips merged = new Clips("...", existing != null ? existing.getFactory() : (recorded != null ? recorded.getFactory() : BBSMod.getFactoryActionClips()));

        if (existing != null)
        {
            for (Clip clip : existing.get())
            {
                if (clip.tick.get() >= startTick && !(clip instanceof DamageActionClip))
                {
                    Clip copy = clip.copy();

                    copy.tick.set(clip.tick.get() - startTick);
                    merged.addClip(copy);
                }
            }
        }

        if (recorded != null)
        {
            for (Clip clip : recorded.get())
            {
                merged.addClip(clip.copy());
            }
        }

        merged.sortLayers();

        return merged;
    }


    public ActionRecorder(Film film, ServerPlayerEntity entity, int tick, int countdown)
    {
        this(film, entity, tick, countdown, -1);
    }


    public ActionRecorder(Film film, ServerPlayerEntity entity, int tick, int countdown, int recordingReplayId)
    {
        this.film = film;
        this.entity = entity;
        /* Remembered rather than asked for later: the take is held against the world it started
         * in, and a player who walks through a portal mid-recording must not leave that hold
         * behind in a world nobody will release. */
        this.world = entity == null ? null : entity.getServerWorld();
        this.tick = tick;
        this.countdown = countdown;
        this.initialTick = tick;
        this.recordingReplayId = recordingReplayId;
    }


    public ServerPlayerEntity resolvePlayer()
    {
        if (this.entity != null && this.entity.isRemoved() && this.world != null && this.world.getServer() != null)
        {
            ServerPlayerEntity live = this.world.getServer().getPlayerManager().getPlayer(this.entity.getUuid());

            if (live != null)
            {
                this.entity = live;
            }
        }

        return this.entity;
    }


    public void addForReplay(String replayId, ActionClip clip)
    {
        if (this.countdown > 0 || clip == null || replayId == null || replayId.isEmpty() || this.film == null)
        {
            return;
        }

        int index = this.findReplayIndex(replayId);

        if (index < 0 || index == this.recordingReplayId)
        {
            return;
        }

        clip.tick.set(this.tick);
        clip.duration.set(1);

        this.otherReplayClips
            .computeIfAbsent(index, (k) -> new Clips("...", BBSMod.getFactoryActionClips()))
            .addClip(clip);
    }


    /**
     * Composes merged action clips for other replays that received recorded actions (such as
     * {@link DamageActionClip}) during this take, preserving their non-damage clips at or after
     * {@code startTick} while overwriting damage clips in that range.
     */
    public Map<Integer, Clips> composeOtherReplayClips(int startTick)
    {
        Map<Integer, Clips> result = new LinkedHashMap<>();

        if (this.film == null || this.otherReplayClips.isEmpty())
        {
            return result;
        }

        List<Replay> replays = this.film.replays.getList();

        for (Map.Entry<Integer, Clips> entry : this.otherReplayClips.entrySet())
        {
            int index = entry.getKey();
            Clips recorded = entry.getValue();

            if (recorded == null || recorded.get().isEmpty())
            {
                continue;
            }

            Replay replay = CollectionUtils.getSafe(replays, index);
            Clips existing = replay == null ? null : replay.actions;

            result.put(index, mergeOtherReplayClips(existing, recorded, startTick));
        }

        return result;
    }


    private int findReplayIndex(String replayId)
    {
        List<Replay> replays = this.film.replays.getList();

        for (int i = 0; i < replays.size(); i++)
        {
            if (replayId.equals(replays.get(i).getId()))
            {
                return i;
            }
        }

        return -1;
    }

    public Film getFilm()
    {
        return this.film;
    }

    public ServerWorld getWorld()
    {
        return this.world;
    }

    public Clips getClips()
    {
        return this.clips;
    }

    public int getInitialTick()
    {
        return this.initialTick;
    }


    public int getRecordingReplayId()
    {
        return this.recordingReplayId;
    }

    public Clips composeClips()
    {
        Clips clips = this.clips;

        clips.sortLayers();

        return clips;
    }

    public void add(ActionClip clip)
    {
        if (this.countdown > 0)
        {
            return;
        }

        if (shouldSuppressClip(clip))
        {
            return;
        }

        clip.tick.set(this.tick);
        clip.duration.set(1);

        this.clips.addClip(clip);

        if (clip instanceof UseItemActionClip useClip)
        {
            this.useClip = useClip;
        }
        else if (clip instanceof InteractBlockActionClip interactClip)
        {
            this.interactClip = interactClip;
        }
    }

    public void tick(ServerPlayerEntity player)
    {
        if (this.countdown > 0)
        {
            this.countdown -= 1;

            return;
        }

        this.trackItemUse(player);
        this.trackContainer(player);

        if (player.handSwingTicks == -1)
        {
            this.add(new SwipeActionClip());

            if (BBSSettings.recordingSwipeDamage.get())
            {
                AttackActionClip clip = new AttackActionClip();

                clip.damage.set(2F);
                this.add(clip);
            }
        }

        this.tick += 1;
    }

    /**
     * Grows the last "use item" clip for as long as the player keeps holding the
     * item up: the clip is born when {@code ItemStack.use} fires and would
     * otherwise stay one tick long, so a shield held for three seconds or a bow
     * drawn and held would play back as a blink. Everything that reads the use
     * out of a take reads exactly this duration.
     */
    private void trackItemUse(ServerPlayerEntity player)
    {
        if (this.useClip == null)
        {
            return;
        }

        boolean sameHand = player.getActiveHand() == (this.useClip.hand.get() ? Hand.MAIN_HAND : Hand.OFF_HAND);

        if (player.isUsingItem() && sameHand)
        {
            this.useClip.duration.set(Math.max(1, this.tick - this.useClip.tick.get() + 1));
        }
        else
        {
            this.useClip = null;
        }
    }

    /**
     * Grows the last block interaction for as long as the container it opened
     * stays open (LUCKYWAY). The clip is born inside the interaction itself,
     * before the screen it leads to is up, so the first tick after it is the
     * one that knows whether there was a container at all - and from then on
     * the clip is exactly as long as the player kept the chest open. Playback
     * holds the lid up for precisely this stretch.
     */
    private void trackContainer(ServerPlayerEntity player)
    {
        if (this.interactClip == null)
        {
            return;
        }

        if (player.currentScreenHandler != player.playerScreenHandler)
        {
            this.interactClip.duration.set(Math.max(1, this.tick - this.interactClip.tick.get() + 1));
        }
        else
        {
            this.interactClip = null;
        }
    }
}