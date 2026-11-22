package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.mixin.client.ChatScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.TextFieldWidgetPovAccessor;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.pov.overlay.ChatMorphHelper;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.SleepingChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Captures chat input bar typing/selection/scroll, sub-tick HUD cursor motion
 * ({@code > 0.35t} &amp; {@code > 0.03} with {@code 0.1F} hold), and executed chat history
 * messages while guarding against replayed co-star echoes ({@link #replayingExternalMessage}).
 */
public class ChatRecorder
{
    private static final float CURSOR_TICK_THRESHOLD = 0.35F;
    private static final float CURSOR_POS_THRESHOLD = 0.03F;
    private static final float CURSOR_HOLD_OFFSET = 0.1F;

    private static volatile ChatRecorder activeInstance;
    private static volatile boolean replayingExternalMessage;

    private final List<PendingMessage> pendingMessages = new ArrayList<>();

    private ChatPovActionClip activeClip;
    private boolean lastBarVisible;
    private String lastText = "";
    private int lastCursorPos = -1;
    private int lastSelStart = -1;
    private int lastSelEnd = -1;
    private int lastScroll = -1;
    private boolean lastHudCursorVisible;

    private boolean hasCursor;
    private float lastCursorTick = -1F;
    private float lastCursorTx;
    private float lastCursorTy;
    private String actorName = "";


    /**
     * Binds or clears the active {@link ChatRecorder} for {@code ChatHudPovRecordMixin}.
     */
    public static void setActiveInstance(ChatRecorder recorder)
    {
        activeInstance = recorder;
    }


    /**
     * Sets the external co-star replay guard so replayed film chat messages are not re-recorded.
     */
    public static void setReplayingExternalMessage(boolean replaying)
    {
        replayingExternalMessage = replaying;
    }


    /**
     * Returns whether an external co-star chat replay is currently running.
     */
    public static boolean isReplayingExternalMessage()
    {
        return replayingExternalMessage;
    }


    /**
     * Invoked by {@code ChatHudPovRecordMixin} when a live chat message is added to {@code ChatHud}.
     */
    public static void onIncomingChatMessage(Text message)
    {
        ChatRecorder recorder = activeInstance;

        if (recorder == null || replayingExternalMessage || message == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        String formatted = toLegacyFormattedString(message);
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc != null && mc.player != null && !recorder.actorName.isEmpty())
        {
            formatted = ChatMorphHelper.replacePlayerName(formatted, mc.player.getName().getString(), recorder.actorName);
        }

        if (!formatted.isEmpty())
        {
            synchronized (recorder.pendingMessages)
            {
                recorder.pendingMessages.add(new PendingMessage(formatted));
            }
        }
    }


    public void setActorName(String actorName)
    {
        this.actorName = actorName == null ? "" : actorName;
    }


    /**
     * Converts a Minecraft {@link Text} tree into a legacy {@code §}-formatted string.
     */
    public static String toLegacyFormattedString(Text text)
    {
        if (text == null)
        {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        text.visit((Style style, String str) ->
        {
            if (str != null && !str.isEmpty())
            {
                appendStylePrefix(sb, style);
                sb.append(str);
            }

            return Optional.empty();
        }, Style.EMPTY);

        return sb.toString();
    }


    private static void appendStylePrefix(StringBuilder sb, Style style)
    {
        if (style == null || style.isEmpty())
        {
            return;
        }

        TextColor color = style.getColor();

        if (color != null)
        {
            Formatting fmt = Formatting.byName(color.getName());

            if (fmt != null && fmt.isColor())
            {
                sb.append('\u00a7').append(fmt.getCode());
            }
        }

        if (style.isBold()) sb.append("\u00a7l");
        if (style.isItalic()) sb.append("\u00a7o");
        if (style.isUnderlined()) sb.append("\u00a7n");
        if (style.isStrikethrough()) sb.append("\u00a7m");
        if (style.isObfuscated()) sb.append("\u00a7k");
    }


    /**
     * Captures chat screen state and flushes incoming messages into {@link ChatPovActionClip} at {@code tick}.
     */
    public void capture(MinecraftClient mc, RecordedPovActions actions, RecordedHudData hud, int tick, int scrolledLines)
    {
        if (mc == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            this.flushPendingMessages();
            this.finish(hud, tick);

            return;
        }

        boolean chatOpen = mc.currentScreen instanceof ChatScreen && !(mc.currentScreen instanceof SleepingChatScreen);
        List<String> drained = this.flushPendingMessages();

        if (chatOpen || !drained.isEmpty())
        {
            this.ensureClip(actions, tick);
        }

        if (this.activeClip == null)
        {
            return;
        }

        int rel = Math.max(0, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(Math.max(this.activeClip.duration.get(), rel + 1));

        for (String msg : drained)
        {
            this.recordExecutedMessage(actions, tick, msg);
        }

        if (chatOpen != this.lastBarVisible)
        {
            PovActionClip.constant(this.activeClip.chatBarVisible, (float) rel, chatOpen);
            this.lastBarVisible = chatOpen;
        }

        if (hud != null && chatOpen != this.lastHudCursorVisible)
        {
            PovActionClip.constant(hud.cursorVisible, (float) tick, chatOpen);
            this.lastHudCursorVisible = chatOpen;
        }

        if (scrolledLines != this.lastScroll)
        {
            PovActionClip.constant(this.activeClip.chatScroll, (float) rel, Math.max(0, scrolledLines));
            this.lastScroll = scrolledLines;
        }

        if (chatOpen && mc.currentScreen instanceof ChatScreenPovAccessor accessor)
        {
            TextFieldWidget field = accessor.bbs$getChatField();

            if (field != null)
            {
                this.recordChatField(field, rel);
            }

            this.sampleCursor(mc, hud, (float) tick);
        }
        else if (!chatOpen)
        {
            this.hasCursor = false;
        }
    }


    /**
     * Records a single executed chat message if {@link #replayingExternalMessage} is {@code false}.
     */
    public void recordExecutedMessage(RecordedPovActions actions, int tick, String text)
    {
        if (replayingExternalMessage || actions == null || text == null || text.isEmpty())
        {
            return;
        }

        this.ensureClip(actions, tick);

        int rel = Math.max(0, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(Math.max(this.activeClip.duration.get(), rel + 1));
        PovActionClip.constant(this.activeClip.executedText, (float) rel, text);
    }


    /**
     * Samples sub-tick HUD cursor motion while {@link ChatScreen} is open.
     */
    public void sampleCursor(MinecraftClient mc, RecordedHudData hud, float exactTick)
    {
        if (mc == null || hud == null || mc.getWindow() == null)
        {
            return;
        }

        if (!(mc.currentScreen instanceof ChatScreen) || mc.currentScreen instanceof SleepingChatScreen)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        int scaledW = Math.max(1, mc.getWindow().getScaledWidth());
        int scaledH = Math.max(1, mc.getWindow().getScaledHeight());
        double mouseX = mc.mouse.getX() * scaledW / Math.max(1, mc.getWindow().getWidth());
        double mouseY = mc.mouse.getY() * scaledH / Math.max(1, mc.getWindow().getHeight());
        float tx = (float) ((mouseX - scaledW * 0.5D) / HotbarLayoutTransform.PIXELS_PER_UNIT);
        float ty = (float) ((scaledH * 0.5D - mouseY) / HotbarLayoutTransform.PIXELS_PER_UNIT);

        this.tryRecordCursor(hud, exactTick, tx, ty);
    }


    /**
     * Records chat cursor layout if {@code > 0.35t} elapsed and position moved {@code > 0.03},
     * inserting a {@code 0.1F} hold before initial cursor jump.
     */
    public boolean tryRecordCursor(RecordedHudData hud, float exactTick, float tx, float ty)
    {
        if (hud == null)
        {
            return false;
        }

        if (this.hasCursor && exactTick - this.lastCursorTick <= CURSOR_TICK_THRESHOLD)
        {
            return false;
        }

        if (this.hasCursor && Math.abs(tx - this.lastCursorTx) <= CURSOR_POS_THRESHOLD && Math.abs(ty - this.lastCursorTy) <= CURSOR_POS_THRESHOLD)
        {
            return false;
        }

        if (!this.hasCursor && exactTick > CURSOR_HOLD_OFFSET)
        {
            Transform hold = new Transform();

            hold.translate.set(tx, ty, 0F);
            PovActionClip.linear(hud.cursorLayout, Math.max(0F, exactTick - CURSOR_HOLD_OFFSET), hold);
        }

        Transform layout = new Transform();

        layout.translate.set(tx, ty, 0F);
        PovActionClip.linear(hud.cursorLayout, exactTick, layout);

        this.hasCursor = true;
        this.lastCursorTick = exactTick;
        this.lastCursorTx = tx;
        this.lastCursorTy = ty;

        return true;
    }


    /**
     * Finalizes the active {@link ChatPovActionClip} at {@code endTick}.
     */
    public void finish(RecordedHudData hud, int endTick)
    {
        if (hud != null && this.lastHudCursorVisible)
        {
            PovActionClip.constant(hud.cursorVisible, (float) endTick, false);
            this.lastHudCursorVisible = false;
        }

        if (this.activeClip == null)
        {
            return;
        }

        int dur = Math.max(1, endTick - this.activeClip.tick.get());

        if (this.lastBarVisible)
        {
            PovActionClip.constant(this.activeClip.chatBarVisible, (float) dur, false);
            this.lastBarVisible = false;
        }

        this.activeClip.duration.set(dur);
        this.activeClip.trimToRecording(this.activeClip.tick.get() + dur);
        this.activeClip = null;
        this.hasCursor = false;
    }


    private void ensureClip(RecordedPovActions actions, int tick)
    {
        if (this.activeClip != null)
        {
            return;
        }

        this.activeClip = new ChatPovActionClip();
        this.activeClip.tick.set(tick);
        this.activeClip.duration.set(1);
        this.activeClip.layer.set(RecordedPovActions.LAYER_CHAT);
        PovActionClip.constant(this.activeClip.chatBarVisible, 0F, false);
        PovActionClip.constant(this.activeClip.showRecommendations, 0F, true);
        actions.addClip(this.activeClip);
    }


    private void recordChatField(TextFieldWidget field, int rel)
    {
        String text = field.getText() == null ? "" : field.getText();
        int cursorPos = field.getCursor();
        int selStart = cursorPos;
        int selEnd = cursorPos;

        if (field instanceof TextFieldWidgetPovAccessor accessor)
        {
            selStart = accessor.bbs$getSelectionStart();
            selEnd = accessor.bbs$getSelectionEnd();
        }

        if (!text.equals(this.lastText))
        {
            PovActionClip.constant(this.activeClip.chatText, (float) rel, text);
            this.lastText = text;
        }

        if (cursorPos != this.lastCursorPos)
        {
            PovActionClip.constant(this.activeClip.chatCursorPos, (float) rel, cursorPos);
            this.lastCursorPos = cursorPos;
        }

        if (selStart != this.lastSelStart)
        {
            PovActionClip.constant(this.activeClip.chatSelStart, (float) rel, selStart);
            this.lastSelStart = selStart;
        }

        if (selEnd != this.lastSelEnd)
        {
            PovActionClip.constant(this.activeClip.chatSelEnd, (float) rel, selEnd);
            this.lastSelEnd = selEnd;
        }
    }


    private List<String> flushPendingMessages()
    {
        List<String> copy = new ArrayList<>();

        synchronized (this.pendingMessages)
        {
            for (PendingMessage msg : this.pendingMessages)
            {
                copy.add(msg.text);
            }

            this.pendingMessages.clear();
        }

        return copy;
    }


    private record PendingMessage(String text)
    {}


    /**
     * Duck interface exposing {@code ChatHud.scrolledLines}.
     */
    public interface ChatScrollAccessor
    {
        public int bbs$getScrolledLines();
    }
}
