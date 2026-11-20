package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.gui.GuiPlayerInventoryRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders the {@code villager} merchant screen: XP progress bar, level title,
 * 7-row scrollable trade offers list, discount strikethroughs, and out-of-stock red X.
 */
public final class MerchantScreenRenderer
{
    private static final Identifier XP_BG = Identifier.ofVanilla("container/villager/experience_bar_background");
    private static final Identifier XP_CURRENT = Identifier.ofVanilla("container/villager/experience_bar_current");
    private static final Identifier SCROLLER = Identifier.ofVanilla("container/villager/scroller");
    private static final Identifier SCROLLER_DIS = Identifier.ofVanilla("container/villager/scroller_disabled");
    private static final Identifier TRADE_ARROW = Identifier.ofVanilla("container/villager/trade_arrow");
    private static final Identifier TRADE_ARROW_OUT = Identifier.ofVanilla("container/villager/trade_arrow_out_of_stock");
    private static final Identifier STRIKETHROUGH = Identifier.ofVanilla("container/villager/discount_strikethrough");
    private static final Identifier OUT_OF_STOCK = Identifier.ofVanilla("container/villager/out_of_stock");
    private static final Identifier WIDGET_BUTTON = Identifier.ofVanilla("widget/button");
    private static final Identifier WIDGET_BUTTON_HI = Identifier.ofVanilla("widget/button_highlighted");
    private static final String[] LEVEL_TITLES = {"Novice", "Apprentice", "Journeyman", "Expert", "Master"};


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        int level = MathUtils.clamp(clip.resolveScreenInt(GuiSlotChannels.VILLAGER_LEVEL, relTick, 1), 1, 5);
        int xp = Math.max(0, clip.resolveScreenInt(GuiSlotChannels.VILLAGER_XP, relTick, 0));
        int maxXp = Math.max(1, clip.resolveScreenInt(GuiSlotChannels.VILLAGER_MAX_XP, relTick, 10));
        int selected = clip.resolveScreenInt(GuiSlotChannels.VILLAGER_SELECTED, relTick, 0);
        float scroll = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.VILLAGER_SCROLL, relTick, 0F), 0F, 1F);
        List<TradeRow> trades = parseTrades(clip.resolveScreenString(GuiSlotChannels.VILLAGER_TRADES, relTick, ""));

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font != null)
        {
            String header = clip.resolveTitle() + " - " + LEVEL_TITLES[level - 1];

            drawContext.drawText(font, header, guiX + 108 + (168 - font.getWidth(header)) / 2, guiY + 6, 0x404040, false);
            drawContext.drawText(font, "Trades", guiX + 5 + (96 - font.getWidth("Trades")) / 2, guiY + 6, 0x404040, false);
        }

        drawContext.drawGuiTexture(XP_BG, guiX + 136, guiY + 16, 102, 5);

        int xpFill = MathUtils.clamp(Math.round((xp / (float) maxXp) * 102F), 0, 102);

        if (xpFill > 0)
        {
            drawContext.drawGuiTexture(XP_CURRENT, 102, 5, 0, 0, guiX + 136, guiY + 16, xpFill, 5);
        }

        int overflow = Math.max(0, trades.size() - 7);
        int startIndex = Math.round(scroll * overflow);
        int thumbY = guiY + 18 + Math.round(scroll * 113F);

        drawContext.drawGuiTexture(overflow > 0 ? SCROLLER : SCROLLER_DIS, guiX + 94, thumbY, 6, 27);

        for (int row = 0; row < 7; row++)
        {
            int idx = startIndex + row;

            if (idx >= trades.size())
            {
                break;
            }

            TradeRow trade = trades.get(idx);
            int rx = guiX + 5;
            int ry = guiY + 16 + row * 20;

            drawContext.drawGuiTexture(idx == selected ? WIDGET_BUTTON_HI : WIDGET_BUTTON, rx, ry, 89, 20);

            if (!trade.buyA.isEmpty())
            {
                GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, trade.buyA, rx + 5, ry + 2);

                if (trade.originalCountA > trade.buyA.getCount() && font != null)
                {
                    String origStr = String.valueOf(trade.originalCountA);

                    drawContext.drawTextWithShadow(font, origStr, rx + 1, ry + 10, 0xFFFFFFFF);
                    drawContext.drawGuiTexture(STRIKETHROUGH, rx, ry + 12, 9, 2);
                }
            }

            if (!trade.buyB.isEmpty())
            {
                GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, trade.buyB, rx + 35, ry + 2);
            }

            boolean outOfStock = trade.maxUses > 0 && trade.uses >= trade.maxUses;

            drawContext.drawGuiTexture(outOfStock ? TRADE_ARROW_OUT : TRADE_ARROW, rx + 54, ry + 6, 10, 9);

            if (outOfStock)
            {
                drawContext.drawGuiTexture(OUT_OF_STOCK, guiX + 186, guiY + 35, 28, 21);
            }

            if (!trade.sell.isEmpty())
            {
                GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, trade.sell, rx + 68, ry + 2);
            }
        }
    }


    private static List<TradeRow> parseTrades(String raw)
    {
        List<TradeRow> list = new ArrayList<>();

        if (raw == null || raw.isEmpty())
        {
            return list;
        }

        try
        {
            BaseType parsed = DataToString.fromString(raw);

            if (parsed != null && parsed.isList())
            {
                for (BaseType entry : parsed.asList())
                {
                    if (entry.isMap())
                    {
                        MapType map = entry.asMap();
                        ItemStack buyA = map.has("buyA") ? KeyframeFactories.ITEM_STACK.fromData(map.get("buyA")) : ItemStack.EMPTY;
                        ItemStack buyB = map.has("buyB") ? KeyframeFactories.ITEM_STACK.fromData(map.get("buyB")) : ItemStack.EMPTY;
                        ItemStack sell = map.has("sell") ? KeyframeFactories.ITEM_STACK.fromData(map.get("sell")) : ItemStack.EMPTY;

                        list.add(new TradeRow(buyA, buyB, sell, map.getInt("origA"), map.getInt("uses"), map.getInt("maxUses")));
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
            /* Keep empty trade list on malformed data */
        }

        return list;
    }


    private record TradeRow(ItemStack buyA, ItemStack buyB, ItemStack sell, int originalCountA, int uses, int maxUses)
    {}


    private MerchantScreenRenderer()
    {}
}
