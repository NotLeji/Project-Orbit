package mchorse.bbs_mod.pov.overlay;

import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Aggregates {@code executed_text} messages across all film replays, applies {@code 200t} display
 * plus {@code 20t} fade tail, filters {@code \u0001HIDE_HUD\u0001}, and renders {@code §}-formatted history.
 */
public class ChatHistoryRenderer
{
    public static final float FULL_DISPLAY_TICKS = 200F;
    public static final float FADE_TAIL_TICKS = 20F;
    public static final int MAX_HUD_LINES = 10;
    public static final int MAX_OPEN_LINES = 20;
    public static final int CHAT_WIDTH = 320;


    /**
     * Computes chat line opacity in {@code [0, 1]} from message age in ticks.
     */
    public static float computeHudAlpha(float ageTicks, boolean chatOpen)
    {
        if (ageTicks < 0F)
        {
            return 0F;
        }

        if (chatOpen || ageTicks < FULL_DISPLAY_TICKS)
        {
            return 1F;
        }

        float fadeProgress = ageTicks - FULL_DISPLAY_TICKS;

        if (fadeProgress >= FADE_TAIL_TICKS)
        {
            return 0F;
        }

        return MathUtils.clamp(1F - fadeProgress / FADE_TAIL_TICKS, 0F, 1F);
    }


    /**
     * Collects all executed chat entries emitted across {@code film} up to {@code cursor}.
     */
    public static List<ChatEntry> collectEntries(Film film, Replay fallbackReplay, float cursor)
    {
        List<ChatEntry> entries = new ArrayList<>();

        if (film != null)
        {
            for (Replay replay : film.replays.getList())
            {
                if (replay.enabled.get())
                {
                    collectFromReplay(replay, cursor, entries);
                }
            }
        }
        else if (fallbackReplay != null)
        {
            collectFromReplay(fallbackReplay, cursor, entries);
        }

        entries.sort(Comparator.comparingDouble(ChatEntry::emitTick));

        return entries;
    }


    /**
     * Collects all executed chat entries across multiple {@link RecordedPovActions} timelines up to {@code cursor}.
     */
    public static List<ChatEntry> collectEntriesFromTimelines(List<RecordedPovActions> timelines, float cursor)
    {
        List<ChatEntry> entries = new ArrayList<>();

        if (timelines != null)
        {
            for (RecordedPovActions actions : timelines)
            {
                collectFromActions(actions, cursor, entries);
            }
        }

        entries.sort(Comparator.comparingDouble(ChatEntry::emitTick));

        return entries;
    }


    private static void collectFromReplay(Replay replay, float cursor, List<ChatEntry> entries)
    {
        float replayTick = replay.getTick(cursor);
        String localPlayerName = resolveLocalPlayerName();
        String replayNameTag = replay.nameTag.get();
        int startIndex = entries.size();

        collectFromActions(replay.povActions, replayTick, entries);
        collectLegacyChatActions(replay, replayTick, entries);

        if (!localPlayerName.isEmpty() && replayNameTag != null && !replayNameTag.isEmpty())
        {
            for (int i = startIndex; i < entries.size(); i++)
            {
                ChatEntry entry = entries.get(i);
                String replaced = ChatMorphHelper.replacePlayerName(entry.text(), localPlayerName, replayNameTag);

                if (!replaced.equals(entry.text()))
                {
                    entries.set(i, new ChatEntry(entry.emitTick(), replaced));
                }
            }
        }

        collectLiveActorDeath(replay, cursor, localPlayerName, replayNameTag, entries);
    }


    private static void collectLegacyChatActions(Replay replay, float replayTick, List<ChatEntry> entries)
    {
        if (replay == null)
        {
            return;
        }

        collectFromLegacyClips(replay.actions, replayTick, entries);
    }


    /**
     * Collects enabled legacy {@link ChatActionClip} messages from {@code actions} up to {@code replayTick}.
     */
    public static void collectFromLegacyClips(Clips actions, float replayTick, List<ChatEntry> entries)
    {
        if (actions == null || entries == null)
        {
            return;
        }

        for (Clip clip : actions.get())
        {
            if (!clip.enabled.get() || !(clip instanceof ChatActionClip chatClip))
            {
                continue;
            }

            float emitTick = clip.tick.get();

            if (emitTick > replayTick)
            {
                continue;
            }

            String text = StringUtils.processColoredText(chatClip.message.get());

            if (!text.isEmpty())
            {
                entries.add(new ChatEntry(emitTick, text));
            }
        }
    }


