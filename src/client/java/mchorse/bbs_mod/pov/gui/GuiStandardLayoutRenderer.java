package mchorse.bbs_mod.pov.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import org.lwjgl.opengl.GL11;

/**
 * Renders the standard container backdrop dim ({@code #C0101010..#D0101010}),
 * applies {@code gui_layout} + {@code gui_opacity} + recipe-book horizontal shift,
 * and draws the GUI background texture and standard title/inventory labels.
 */
public final class GuiStandardLayoutRenderer
{
    public static final int RECIPE_OPEN_SHIFT = 77;


    /**
     * Renders the fullscreen background dim gradient scaled by {@code bgOpacity}.
     */
    public static void renderBackgroundDim(DrawContext drawContext, int originX, int originY, int width, int height, float bgOpacity)
    {
        float clamped = MathUtils.clamp(bgOpacity, 0F, 1F);

        if (clamped <= 0.001F)
        {
            return;
        }

        int topAlpha = MathUtils.clamp(Math.round(0xC0 * clamped), 0, 255);
        int bottomAlpha = MathUtils.clamp(Math.round(0xD0 * clamped), 0, 255);
        int topColor = (topAlpha << 24) | 0x101010;
        int bottomColor = (bottomAlpha << 24) | 0x101010;

        drawContext.draw();
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawContext.fillGradient(originX, originY, originX + width, originY + height, topColor, bottomColor);
        drawContext.draw();
    }


    /**
     * Computes the centered {@code [guiX, guiY, bgWidth, bgHeight]} rectangle before {@code gui_layout}.
     */
    public static int[] computeGuiOrigin(GuiSlotSchema schema, int originX, int originY, int width, int height, boolean recipeBookOpen)
    {
        int bgW = schema.bgWidth();
        int bgH = schema.bgHeight();
        int guiX = originX + (width - bgW) / 2;
        int guiY = originY + (height - bgH) / 2;

        if (recipeBookOpen && schema.supportsRecipeBook())
        {
            guiX += RECIPE_OPEN_SHIFT;
        }

        return new int[] {guiX, guiY, bgW, bgH};
    }


    /**
     * Pushes {@code gui_layout} around the center of the GUI panel and sets shader alpha to {@code guiOpacity}.
     */
    public static void pushGuiTransform(DrawContext drawContext, int guiX, int guiY, int bgW, int bgH, Transform layout, float guiOpacity)
    {
        MatrixStack matrices = drawContext.getMatrices();

        matrices.push();

        if (layout != null)
        {
            float sx = Math.abs(layout.scale.x) < 0.05F ? Math.copySign(0.05F, layout.scale.x) : layout.scale.x;
            float sy = Math.abs(layout.scale.y) < 0.05F ? Math.copySign(0.05F, layout.scale.y) : layout.scale.y;
            boolean hasRotate = layout.rotate.lengthSquared() > 1.0E-6F || (layout.rotationMode == Transform.RotationMode.QUATERNION && Math.abs(layout.quat.w) < 0.9999F);

            if (!hasRotate && Math.abs(sx - 1F) < 1.0E-4F && Math.abs(sy - 1F) < 1.0E-4F)
            {
                matrices.translate(layout.translate.x * 2F, -layout.translate.y * 2F, 0F);
            }
            else
            {
                int cx = guiX + Math.round(bgW * 0.5F);
                int cy = guiY + Math.round(bgH * 0.5F);

                matrices.translate(cx + layout.translate.x * 2F, cy - layout.translate.y * 2F, 0F);
                matrices.multiply(layout.createRotation());
                matrices.scale(sx, sy, 1F);
                matrices.translate(-cx, -cy, 0F);
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, MathUtils.clamp(guiOpacity, 0F, 1F));
    }


    /**
     * Restores shader color and pops the matrix pushed by {@link #pushGuiTransform}.
     */
    public static void popGuiTransform(DrawContext drawContext)
    {
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
        drawContext.getMatrices().pop();
    }


    /**
     * Draws the standard texture background (including 3-row {@code generic_54.png} slicing)
     * and standard title / {@code "Inventory"} labels.
     */
    public static void renderStandardBackground(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        GuiTypeEntry entry, int guiX, int guiY)
    {
        GuiSlotSchema schema = entry.schema();
        String guiId = schema.guiId();
        int bgW = schema.bgWidth();
        int bgH = schema.bgHeight();

        if (GuiSlotSchema.GUI_CHEST.equals(guiId) || GuiSlotSchema.GUI_BARREL.equals(guiId) || GuiSlotSchema.GUI_ENDER_CHEST.equals(guiId))
        {
            drawContext.drawTexture(entry.texture(), guiX, guiY, 0, 0, bgW, 71);
            drawContext.drawTexture(entry.texture(), guiX, guiY + 71, 0, 125, bgW, 97);
        }
        else
        {
            drawContext.drawTexture(entry.texture(), guiX, guiY, 0, 0, bgW, bgH);
        }

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font == null)
        {
            return;
        }

        if (entry.drawTitle())
        {
            String title = clip.resolveTitle();

            if (!title.isEmpty())
            {
                int tx;

                if (GuiSlotSchema.GUI_FURNACE.equals(guiId) || GuiSlotSchema.GUI_BLAST_FURNACE.equals(guiId)
                    || GuiSlotSchema.GUI_SMOKER.equals(guiId) || GuiSlotSchema.GUI_BREWING_STAND.equals(guiId)
                    || GuiSlotSchema.GUI_DISPENSER.equals(guiId) || GuiSlotSchema.GUI_DROPPER.equals(guiId))
                {
                    tx = guiX + (bgW - font.getWidth(title)) / 2;
                }
                else
                {
                    tx = guiX + entry.titleX();
                }

                drawContext.drawText(font, title, tx, guiY + entry.titleY(), 0x404040, false);
            }
        }

        if (entry.drawInvTitle() && entry.playerInvTitleY() >= 0)
        {
            int invTitleX = GuiSlotSchema.GUI_VILLAGER.equals(guiId) ? guiX + 108 : guiX + schema.playerInvX();

            drawContext.drawText(font, "Inventory", invTitleX, guiY + entry.playerInvTitleY(), 0x404040, false);
        }
    }


    private GuiStandardLayoutRenderer()
    {}
}
