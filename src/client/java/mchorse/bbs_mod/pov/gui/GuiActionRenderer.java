package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.gui.screens.AnvilScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.BeaconScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.BookScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.SignScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.BrewingScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.ContainerScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.CrafterBlocksScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.CreativeScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.EnchantingScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.FurnaceScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.GamemodeSwitcherRenderer;
import mchorse.bbs_mod.pov.gui.screens.MerchantScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.MountScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.SmithingScreenRenderer;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dispatches active {@link GuiPovActionClip} rendering across all 29 GUI schemas,
 * recipe book, drag-split previews, 3D entity previews, and specialized screen overlays.
 */
public final class GuiActionRenderer
{
    /**
     * Resolves the highest-layer enabled {@link GuiPovActionClip} at {@code exactTick}.
     */
    public static GuiPovActionClip findActiveGui(Character replay, float exactTick)
    {
        return replay == null ? null : findActiveGui(replay.povActions, exactTick);
    }


    /**
     * Resolves the highest-layer enabled {@link GuiPovActionClip} inside {@code actions} at {@code exactTick}.
     */
    public static GuiPovActionClip findActiveGui(RecordedPovActions actions, float exactTick)
    {
        if (actions == null)
        {
            return null;
        }

        List<Clip> clips = actions.getClips((int) Math.floor(exactTick));
        GuiPovActionClip top = null;

        for (Clip clip : clips)
        {
            if (clip.enabled.get() && clip instanceof GuiPovActionClip gui)
            {
                if (top == null || gui.layer.get() >= top.layer.get())
                {
                    top = gui;
                }
            }
        }

        return top;
    }


    /**
     * Returns whether {@code clip} is an inventory or creative-inventory GUI that switches status effects to the sidebar.
     */
    public static boolean isInventoryGui(GuiPovActionClip clip)
    {
        if (clip == null)
        {
            return false;
        }

        String id = clip.guiId.get();

        return GuiSlotSchema.GUI_INVENTORY.equals(id) || GuiSlotSchema.GUI_CREATIVE_INVENTORY.equals(id);
    }


    /**
     * Renders {@code clip} into {@code (originX, originY, width, height)} and returns its screen bounds.
     */
    public static GuiRenderBounds render(DrawContext drawContext, MinecraftClient mc, Character replay,
        GuiPovActionClip clip, float exactTick, int originX, int originY, int width, int height)
    {
        return render(drawContext, mc, replay, clip, exactTick, originX, originY, width, height, null, 0F);
    }


    /**
     * Renders {@code clip} into {@code (originX, originY, width, height)} with optional {@link PovClip}
     * GUI scale/offset overrides and returns its transformed screen bounds.
     */
    public static GuiRenderBounds render(DrawContext drawContext, MinecraftClient mc, Character replay,
        GuiPovActionClip clip, float exactTick, int originX, int originY, int width, int height,
        PovClip povClip, float clipRelTick)
    {
        if (drawContext == null || replay == null || clip == null)
        {
            return null;
        }

        float relTick = exactTick - clip.tick.get();
        String guiId = clip.guiId.get();
        GuiTypeEntry entry = GuiTypeEntry.get(guiId);
        GuiSlotSchema schema = entry.schema();
        float bgOpacity = clip.resolveBgOpacity(relTick);
        float guiOpacity = clip.resolveGuiOpacity(relTick);
        Transform guiLayout = clip.resolveGuiLayout(relTick);

        if (povClip != null)
        {
            guiLayout = povClip.applyGuiTransform(guiLayout, clipRelTick);
        }

        GuiRecipeBook recipeBook = GuiRecipeBook.fromClip(clip, relTick);

        GuiStandardLayoutRenderer.renderBackgroundDim(drawContext, originX, originY, width, height, bgOpacity);

        int[] origin = GuiStandardLayoutRenderer.computeGuiOrigin(schema, originX, originY, width, height, recipeBook.open);
        int guiX = origin[0];
        int guiY = origin[1];
        int bgW = origin[2];
        int bgH = origin[3];

        Transform cursorLayout = resolveCursorTransform(replay, clip, exactTick, relTick);
        float cursorScreenX = originX + width * 0.5F + cursorLayout.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float cursorScreenY = originY + height * 0.5F - cursorLayout.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT;

        if (povClip != null)
        {
            cursorScreenX += povClip.getEffectiveCursorX(clipRelTick);
            cursorScreenY += povClip.getEffectiveCursorY(clipRelTick);
        }

        GuiSlotDragPreview.DragState dragState = GuiSlotDragPreview.parse(clip.resolveDragSlots(relTick));
        ItemStack dragPreviewStack = GuiSlotDragPreview.createPreviewStack(dragState);
        Map<Integer, ItemStack> containerSlots = clip.getContainerSlots(relTick);
        Map<Integer, ItemStack> craftingSlots = clip.getCraftingSlots(relTick);

        GuiStandardLayoutRenderer.pushGuiTransform(drawContext, guiX, guiY, bgW, bgH, guiLayout, guiOpacity);

        try
        {
            renderScreenBody(
                drawContext, mc, replay, replay.keyframes, clip, relTick, exactTick, entry, schema,
                recipeBook, containerSlots, craftingSlots, guiX, guiY,
                cursorScreenX, cursorScreenY, dragState, dragPreviewStack
            );
            renderHoverAndTooltip(
                drawContext, mc, replay, replay.keyframes, clip, relTick, exactTick, schema,
                containerSlots, craftingSlots, guiX, guiY, cursorScreenX, cursorScreenY
            );
        }
        finally
        {
            GuiStandardLayoutRenderer.popGuiTransform(drawContext);
        }

        float cx = guiX + bgW * 0.5F + guiLayout.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float cy = guiY + bgH * 0.5F - guiLayout.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float halfW = bgW * 0.5F * Math.abs(HotbarLayoutTransform.safeScale(guiLayout.scale.x));
        float halfH = bgH * 0.5F * Math.abs(HotbarLayoutTransform.safeScale(guiLayout.scale.y));

        return new GuiRenderBounds(Math.round(cx - halfW), Math.round(cy - halfH), Math.round(cx + halfW), Math.round(cy + halfH));
    }


