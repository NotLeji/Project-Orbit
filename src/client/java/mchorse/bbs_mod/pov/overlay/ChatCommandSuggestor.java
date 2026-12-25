package mchorse.bbs_mod.pov.overlay;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.command.CommandSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Brigadier-backed command suggestion popup for POV chat input bars (up to 10 suggestions),
 * augmented with replay/morph actor names from {@link ChatMorphHelper}.
 */
public class ChatCommandSuggestor
{
    public static final int MAX_SUGGESTIONS = 10;


    /**
     * Collects up to {@value #MAX_SUGGESTIONS} suggestion strings for {@code input} at {@code cursorPos}.
     */
    public static List<String> collectSuggestions(MinecraftClient mc, Project film, String input, int cursorPos)
    {
        List<String> results = new ArrayList<>();

        if (input == null || !input.startsWith("/"))
        {
            return results;
        }

        int safeCursor = MathUtils.clamp(cursorPos, 1, input.length());
        String rawCommand = input.substring(1);
        int cmdCursor = Math.max(0, safeCursor - 1);

        if (mc != null && mc.player != null && mc.player.networkHandler != null)
        {
            CommandDispatcher<CommandSource> dispatcher = mc.player.networkHandler.getCommandDispatcher();
            CommandSource source = mc.player.networkHandler.getCommandSource();

            if (dispatcher != null && source != null)
            {
                try
                {
                    ParseResults<CommandSource> parse = dispatcher.parse(rawCommand, source);
                    CompletableFuture<Suggestions> future = dispatcher.getCompletionSuggestions(parse, cmdCursor);
                    Suggestions suggestions = future.getNow(null);

                    if (suggestions != null)
                    {
                        for (Suggestion suggestion : suggestions.getList())
                        {
                            if (results.size() >= MAX_SUGGESTIONS)
                            {
                                break;
                            }

                            results.add(suggestion.getText());
                        }
                    }
                }
                catch (Throwable ignored)
                {
                    /* Ignore offline or incomplete command parse errors */
                }
            }
        }

        if (results.size() < MAX_SUGGESTIONS && input.contains(" "))
        {
            String token = extractCurrentToken(input, safeCursor);

            for (String actor : ChatMorphHelper.collectActorNames(film))
            {
                if (results.size() >= MAX_SUGGESTIONS)
                {
                    break;
                }

                if ((token.isEmpty() || actor.toLowerCase().startsWith(token.toLowerCase())) && !results.contains(actor))
                {
                    results.add(actor);
                }
            }
        }

        return results;
    }


    private static String extractCurrentToken(String input, int cursor)
    {
        int start = cursor;

        while (start > 0 && input.charAt(start - 1) != ' ')
        {
            start--;
        }

        return input.substring(start, cursor);
    }


    /**
     * Renders up to 10 Brigadier suggestions above the chat input bar.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Project film, String text, int cursorPos,
        int originX, int originY, int width, int height)
    {
        if (drawContext == null || mc == null || mc.textRenderer == null || text == null || !text.startsWith("/"))
        {
            return;
        }

        List<String> suggestions = collectSuggestions(mc, film, text, cursorPos);

        if (suggestions.isEmpty())
        {
            return;
        }

        TextRenderer font = mc.textRenderer;
        int maxW = 60;

        for (String s : suggestions)
        {
            maxW = Math.max(maxW, font.getWidth(s) + 8);
        }

        int tokenStart = cursorPos;

        while (tokenStart > 0 && text.charAt(tokenStart - 1) != ' ')
        {
            tokenStart--;
        }

        int x = originX + 4 + font.getWidth(text.substring(0, Math.min(tokenStart, text.length())));
        int rowHeight = 12;
        int boxH = suggestions.size() * rowHeight;
        int y = originY + height - ChatInputBarRenderer.BAR_HEIGHT - ChatInputBarRenderer.BAR_MARGIN - 2 - boxH;
        int clampedX = Math.min(x, Math.max(originX + 2, originX + width - maxW - 4));

        drawContext.fill(clampedX, y, clampedX + maxW, y + boxH, ChatInputBarRenderer.resolveBackgroundColor(mc));

        for (int i = 0; i < suggestions.size(); i++)
        {
            int color = i == 0 ? 0xFFFFFF55 : 0xFFAAAAAA;

            drawContext.drawTextWithShadow(font, suggestions.get(i), clampedX + 3, y + i * rowHeight + 2, color);
        }
    }
}
