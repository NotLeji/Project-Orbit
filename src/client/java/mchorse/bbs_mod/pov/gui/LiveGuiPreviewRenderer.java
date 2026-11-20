package mchorse.bbs_mod.pov.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.ui.framework.UIScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SleepingChatScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Captures and renders open Minecraft screens (mapped POV GUIs, death, sleep, and game menu)
 * into the pre-blit F4 export frame while {@link mchorse.bbs_mod.film.Recorder} is recording.
 */
public final class LiveGuiPreviewRenderer
{
    private static boolean bypassSuppression;


    /**
     * Returns whether {@link ScreenPovSuppressMixin} should let {@code Screen.render} execute normally.
     */
    public static boolean isBypassSuppression()
    {
        return bypassSuppression;
    }


    /**
     * Returns whether vanilla {@code screen} drawing should be suppressed during F4 export
     * (because {@link #renderIfActive(MinecraftClient)} already rendered it into the pre-blit frame).
     */
    public static boolean shouldSuppressDuringF4(Screen screen)
    {
        if (screen == null || screen instanceof UIScreen)
        {
            return false;
        }

        if (BBSModClient.getFilms().getRecorder() == null || !BBSModClient.getVideoRecorder().isRecording())
        {
            return false;
        }

        return isSupportedLiveScreen(screen);
    }


    /**
     * Returns whether {@code screen} is a live GUI/menu/sleep screen handled by {@link LiveGuiPreviewRenderer}.
     */
    public static boolean isSupportedLiveScreen(Screen screen)
    {
        if (screen == null || screen instanceof UIScreen)
        {
            return false;
        }

        if (GuiTypeResolver.resolve(screen) != null)
        {
            return true;
        }

        return screen instanceof SleepingChatScreen || screen instanceof DeathScreen || screen instanceof GameMenuScreen;
    }


    /**
     * Renders the active live Minecraft screen into the pre-blit export buffer when F4 recording is active
     * alongside {@link mchorse.bbs_mod.film.Recorder}.
     */
    public static void renderIfActive(MinecraftClient mc)
    {
        if (mc == null || mc.getWindow() == null)
        {
            return;
        }

        if (BBSModClient.getFilms().getRecorder() == null || !BBSModClient.getVideoRecorder().isRecording())
        {
            return;
        }

        Screen screen = mc.currentScreen;

        if (!isSupportedLiveScreen(screen))
        {
            return;
        }

        float scaledWidth = (float) (mc.getWindow().getFramebufferWidth() / mc.getWindow().getScaleFactor());
        float scaledHeight = (float) (mc.getWindow().getFramebufferHeight() / mc.getWindow().getScaleFactor());
        int intWidth = Math.max(1, mc.getWindow().getScaledWidth());
        int intHeight = Math.max(1, mc.getWindow().getScaledHeight());
        int mouseX = (int) (mc.mouse.getX() * intWidth / Math.max(1, mc.getWindow().getWidth()));
        int mouseY = (int) (mc.mouse.getY() * intHeight / Math.max(1, mc.getWindow().getHeight()));
        float tickDelta = mc.getRenderTickCounter().getTickDelta(false);

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4f ortho = new Matrix4f().setOrtho(0F, scaledWidth, scaledHeight, 0F, 1000F, 21000F);
        Matrix4fStack mvStack = RenderSystem.getModelViewStack();

        RenderSystem.setProjectionMatrix(ortho, VertexSorter.BY_Z);
        mvStack.pushMatrix();
        mvStack.translation(0F, 0F, -11000F);
        RenderSystem.applyModelViewMatrix();
        DiffuseLighting.enableGuiDepthLighting();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);

        DrawContext drawContext = new DrawContext(mc, mc.getBufferBuilders().getEntityVertexConsumers());

        bypassSuppression = true;

        try
        {
            screen.renderWithTooltip(drawContext, mouseX, mouseY, tickDelta);
            drawContext.draw();
        }
        finally
        {
            bypassSuppression = false;
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        }
    }


    /**
     * Snapshots a live Minecraft {@link Screen} into a transient {@link GuiPovActionClip} at tick {@code 0F}.
     */
    public static GuiPovActionClip captureLiveClip(Screen screen)
    {
        String guiId = GuiTypeResolver.resolve(screen);

        if (guiId == null)
        {
            return null;
        }

        GuiPovActionClip clip = new GuiPovActionClip();

        clip.guiId.set(guiId);

        if (screen.getTitle() != null)
        {
            clip.guiTitle.set(screen.getTitle().getString());
        }

        if (screen instanceof HandledScreen<?> handled)
        {
            ScreenHandler handler = handled.getScreenHandler();

            if (handler != null)
            {
                captureHandlerSlots(clip, guiId, handler);
                ItemStack cursor = handler.getCursorStack();

                if (cursor != null && !cursor.isEmpty())
                {
                    PovActionClip.constant(clip.cursorItem, 0F, cursor.copy());
                }
            }
        }

        return clip;
    }


    private static void captureHandlerSlots(GuiPovActionClip clip, String guiId, ScreenHandler handler)
    {
        Map<Integer, ItemStack> containerMap = new LinkedHashMap<>();
        Map<Integer, ItemStack> craftingMap = new LinkedHashMap<>();
        GuiSlotSchema schema = GuiSlotSchema.getOrDefault(guiId);
        int craftingCount = schema.craftingSlots().size();
        int containerIndex = 0;

        for (Slot slot : handler.slots)
        {
            if (slot.inventory instanceof PlayerInventory)
            {
                continue;
            }

            ItemStack stack = slot.getStack();

            if (craftingCount > 0 && containerIndex < craftingCount)
            {
                if (stack != null && !stack.isEmpty())
                {
                    int mappedIndex = mapCraftingSlotIndex(guiId, containerIndex, craftingCount);

                    craftingMap.put(mappedIndex, stack.copy());
                }
            }
            else if (stack != null && !stack.isEmpty())
            {
                int slotIdx = craftingCount > 0 ? containerIndex - craftingCount : containerIndex;

                containerMap.put(slotIdx, stack.copy());
            }

            containerIndex += 1;
        }

        if (!containerMap.isEmpty())
        {
            clip.slotChannels.setSlotsAt(guiId, GuiSlotChannels.GUI_SLOTS, 0F, containerMap);
        }

        if (!craftingMap.isEmpty())
        {
            clip.slotChannels.setSlotsAt(guiId, GuiSlotChannels.CRAFTING_GRID, 0F, craftingMap);
        }
    }


    private static int mapCraftingSlotIndex(String guiId, int handlerIndex, int craftingCount)
    {
        if (GuiSlotSchema.GUI_CRAFTER.equals(guiId))
        {
            return handlerIndex;
        }

        /* Vanilla PlayerScreenHandler and CraftingScreenHandler put result at index 0 */
        return handlerIndex == 0 ? craftingCount - 1 : handlerIndex - 1;
    }


    private LiveGuiPreviewRenderer()
    {}
}