    private static void renderScreenBody(DrawContext drawContext, MinecraftClient mc, Character replay, CharacterKeyframes keyframes,
        GuiPovActionClip clip, float relTick, float exactTick, GuiTypeEntry entry, GuiSlotSchema schema,
        GuiRecipeBook recipeBook, Map<Integer, ItemStack> containerSlots, Map<Integer, ItemStack> craftingSlots,
        int guiX, int guiY, float cursorScreenX, float cursorScreenY,
        GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        String guiId = schema.guiId();

        if (GuiSlotSchema.GUI_BOOK.equals(guiId))
        {
            BookScreenRenderer.render(drawContext, mc, clip, relTick, entry, guiX, guiY);

            return;
        }

        if (GuiSlotSchema.GUI_SIGN.equals(guiId))
        {
            SignScreenRenderer.render(drawContext, mc, clip, relTick, entry, guiX, guiY);

            return;
        }

        if (GuiSlotSchema.GUI_GAMEMODE_SWITCHER.equals(guiId))
        {
            GamemodeSwitcherRenderer.render(drawContext, mc, clip, relTick, entry, guiX, guiY);

            return;
        }

        if (GuiSlotSchema.GUI_CREATIVE_INVENTORY.equals(guiId))
        {
            CreativeScreenRenderer.render(
                drawContext, mc, replay, keyframes, clip, relTick, exactTick, schema,
                containerSlots, guiX, guiY, cursorScreenX, cursorScreenY, dragState, dragPreviewStack
            );

            return;
        }

        GuiStandardLayoutRenderer.renderStandardBackground(drawContext, mc, clip, entry, guiX, guiY);

        if (recipeBook.supported)
        {
            GuiRecipeBookRenderer.render(drawContext, mc, schema, recipeBook, guiX, guiY);
        }

        renderSpecializedOverlay(drawContext, mc, clip, relTick, exactTick, schema, containerSlots, guiX, guiY, cursorScreenX, cursorScreenY);

        ContainerScreenRenderer.render(
            drawContext, mc, replay, keyframes, clip, relTick, exactTick, schema,
            containerSlots, craftingSlots, guiX, guiY, cursorScreenX, cursorScreenY, dragState, dragPreviewStack
        );

        if (recipeBook.open)
        {
            Map<Integer, ItemStack> merged = new LinkedHashMap<>(containerSlots);

            merged.putAll(craftingSlots);
            GuiRecipeBookRenderer.renderGhostSlots(drawContext, mc, schema, recipeBook, merged, guiX, guiY);
        }

        GuiPlayerInventoryRenderer.render(drawContext, mc, keyframes, exactTick, schema, guiX, guiY, dragState, dragPreviewStack);
    }


