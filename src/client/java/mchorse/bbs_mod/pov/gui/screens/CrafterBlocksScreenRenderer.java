package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.gui.GuiEntityPreviewRenderer;
import mchorse.bbs_mod.pov.gui.GuiPlayerInventoryRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Renders the block-utility crafting/pattern screens: {@code cartography_table},
 * {@code stonecutter}, {@code loom} (including 3D banner preview), and {@code crafter}
 * disabled-slot toggles + redstone indicator.
 */
public final class CrafterBlocksScreenRenderer
{
    private static final Identifier CARTO_MAP = Identifier.ofVanilla("container/cartography_table/map");
    private static final Identifier CARTO_DUPLICATED = Identifier.ofVanilla("container/cartography_table/duplicated_map");
    private static final Identifier CARTO_SCALED = Identifier.ofVanilla("container/cartography_table/scaled_map");
    private static final Identifier CARTO_LOCKED = Identifier.ofVanilla("container/cartography_table/locked");
    private static final Identifier CARTO_ERROR = Identifier.ofVanilla("container/cartography_table/error");

    private static final Identifier STONECUT_RECIPE = Identifier.ofVanilla("container/stonecutter/recipe");
    private static final Identifier STONECUT_SELECTED = Identifier.ofVanilla("container/stonecutter/recipe_selected");
    private static final Identifier STONECUT_SCROLLER = Identifier.ofVanilla("container/stonecutter/scroller");
    private static final Identifier STONECUT_SCROLLER_DIS = Identifier.ofVanilla("container/stonecutter/scroller_disabled");

    private static final Identifier LOOM_BANNER_SLOT = Identifier.ofVanilla("container/loom/banner_slot");
    private static final Identifier LOOM_DYE_SLOT = Identifier.ofVanilla("container/loom/dye_slot");
    private static final Identifier LOOM_PATTERN_SLOT = Identifier.ofVanilla("container/loom/pattern_slot");
    private static final Identifier LOOM_PATTERN = Identifier.ofVanilla("container/loom/pattern");
    private static final Identifier LOOM_PATTERN_SELECTED = Identifier.ofVanilla("container/loom/pattern_selected");
    private static final Identifier LOOM_SCROLLER = Identifier.ofVanilla("container/loom/scroller");
    private static final Identifier LOOM_SCROLLER_DIS = Identifier.ofVanilla("container/loom/scroller_disabled");
    private static final Identifier LOOM_ERROR = Identifier.ofVanilla("container/loom/error");

    private static final Identifier CRAFTER_DISABLED_SLOT = Identifier.ofVanilla("container/crafter/disabled_slot");
    private static final Identifier CRAFTER_POWERED = Identifier.ofVanilla("container/crafter/powered_redstone");
    private static final Identifier CRAFTER_UNPOWERED = Identifier.ofVanilla("container/crafter/unpowered_redstone");


    public static void renderCartography(DrawContext drawContext, GuiPovActionClip clip, float relTick, int guiX, int guiY)
    {
        int mode = clip.resolveScreenInt(GuiSlotChannels.CARTOGRAPHY_MODE, relTick, 0);

        if (mode == 1)
        {
            drawContext.drawGuiTexture(CARTO_MAP, guiX + 67, guiY + 13, 66, 66);
        }
        else if (mode == 2)
        {
            drawContext.drawGuiTexture(CARTO_DUPLICATED, guiX + 67, guiY + 13, 66, 66);
        }
        else if (mode == 3)
        {
            drawContext.drawGuiTexture(CARTO_SCALED, guiX + 67, guiY + 13, 66, 66);
        }
        else if (mode == 4)
        {
            drawContext.drawGuiTexture(CARTO_MAP, guiX + 67, guiY + 13, 66, 66);
            drawContext.drawGuiTexture(CARTO_LOCKED, guiX + 118, guiY + 60, 10, 14);
        }
        else if (mode == 5)
        {
            drawContext.drawGuiTexture(CARTO_ERROR, guiX + 94, guiY + 38, 28, 21);
        }
    }


