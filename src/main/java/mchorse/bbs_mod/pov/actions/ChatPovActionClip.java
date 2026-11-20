package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * POV action clip storing chat input bar state, selection/scroll, recommendations,
 * and executed HUD/history messages.
 */
public class ChatPovActionClip extends PovActionClip
{
    public static final String HIDE_HUD_PREFIX = "\u0001HIDE_HUD\u0001";

    public final KeyframeChannel<String> chatText = new KeyframeChannel<>("chat_text", KeyframeFactories.STRING);
    public final KeyframeChannel<Boolean> chatBarVisible = new KeyframeChannel<>("chat_bar_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> chatCursorPos = new KeyframeChannel<>("chat_cursor_pos", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> chatSelStart = new KeyframeChannel<>("chat_sel_start", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> chatSelEnd = new KeyframeChannel<>("chat_sel_end", KeyframeFactories.INTEGER);
    public final KeyframeChannel<String> executedText = new KeyframeChannel<>("executed_text", KeyframeFactories.STRING);
    public final KeyframeChannel<Integer> chatScroll = new KeyframeChannel<>("chat_scroll", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> showRecommendations = new KeyframeChannel<>("show_recommendations", KeyframeFactories.BOOLEAN);


    public static boolean isHiddenFromHud(String raw)
    {
        return raw != null && raw.startsWith(HIDE_HUD_PREFIX);
    }


    public static String stripHideHudPrefix(String raw)
    {
        if (raw == null)
        {
            return "";
        }

        return isHiddenFromHud(raw) ? raw.substring(HIDE_HUD_PREFIX.length()) : raw;
    }


    public static String withHideHudPrefix(String text, boolean hideFromHud)
    {
        String stripped = stripHideHudPrefix(text);

        return hideFromHud ? HIDE_HUD_PREFIX + stripped : stripped;
    }


    public ChatPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_CHAT);

        this.add(this.chatText);
        this.add(this.chatBarVisible);
        this.add(this.chatCursorPos);
        this.add(this.chatSelStart);
        this.add(this.chatSelEnd);
        this.add(this.executedText);
        this.add(this.chatScroll);
        this.add(this.showRecommendations);
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_CHAT;
    }


    @Override
    protected Clip create()
    {
        return new ChatPovActionClip();
    }
}
