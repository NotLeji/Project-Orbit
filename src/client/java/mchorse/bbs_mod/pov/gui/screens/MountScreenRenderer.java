package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.gui.GuiEntityPreviewRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * Renders {@code horse} and {@code donkey}/{@code mule} screen overlays: saddle slot,
 * armor slot (hidden on donkeys/mules), optional 5x3 chest grid, and 3D mount entity preview.
 */
public final class MountScreenRenderer
{
    private static final Identifier SADDLE_SLOT_TEX = Identifier.ofVanilla("container/horse/saddle_slot");
    private static final Identifier ARMOR_SLOT_TEX = Identifier.ofVanilla("container/horse/armor_slot");
    private static final Identifier CHEST_SLOTS_TEX = Identifier.ofVanilla("container/horse/chest_slots");


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, GuiSlotSchema schema, Map<Integer, ItemStack> slots,
        int guiX, int guiY, float cursorScreenX, float cursorScreenY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        boolean isDonkeySchema = GuiSlotSchema.GUI_DONKEY.equals(schema.guiId());
        String mountType = clip.resolveScreenString(GuiSlotChannels.MOUNT_TYPE, relTick, isDonkeySchema ? "donkey" : "horse");
        int variant = clip.resolveScreenInt(GuiSlotChannels.MOUNT_VARIANT, relTick, 0);
        boolean hasChest = isDonkeySchema && clip.resolveScreenBool(GuiSlotChannels.MOUNT_HAS_CHEST, relTick, true);

        drawContext.drawGuiTexture(SADDLE_SLOT_TEX, guiX + 7, guiY + 17, 18, 18);

        if (!isDonkeySchema && !"donkey".equals(mountType) && !"mule".equals(mountType))
        {
            drawContext.drawGuiTexture(ARMOR_SLOT_TEX, guiX + 7, guiY + 35, 18, 18);
        }

        if (hasChest)
        {
            drawContext.drawGuiTexture(CHEST_SLOTS_TEX, guiX + 79, guiY + 17, 90, 54);
        }

        GuiEntityPreviewRenderer.renderMountPreview(
            drawContext,
            mc,
            mountType,
            variant,
            hasChest,
            guiX + 26,
            guiY + 18,
            guiX + 78,
            guiY + 69,
            cursorScreenX,
            cursorScreenY
        );
    }


    private MountScreenRenderer()
    {}
}