    private static void collectLiveActorDeath(Replay replay, float cursor, String localPlayerName, String replayNameTag, List<ChatEntry> entries)
    {
        LiveActorState live = PovOverlayRenderer.resolveLiveActorState(replay);

        if (live == null || !live.dead || live.deathTick < 0 || live.deathTick > cursor || live.deathMessage == null || live.deathMessage.isEmpty())
        {
            return;
        }

        String text = ChatMorphHelper.replacePlayerName(live.deathMessage, localPlayerName, replayNameTag);

        if (text.isEmpty())
        {
            return;
        }

        for (ChatEntry existing : entries)
        {
            if (Math.abs(existing.emitTick() - live.deathTick) <= 2F && text.equals(existing.text()))
            {
                return;
            }
        }

        entries.add(new ChatEntry(live.deathTick, text));
    }


    private static String resolveLocalPlayerName()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc != null && mc.player != null ? mc.player.getName().getString() : "";
    }


    private static void collectFromActions(RecordedPovActions actions, float replayTick, List<ChatEntry> entries)
    {
        if (actions == null)
        {
            return;
        }

        for (Clip clip : actions.get())
        {
            if (!clip.enabled.get() || !(clip instanceof ChatPovActionClip chat))
            {
                continue;
            }

            float clipStart = chat.tick.get();

            for (Keyframe<String> kf : chat.executedText.getKeyframes())
            {
                float emitTick = clipStart + kf.getTick();

                if (emitTick > replayTick)
                {
                    continue;
                }

                String raw = kf.getValue();

                if (raw == null || raw.isEmpty() || ChatPovActionClip.isHiddenFromHud(raw))
                {
                    continue;
                }

                String text = ChatPovActionClip.stripHideHudPrefix(raw);

                if (!text.isEmpty())
                {
                    entries.add(new ChatEntry(emitTick, text));
                }
            }
        }
    }


    /**
     * Renders aggregated chat history at bottom-left HUD coordinates.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Film film, Replay activeReplay,
        float exactTick, int originX, int originY, int width, int height, boolean chatOpen, int scrollOffset)
    {
        if (drawContext == null || mc == null || mc.textRenderer == null)
        {
            return;
        }

        List<ChatEntry> entries = collectEntries(film, activeReplay, exactTick);

        if (entries.isEmpty())
        {
            return;
        }

        TextRenderer font = mc.textRenderer;
        int chatWidth = Math.min(CHAT_WIDTH, Math.max(80, width - 20));
        List<RenderedLine> lines = new ArrayList<>();

        for (ChatEntry entry : entries)
        {
            float alpha = computeHudAlpha(exactTick - entry.emitTick(), chatOpen);

            if (alpha <= 0.01F)
            {
                continue;
            }

            List<OrderedText> wrapped = font.wrapLines(Text.literal(entry.text()), chatWidth);

            for (OrderedText line : wrapped)
            {
                lines.add(new RenderedLine(line, alpha));
            }
        }

        if (lines.isEmpty())
        {
            return;
        }

        int maxVisible = chatOpen ? MAX_OPEN_LINES : MAX_HUD_LINES;
        int total = lines.size();
        int clampedScroll = chatOpen ? Math.max(0, Math.min(Math.max(0, total - maxVisible), scrollOffset)) : 0;
        int endIndex = total - clampedScroll;
        int startIndex = Math.max(0, endIndex - maxVisible);

        int baseX = originX + 4;
        int baseY = originY + height - 40;
        int row = 0;
        float bgOpacity = mc.options != null ? mc.options.getTextBackgroundOpacity(ChatInputBarRenderer.DEFAULT_BG_OPACITY) : ChatInputBarRenderer.DEFAULT_BG_OPACITY;

        for (int i = endIndex - 1; i >= startIndex; i--)
        {
            RenderedLine line = lines.get(i);
            int alphaByte = Math.max(4, Math.min(255, Math.round(line.alpha() * 255F)));
            int bgAlpha = Math.max(2, Math.round(line.alpha() * bgOpacity * 255F));
            int y = baseY - row * 9;

            drawContext.fill(baseX - 2, y - 1, baseX + chatWidth + 4, y + 8, bgAlpha << 24);
            drawContext.drawTextWithShadow(font, line.text(), baseX, y, (alphaByte << 24) | 0x00FFFFFF);
            row++;
        }
    }


    public record ChatEntry(float emitTick, String text)
    {}


    private record RenderedLine(OrderedText text, float alpha)
    {}
}