    public static void renderStonecutter(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, int guiX, int guiY)
    {
        List<ItemStack> recipes = parseRecipes(clip.resolveScreenString(GuiSlotChannels.STONECUTTER_RECIPES, relTick, ""));
        int selected = clip.resolveScreenInt(GuiSlotChannels.STONECUTTER_SELECTED, relTick, -1);
        float scroll = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.STONECUTTER_SCROLL, relTick, 0F), 0F, 1F);
        int totalRows = Math.max(0, (recipes.size() + 3) / 4 - 3);
        int scrollRow = Math.round(scroll * totalRows);
        int startIndex = scrollRow * 4;

        for (int i = 0; i < 12; i++)
        {
            int idx = startIndex + i;

            if (idx >= recipes.size())
            {
                break;
            }

            int col = i % 4;
            int row = i / 4;
            int rx = guiX + 52 + col * 16;
            int ry = guiY + 14 + row * 18;
            Identifier tex = idx == selected ? STONECUT_SELECTED : STONECUT_RECIPE;

            drawContext.drawGuiTexture(tex, rx, ry, 16, 18);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, recipes.get(idx), rx, ry + 1);
        }

        boolean canScroll = totalRows > 0;
        int thumbY = guiY + 15 + Math.round(scroll * 41F);

        drawContext.drawGuiTexture(canScroll ? STONECUT_SCROLLER : STONECUT_SCROLLER_DIS, guiX + 119, thumbY, 12, 15);
    }


    public static void renderLoom(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, Map<Integer, ItemStack> slots, int guiX, int guiY)
    {
        if (isEmpty(slots.get(0)))
        {
            drawContext.drawGuiTexture(LOOM_BANNER_SLOT, guiX + 13, guiY + 26, 16, 16);
        }

        if (isEmpty(slots.get(1)))
        {
            drawContext.drawGuiTexture(LOOM_DYE_SLOT, guiX + 33, guiY + 26, 16, 16);
        }

        if (isEmpty(slots.get(2)))
        {
            drawContext.drawGuiTexture(LOOM_PATTERN_SLOT, guiX + 23, guiY + 45, 16, 16);
        }

        int selected = clip.resolveScreenInt(GuiSlotChannels.LOOM_PATTERN_INDEX, relTick, -1);
        float scroll = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.LOOM_SCROLL, relTick, 0F), 0F, 1F);
        boolean error = clip.resolveScreenBool(GuiSlotChannels.LOOM_ERROR, relTick, false);
        boolean hasBannerAndDye = !isEmpty(slots.get(0)) && !isEmpty(slots.get(1));

        if (hasBannerAndDye)
        {
            for (int r = 0; r < 4; r++)
            {
                for (int c = 0; c < 4; c++)
                {
                    int idx = r * 4 + c;
                    int px = guiX + 60 + c * 14;
                    int py = guiY + 13 + r * 14;

                    drawContext.drawGuiTexture(idx == selected ? LOOM_PATTERN_SELECTED : LOOM_PATTERN, px, py, 14, 14);
                }
            }
        }

        int thumbY = guiY + 13 + Math.round(scroll * 41F);

        drawContext.drawGuiTexture(hasBannerAndDye ? LOOM_SCROLLER : LOOM_SCROLLER_DIS, guiX + 119, thumbY, 12, 15);

        if (error)
        {
            drawContext.drawGuiTexture(LOOM_ERROR, guiX + 86, guiY + 43, 16, 16);
        }

        ItemStack result = slots.get(3);

        if (!isEmpty(result))
        {
            GuiEntityPreviewRenderer.renderLoomBanner(drawContext, mc, result, guiX, guiY);
        }
    }


    public static void renderCrafterExtras(DrawContext drawContext, GuiPovActionClip clip,
        float relTick, GuiSlotSchema schema, int guiX, int guiY)
    {
        String rawDisabled = clip.resolveScreenString(GuiSlotChannels.CRAFTER_DISABLED_SLOTS, relTick, "");
        Set<Integer> disabled = parseDisabledSlots(rawDisabled);
        List<GuiSlotSchema.SlotDef> crafting = schema.craftingSlots();

        for (GuiSlotSchema.SlotDef def : crafting)
        {
            if (!def.result() && disabled.contains(def.index()))
            {
                drawContext.drawGuiTexture(CRAFTER_DISABLED_SLOT, guiX + def.x() - 1, guiY + def.y() - 1, 18, 18);
            }
        }

        boolean powered = clip.resolveScreenBool(GuiSlotChannels.CRAFTER_POWERED, relTick, false);

        drawContext.drawGuiTexture(powered ? CRAFTER_POWERED : CRAFTER_UNPOWERED, guiX + 105, guiY + 35, 16, 16);
    }


    private static Set<Integer> parseDisabledSlots(String raw)
    {
        Set<Integer> set = new HashSet<>();

        if (raw == null || raw.isEmpty())
        {
            return set;
        }

        for (String token : raw.split(","))
        {
            try
            {
                set.add(Integer.parseInt(token.trim()));
            }
            catch (NumberFormatException ignored)
            {
                /* Ignore invalid index */
            }
        }

        return set;
    }


    private static List<ItemStack> parseRecipes(String raw)
    {
        List<ItemStack> list = new ArrayList<>();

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
                    ItemStack stack = KeyframeFactories.ITEM_STACK.fromData(entry);

                    if (stack != null && !stack.isEmpty())
                    {
                        list.add(stack);
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
            /* Keep empty list on malformed snapshot */
        }

        return list;
    }


    private static boolean isEmpty(ItemStack stack)
    {
        return stack == null || stack.isEmpty();
    }


    private CrafterBlocksScreenRenderer()
    {}
}
