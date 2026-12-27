package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionRecorder;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.pov.actions.BossBarPovActionClip;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.ToastPovActionClip;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.overlay.ChatMorphHelper;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Coordinates all 11 POV sub-recorders for a single {@link Recorder} take,
 * handles sub-tick cursor sampling, co-star chat replay, and merges recorded
 * keyframes/actions onto the target {@link Character} cleanly.
 */
public class PovRecordingSession
{
    private static volatile PovRecordingSession activeSession;

    public final RecordedPovActions actions = new RecordedPovActions();

    private final int startTick;
    private final HudRecorder hudRecorder = new HudRecorder();
    private final HandRecorder handRecorder = new HandRecorder();
    private final GuiRecorder guiRecorder = new GuiRecorder();
    private final CameraShakeRecorder cameraShakeRecorder = new CameraShakeRecorder();
    private final MenuRecorder menuRecorder = new MenuRecorder();
    private final ParticleRecorder particleRecorder = new ParticleRecorder();
    private final BossBarRecorder bossBarRecorder = new BossBarRecorder();
    private final ChatRecorder chatRecorder = new ChatRecorder();
    private final StatusEffectRecorder statusEffectRecorder = new StatusEffectRecorder();
    private final ScreenEffectRecorder screenEffectRecorder = new ScreenEffectRecorder();
    private final ToastRecorder toastRecorder = new ToastRecorder();

    private final Map<String, Integer> lastCostarChatTick = new HashMap<>();

    private boolean activated;
    private boolean finished;


    /**
     * Returns the currently active {@link PovRecordingSession}, or {@code null}.
     */
    public static PovRecordingSession getActive()
    {
        return activeSession;
    }


    /**
     * Samples sub-tick cursor coordinates from {@code BBSRendering.onWorldRenderEnd}.
     */
    public static void sampleCursor(float tickDelta)
    {
        PovRecordingSession session = activeSession;

        if (session == null || !session.activated || session.finished)
        {
            return;
        }

        Recorder recorder = BBSModClient.getFilms().getRecorder();

        if (recorder == null || recorder.hasNotStarted() || recorder.tick < 0)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null)
        {
            return;
        }

        float exactTick = recorder.tick + tickDelta;