    private static void renderSpecializedOverlay(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, float exactTick, GuiSlotSchema schema, Map<Integer, ItemStack> containerSlots,
        int guiX, int guiY, float cursorScreenX, float cursorScreenY)
    {
        String guiId = schema.guiId();

        if (GuiSlotSchema.GUI_ANVIL.equals(guiId))
        {
            AnvilScreenRenderer.render(drawContext, mc, clip, relTick, containerSlots, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_BEACON.equals(guiId))
        {
            BeaconScreenRenderer.render(drawContext, mc, clip, relTick, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_BREWING_STAND.equals(guiId))
        {
            BrewingScreenRenderer.render(drawContext, clip, relTick, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_CARTOGRAPHY_TABLE.equals(guiId))
        {
            CrafterBlocksScreenRenderer.renderCartography(drawContext, clip, relTick, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_STONECUTTER.equals(guiId))
        {
            CrafterBlocksScreenRenderer.renderStonecutter(drawContext, mc, clip, relTick, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_LOOM.equals(guiId))
        {
            CrafterBlocksScreenRenderer.renderLoom(drawContext, mc, clip, relTick, containerSlots, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_FURNACE.equals(guiId) || GuiSlotSchema.GUI_BLAST_FURNACE.equals(guiId) || GuiSlotSchema.GUI_SMOKER.equals(guiId))
        {
            FurnaceScreenRenderer.render(drawContext, clip, relTick, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_ENCHANTING_TABLE.equals(guiId))
        {
            EnchantingScreenRenderer.render(drawContext, mc, clip, relTick, exactTick, containerSlots, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_VILLAGER.equals(guiId))
        {
            MerchantScreenRenderer.render(drawContext, mc, clip, relTick, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_HORSE.equals(guiId) || GuiSlotSchema.GUI_DONKEY.equals(guiId))
        {
            MountScreenRenderer.render(drawContext, mc, clip, relTick, schema, containerSlots, guiX, guiY, cursorScreenX, cursorScreenY);
        }
        else if (GuiSlotSchema.GUI_SMITHING_TABLE.equals(guiId))
        {
            SmithingScreenRenderer.render(drawContext, mc, clip, relTick, exactTick, containerSlots, guiX, guiY);
        }
    }


    private static void renderHoverAndTooltip(DrawContext drawContext, MinecraftClient mc, Character replay,
        CharacterKeyframes keyframes, GuiPovActionClip clip, float relTick, float exactTick, GuiSlotSchema schema,
        Map<Integer, ItemStack> containerSlots, Map<Integer, ItemStack> craftingSlots,
        int guiX, int guiY, float cursorScreenX, float cursorScreenY)
    {
        PovItemTooltipTracker tracker = PovItemTooltipTracker.getInstance();
        boolean cursorVisible = !keyframes.hud.cursorVisible.isEmpty()
            ? Boolean.TRUE.equals(keyframes.hud.cursorVisible.interpolate(exactTick))
            : clip.isCursorVisible(relTick);

        if (!cursorVisible)
        {
            tracker.reset();

            return;
        }

        PovItemTooltipTracker.HoveredSlot hovered = PovItemTooltipTracker.hitTest(
            schema, containerSlots, craftingSlots, keyframes, clip, relTick, exactTick,
            guiX, guiY, cursorScreenX, cursorScreenY
        );

        if (hovered == null)
        {
            tracker.reset();

            return;
        }

        drawContext.getMatrices().push();
        drawContext.getMatrices().translate(0F, 0F, 200F);
        drawContext.fillGradient(hovered.x(), hovered.y(), hovered.x() + PovItemTooltipTracker.SLOT_SIZE,
            hovered.y() + PovItemTooltipTracker.SLOT_SIZE, 0x80FFFFFF, 0x80FFFFFF);
        drawContext.getMatrices().pop();

        ItemStack cursorItem = !keyframes.hud.cursorItem.isEmpty()
            ? keyframes.hud.cursorItem.interpolate(exactTick, ItemStack.EMPTY)
            : clip.resolveCursorItem(relTick);
        boolean hasHeldItem = cursorItem != null && !cursorItem.isEmpty();
        boolean showTooltip = tracker.update(
            schema.guiId(), hovered.slotIndex(), PovItemTooltipTracker.itemKey(hovered.stack()),
            hasHeldItem, exactTick
        );

        if (showTooltip && !hovered.stack().isEmpty() && mc != null && mc.textRenderer != null)
        {
            drawContext.draw();
            drawContext.drawItemTooltip(mc.textRenderer, hovered.stack(), Math.round(cursorScreenX), Math.round(cursorScreenY));
            drawContext.draw();
        }
    }


    private static Transform resolveCursorTransform(Character replay, GuiPovActionClip clip, float exactTick, float relTick)
    {
        if (replay != null && !replay.keyframes.hud.cursorLayout.isEmpty())
        {
            return replay.keyframes.hud.cursorLayout.interpolate(exactTick);
        }

        return clip.resolveCursorLayout(relTick);
    }


    private GuiActionRenderer()
    {}


    /**
     * Screen-space bounding rectangle of the rendered GUI panel.
     */
    public record GuiRenderBounds(int left, int top, int right, int bottom)
    {}
}
