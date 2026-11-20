package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.gui.GuiPlayerInventoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Optional;

/**
 * Renders the {@code beacon} primary/secondary power buttons, pyramid item icons,
 * and confirm/cancel controls.
 */
public final class BeaconScreenRenderer
{
    private static final Identifier BUTTON_TEX = Identifier.ofVanilla("container/beacon/button");
    private static final Identifier BUTTON_DISABLED_TEX = Identifier.ofVanilla("container/beacon/button_disabled");
    private static final Identifier BUTTON_SELECTED_TEX = Identifier.ofVanilla("container/beacon/button_selected");
    private static final Identifier CONFIRM_TEX = Identifier.ofVanilla("container/beacon/confirm");
    private static final Identifier CANCEL_TEX = Identifier.ofVanilla("container/beacon/cancel");

    private static final List<String[]> TIER_EFFECTS = List.of(
        new String[] {"minecraft:speed", "minecraft:haste"},
        new String[] {"minecraft:resistance", "minecraft:jump_boost"},
        new String[] {"minecraft:strength"}
    );


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        int levels = Math.max(0, Math.min(4, clip.resolveScreenInt(GuiSlotChannels.BEACON_LEVELS, relTick, 4)));
        String primary = clip.resolveScreenString(GuiSlotChannels.BEACON_PRIMARY, relTick, "");
        String secondary = clip.resolveScreenString(GuiSlotChannels.BEACON_SECONDARY, relTick, "");
        boolean confirmActive = clip.resolveScreenBool(GuiSlotChannels.BEACON_CONFIRM_ACTIVE, relTick, true);

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font != null)
        {
            drawContext.drawCenteredTextWithShadow(font, "Primary Power", guiX + 62, guiY + 10, 0xFFE0E0E0);
            drawContext.drawCenteredTextWithShadow(font, "Secondary Power", guiX + 169, guiY + 10, 0xFFE0E0E0);
        }

        for (int tier = 0; tier < TIER_EFFECTS.size(); tier++)
        {
            String[] row = TIER_EFFECTS.get(tier);
            int y = guiY + 22 + tier * 25;
            int totalW = row.length * 22 + (row.length - 1) * 2;
            int startX = guiX + 76 - totalW / 2;
            boolean enabled = levels >= tier + 1;

            for (int i = 0; i < row.length; i++)
            {
                String effectId = row[i];
                int bx = startX + i * 24;
                boolean selected = effectId.equals(primary);

                drawPowerButton(drawContext, mc, effectId, bx, y, enabled, selected);
            }
        }

        /* Secondary tier-4 buttons: Regeneration + Tier II of primary */
        boolean secEnabled = levels >= 4;

        drawPowerButton(drawContext, mc, "minecraft:regeneration", guiX + 167 - 24, guiY + 47, secEnabled, "minecraft:regeneration".equals(secondary));

        if (!primary.isEmpty())
        {
            drawPowerButton(drawContext, mc, primary, guiX + 167, guiY + 47, secEnabled, primary.equals(secondary));
        }
        else
        {
            drawContext.drawGuiTexture(BUTTON_DISABLED_TEX, guiX + 167, guiY + 47, 22, 22);
        }

        /* Confirm & Cancel buttons */
        drawContext.drawGuiTexture(confirmActive ? BUTTON_TEX : BUTTON_DISABLED_TEX, guiX + 164, guiY + 107, 22, 22);
        drawContext.drawGuiTexture(CONFIRM_TEX, guiX + 166, guiY + 109, 18, 18);

        drawContext.drawGuiTexture(BUTTON_TEX, guiX + 190, guiY + 107, 22, 22);
        drawContext.drawGuiTexture(CANCEL_TEX, guiX + 192, guiY + 109, 18, 18);

        /* Payment item icons (Netherite, Emerald, Diamond, Gold, Iron) */
        GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, new ItemStack(Items.NETHERITE_INGOT), guiX + 20, guiY + 109);
        GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, new ItemStack(Items.EMERALD), guiX + 42, guiY + 109);
        GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, new ItemStack(Items.DIAMOND), guiX + 64, guiY + 109);
        GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, new ItemStack(Items.GOLD_INGOT), guiX + 86, guiY + 109);
        GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, new ItemStack(Items.IRON_INGOT), guiX + 108, guiY + 109);
    }


    private static void drawPowerButton(DrawContext drawContext, MinecraftClient mc, String effectId,
        int x, int y, boolean enabled, boolean selected)
    {
        Identifier bg = !enabled ? BUTTON_DISABLED_TEX : (selected ? BUTTON_SELECTED_TEX : BUTTON_TEX);

        drawContext.drawGuiTexture(bg, x, y, 22, 22);

        if (mc == null || effectId == null || effectId.isEmpty())
        {
            return;
        }

        Identifier id = Identifier.tryParse(effectId);

        if (id == null)
        {
            return;
        }

        Optional<RegistryEntry.Reference<StatusEffect>> ref = Registries.STATUS_EFFECT.getEntry(id);

        if (ref.isPresent())
        {
            Sprite sprite = mc.getStatusEffectSpriteManager().getSprite(ref.get());

            drawContext.drawSprite(x + 2, y + 2, 0, 18, 18, sprite);
        }
    }


    private BeaconScreenRenderer()
    {}
}