        session.guiRecorder.sampleCursor(mc, recorder.keyframes.hud, exactTick);
        session.menuRecorder.sampleCursor(mc, recorder.keyframes.hud, exactTick);
        session.chatRecorder.sampleCursor(mc, recorder.keyframes.hud, exactTick);
    }


    /**
     * Merges recorded POV keyframes and action clips onto {@code target}, inserting
     * pre- and post-{@code compressItemChannels()} boundary holds, slicing via
     * {@link ActiveRecordingRange} when {@code outside == true}, and preserving the
     * 17 authored HUD/Hand channels when {@code outside == false}.
     */
    public static void applyRecordedToReplay(
        Character target,
        CharacterKeyframes recordedKeyframes,
        RecordedPovActions recordedActions,
        int startTick,
        int endTick,
        int clipEndTick,
        boolean outside
    )
    {
        if (target == null)
        {
            return;
        }

        applyRecorded(target.keyframes, target.povActions, recordedKeyframes, recordedActions, startTick, endTick, clipEndTick, outside);
    }


    /**
     * Merges recorded POV keyframes and action clips directly onto {@code targetKeyframes} and
     * {@code targetActions}, inserting pre- and post-{@code compressItemChannels()} boundary holds,
     * slicing via {@link ActiveRecordingRange} when {@code outside == true}, and preserving the
     * 17 authored HUD/Hand channels when {@code outside == false}.
     */
    public static void applyRecorded(
        CharacterKeyframes targetKeyframes,
        RecordedPovActions targetActions,
        CharacterKeyframes recordedKeyframes,
        RecordedPovActions recordedActions,
        int startTick,
        int endTick,
        int clipEndTick,
        boolean outside
    )
    {
        if (targetKeyframes == null || recordedKeyframes == null)
        {
            return;
        }

        int safeEndTick = Math.max(startTick, endTick);
        int safeClipEndTick = Math.max(startTick + 1, clipEndTick);

        BBSLog.info(
            "POV", "REC_MERGE",
            "startTick", startTick,
            "endTick", safeEndTick,
            "clipEndTick", safeClipEndTick,
            "outside", outside,
            "clipCount", recordedActions == null ? 0 : recordedActions.get().size()
        );

        HudRecorder.addRecordingEndKeyframes(recordedKeyframes, startTick, safeEndTick);
        recordedKeyframes.compressItemChannels();
        HudRecorder.addNativeItemBoundaryKeyframes(recordedKeyframes, startTick, safeEndTick);

        if (outside)
        {
            ActiveRecordingRange.set(startTick, safeEndTick);

            try
            {
                targetKeyframes.copyOver(recordedKeyframes, 0);
            }
            finally
            {
                ActiveRecordingRange.clear();
            }

            if (targetActions != null)
            {
                targetActions.trimForRecordingRange(startTick, safeClipEndTick);

                if (recordedActions != null)
                {
                    addRecordedActionClips(targetActions, recordedActions);
                }
            }

            return;
        }

        for (KeyframeChannel<?> channel : targetKeyframes.getChannels())
        {
            String id = channel.getId();

            if (RecordedHandData.isAuthoredChannel(id))
            {
                continue;
            }

            boolean isCursor = "hotbar_cursor_layout".equals(id) || "hotbar_cursor_visible".equals(id) || "hotbar_cursor_item".equals(id);

            if (isCursor)
            {
                channel.removeAll();
            }

            Object srcObj = recordedKeyframes.get(id);

            if (srcObj instanceof KeyframeChannel<?> src && !src.isEmpty())
            {
                channel.copyOver(src, 0);
            }
            else if (!isCursor && (id.startsWith("hotbar_") || id.startsWith("pov_hand_")))
            {
                channel.removeAll();
            }
        }

        if (targetActions != null)
        {
            targetActions.clearClips();

            if (recordedActions != null)
            {
                addRecordedActionClips(targetActions, recordedActions);
            }
        }
    }


    private static void addRecordedActionClips(RecordedPovActions targetActions, RecordedPovActions recordedActions)
    {
        for (Clip clip : recordedActions.get())
        {
            Clip copy = clip.copy();

            if (copy instanceof ToastPovActionClip || copy instanceof BossBarPovActionClip)
            {
                copy.layer.set(targetActions.findSeededLayer(copy));
            }
            else if (copy instanceof PovActionClip actionClip)
            {
                copy.layer.set(actionClip.getDefaultLayer());
            }

            targetActions.addClip(copy);
        }
    }


    public PovRecordingSession(Project film, CharacterKeyframes keyframes, int replayId, int startTick)
    {
        this.startTick = Math.max(0, startTick);
        this.seedInitialCursor(film, keyframes, replayId, this.startTick);

        Character target = film == null ? null : CollectionUtils.getSafe(film.replays.getList(), replayId);
        String actorName = ChatMorphHelper.resolveActorName(target);

        this.chatRecorder.setActorName(actorName);
        this.menuRecorder.setActorName(actorName);
    }


    /**
     * Replays co-star {@link ChatPovActionClip} {@code executedText} messages onto the local
     * {@code ChatHud} wrapped in {@link ChatRecorder#setReplayingExternalMessage(boolean)} so
     * co-star dialogue is visible to the actor without being double-recorded.
     */
    public void replayCostarChat(Project film, int recordingReplayId, int tick)
    {
        if (film == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.inGameHud == null || mc.inGameHud.getChatHud() == null)
        {
            return;
        }

        List<Character> replays = film.replays.getList();

        for (int i = 0; i < replays.size(); i++)
        {
            if (i == recordingReplayId)
            {
                continue;
            }

            Character replay = replays.get(i);

            if (!replay.enabled.get())
            {
                continue;
            }

            int wrappedTick = replay.getTick(tick);
            String replayKey = replay.getId() + "#" + i;
            Integer lastTick = this.lastCostarChatTick.get(replayKey);

            if (lastTick != null && lastTick == wrappedTick)
            {
                continue;
            }

            this.lastCostarChatTick.put(replayKey, wrappedTick);
            this.emitCostarMessagesAtTick(mc, replay, wrappedTick);
        }
    }


    /**
     * Captures one tick across all HUD, Hand, and enabled POV Action recorders.
     */
    public void captureTick(MinecraftClient mc, CharacterKeyframes keyframes, int tick)
    {
        if (this.finished || mc == null || keyframes == null)
        {
            return;
        }

        ClientPlayerEntity player = mc.player;

        if (player == null)
        {
            return;
        }

        if (!this.activated)
        {
            this.activate();
            this.hudRecorder.ensureStartRecordingBounds(keyframes, this.startTick);
        }

        int scrolledLines = 0;

        if (mc.inGameHud != null && mc.inGameHud.getChatHud() instanceof ChatRecorder.ChatScrollAccessor accessor)
        {
            scrolledLines = accessor.bbs$getScrolledLines();
        }

        this.hudRecorder.capture(mc, player, keyframes, tick);
        this.handRecorder.capture(mc, player, keyframes, tick);
        this.guiRecorder.capture(mc, this.actions, keyframes.hud, tick);
        this.cameraShakeRecorder.capture(player, this.actions, tick);
        this.menuRecorder.capture(mc, player, this.actions, keyframes.hud, tick);
        this.particleRecorder.capture(player, this.actions, tick);
        this.bossBarRecorder.capture(mc, this.actions, tick);
        this.chatRecorder.capture(mc, this.actions, keyframes.hud, tick, scrolledLines);
        this.statusEffectRecorder.capture(player, this.actions, tick);
        this.screenEffectRecorder.capture(mc, player, this.actions, tick);
        this.toastRecorder.capture(this.actions, tick);
    }


    /**
     * Finalizes all sub-recorders, clears static mixin hooks, and writes end recording bounds.
     */
    public void finish(CharacterKeyframes keyframes, int endTick, int clipEndTick)
    {
        if (this.finished)
        {
            return;
        }

        this.finished = true;
        this.deactivate();

        if (!this.activated || keyframes == null)
        {
            return;
        }

        int safeEnd = Math.max(this.startTick, endTick);
        int safeClipEnd = Math.max(this.startTick + 1, clipEndTick);

        BBSLog.info(
            "POV", "REC_STOP",
            "startTick", this.startTick,
            "endTick", safeEnd,
            "clipEndTick", safeClipEnd,
            "clipCount", this.actions.get().size()
        );

        this.guiRecorder.finish(keyframes.hud, safeClipEnd);
        this.cameraShakeRecorder.ensureBakingBounds(this.actions, safeClipEnd);
        this.menuRecorder.finish(keyframes.hud, safeClipEnd);
        this.particleRecorder.finish(this.actions, safeClipEnd);
        this.bossBarRecorder.finish(this.actions, safeClipEnd);
        this.chatRecorder.finish(keyframes.hud, safeClipEnd);
        this.statusEffectRecorder.finish(this.actions, safeClipEnd);
        this.screenEffectRecorder.finish(this.actions, safeClipEnd);
        this.toastRecorder.finish(this.actions, safeClipEnd);

        this.hudRecorder.ensureEndRecordingBounds(keyframes, safeEnd);
        this.handRecorder.ensureEndRecordingBounds(keyframes, safeEnd);
    }


    private void seedInitialCursor(Project film, CharacterKeyframes keyframes, int replayId, int startTick)
    {
        if (keyframes == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        Transform initialLayout = new Transform();
        Character target = film == null ? null : CollectionUtils.getSafe(film.replays.getList(), replayId);

        if (target != null && !target.keyframes.hud.cursorLayout.isEmpty())
        {
            Transform sampled = target.keyframes.hud.cursorLayout.interpolate((float) startTick);

            if (sampled != null)
            {
                initialLayout.copy(sampled);
            }
        }

        PovActionClip.linear(keyframes.hud.cursorLayout, (float) startTick, initialLayout);
        PovActionClip.constant(keyframes.hud.cursorVisible, (float) startTick, false);
        PovActionClip.constant(keyframes.hud.cursorItem, (float) startTick, ItemStack.EMPTY);
    }


    private void emitCostarMessagesAtTick(MinecraftClient mc, Character replay, int wrappedTick)
    {
        for (Clip clip : replay.povActions.getClips(wrappedTick))
        {
            if (!clip.enabled.get() || !(clip instanceof ChatPovActionClip chat))
            {
                continue;
            }

            int rel = wrappedTick - chat.tick.get();

            for (Keyframe<String> kf : chat.executedText.getKeyframes())
            {
                if ((int) Math.floor(kf.getTick()) != rel)
                {
                    continue;
                }

                String raw = kf.getValue();

                if (raw == null || raw.isEmpty() || ChatPovActionClip.isHiddenFromHud(raw))
                {
                    continue;
                }

                String display = ChatPovActionClip.stripHideHudPrefix(raw);

                if (display.isEmpty())
                {
                    continue;
                }

                ChatRecorder.setReplayingExternalMessage(true);

                try
                {
                    mc.inGameHud.getChatHud().addMessage(Text.literal(display));
                }
                finally
                {
                    ChatRecorder.setReplayingExternalMessage(false);
                }
            }
        }
    }


    private void activate()
    {
        this.activated = true;
        activeSession = this;

        GuiRecorder.setActiveInstance(this.guiRecorder);
        ChatRecorder.setActiveInstance(this.chatRecorder);
        ToastRecorder.setActiveInstance(this.toastRecorder);
        ParticleRecorder.setActiveInstance(this.particleRecorder);
        ActionRecorder.setSuppressNativeChatAndCommands(true);

        BBSLog.info("POV", "REC_START", "startTick", this.startTick);
    }


    private void deactivate()
    {
        if (activeSession == this)
        {
            activeSession = null;
        }

        GuiRecorder.setActiveInstance(null);
        ChatRecorder.setActiveInstance(null);
        ToastRecorder.setActiveInstance(null);
        ParticleRecorder.setActiveInstance(null);
        ActionRecorder.setSuppressNativeChatAndCommands(false);
    }
}
