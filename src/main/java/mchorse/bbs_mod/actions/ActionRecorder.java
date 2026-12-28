package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;
import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.utils.clips.Clips;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import java.util.HashMap;
import java.util.Map;

public class ActionRecorder
{
    private static volatile boolean suppressNativeChatAndCommands;

    private Project film;
    private ServerPlayerEntity entity;
    private ServerWorld world;
    private Clips clips = new Clips("...", BBSMod.getFactoryActionClips());
    private int tick;
    private int countdown;
    private int initialTick;
    private int recordingReplayId = -1;

    /** The use clip still being held down, so its duration can keep growing. */
    private UseItemActionClip useClip;

    /** The last block interaction, until it's known whether it opened a container. */
    private InteractBlockActionClip interactClip;
    /** Active block-break crack clips by position so their duration spans until the next stage or reset. */
    private final Map<BlockPos, BreakBlockActionClip> activeBreakClips = new HashMap<>();
    private final PlayerInventorySnapshot inventorySnapshot;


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
     * Returns whether {@code incoming} is a duplicate {@link UseItemActionClip} on the same hand
     * at the same {@code currentTick} as {@code activeUse}.
     */
    public static boolean isSameTickSameHandUse(UseItemActionClip activeUse, int currentTick, ActionClip incoming)
    {
        return activeUse != null
            && incoming instanceof UseItemActionClip incomingUse
            && isSameTickSameHandUse(activeUse.tick.get(), activeUse.hand.get(), currentTick, incomingUse.hand.get());
    }


    /**
     * Returns whether an incoming item-use action at {@code currentTick} on {@code incomingHand}
     * duplicates an active item-use action started at {@code activeTick} on {@code activeHand}.
     */
    public static boolean isSameTickSameHandUse(int activeTick, boolean activeHand, int currentTick, boolean incomingHand)
    {
        return activeTick == currentTick && activeHand == incomingHand;
    }


    public ActionRecorder(Project film, ServerPlayerEntity entity, int tick, int countdown)
    {
        this(film, entity, tick, countdown, -1);
    }


    public ActionRecorder(Project film, ServerPlayerEntity entity, int tick, int countdown, int recordingReplayId)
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
        this.inventorySnapshot = entity != null && BBSSettings.damageControl != null && BBSSettings.damageControl.get()
            ? PlayerInventorySnapshot.capture(entity)
            : null;
    }


    public void restoreInventory(ServerPlayerEntity player)
    {
        if (this.inventorySnapshot != null)
        {
            ServerPlayerEntity target = player != null ? player : this.resolvePlayer();

            this.inventorySnapshot.restore(target);
        }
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


    public Project getFilm()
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

        if (isSameTickSameHandUse(this.useClip, this.tick, clip) && clip instanceof UseItemActionClip useClip)
        {
            this.useClip.itemStack.set(useClip.itemStack.get().copy());

            return;
        }

        if (clip instanceof BreakBlockActionClip breakClip)
        {
            BlockPos pos = new BlockPos(breakClip.x.get(), breakClip.y.get(), breakClip.z.get());
            BreakBlockActionClip previous = this.activeBreakClips.get(pos);

            if (previous != null)
            {
                int span = Math.max(1, this.tick - previous.tick.get());
                previous.duration.set(span);
            }

            if (breakClip.progress.get() < 0)
            {
                this.activeBreakClips.remove(pos);
                clip.tick.set(this.tick);
                clip.duration.set(1);
                this.clips.addClip(clip);

                return;
            }

            this.activeBreakClips.put(pos, breakClip);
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

        for (BreakBlockActionClip breakClip : this.activeBreakClips.values())
        {
            breakClip.duration.set(Math.max(1, this.tick - breakClip.tick.get() + 1));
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