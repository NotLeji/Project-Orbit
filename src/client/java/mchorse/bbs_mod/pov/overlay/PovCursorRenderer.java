package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.pov.UICursorCropOverlayPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * Renders the POV cursor sprite (custom {@code povCursorTexture} with pixel {@code povCursorCrop}
 * insets, falling back to {@link Icons#CURSOR}) scaled by {@code povCursorScale * cursorLayout.scale}
 * and any held {@code cursor_item} stack with an isolated depth pass.
 */
public class PovCursorRenderer
{
    /**
     * Computes UV pixel crop rectangle {@code [u1, v1, u2, v2]} inside a texture of {@code texW x texH}.
     */
    public static float[] computeCropRegion(int texW, int texH, Vector4f rawCrop)
    {
        int safeW = Math.max(1, texW);
        int safeH = Math.max(1, texH);
        Vector4f crop = UICursorCropOverlayPanel.normalizeCrop(rawCrop == null ? new Vector4f() : new Vector4f(rawCrop));

        float left = MathUtils.clamp(crop.x, 0F, safeW - 1F);
        float top = MathUtils.clamp(crop.y, 0F, safeH - 1F);
        float right = MathUtils.clamp(crop.z, 0F, safeW - left - 1F);
        float bottom = MathUtils.clamp(crop.w, 0F, safeH - top - 1F);

        float u2 = Math.max(left + 1F, safeW - right);
        float v2 = Math.max(top + 1F, safeH - bottom);

        return new float[] {left, top, u2, v2};
    }


    /**
     * Renders the POV cursor and optional dragged {@code cursor_item} for {@code replay} at {@code exactTick}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, int height, boolean forceVisible, boolean forceHidden)
    {
        render(drawContext, mc, replay, exactTick, originX, originY, width, height, forceVisible, forceHidden, null);
    }


    /**
     * Renders the POV cursor with fallback to {@code activeGui} cursor channels when HUD cursor channels are empty.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, int height, boolean forceVisible, boolean forceHidden,
        GuiPovActionClip activeGui)
    {
        if (drawContext == null || replay == null || forceHidden)
        {
            return;
        }

        RecordedHudData hud = replay.keyframes.hud;
        float relGuiTick = activeGui != null ? exactTick - activeGui.tick.get() : 0F;
        boolean channelVisible = !hud.cursorVisible.isEmpty()
            ? Boolean.TRUE.equals(hud.cursorVisible.interpolate(exactTick))
            : (activeGui != null && activeGui.isCursorVisible(relGuiTick));

        if (!forceVisible && !channelVisible)
        {
            return;
        }

        Transform layout = !hud.cursorLayout.isEmpty()
            ? hud.cursorLayout.interpolate(exactTick)
            : (activeGui != null ? activeGui.resolveCursorLayout(relGuiTick) : Transform.DEFAULT);
        float cx = originX + width * 0.5F + layout.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float cy = originY + height * 0.5F - layout.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT;
        ItemStack cursorItem = !hud.cursorItem.isEmpty()
            ? hud.cursorItem.interpolate(exactTick, ItemStack.EMPTY)
            : (activeGui != null ? activeGui.resolveCursorItem(relGuiTick) : ItemStack.EMPTY);

        if (cursorItem != null && !cursorItem.isEmpty())
        {
            renderCursorItem(drawContext, mc, cursorItem, cx, cy);
        }

        renderCursorSprite(drawContext, cx, cy, layout);
    }


    private static void renderCursorItem(DrawContext drawContext, MinecraftClient mc, ItemStack stack, float cx, float cy)
    {
        MatrixStack matrices = drawContext.getMatrices();

        drawContext.draw();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        matrices.push();
        matrices.translate(cx - 8F, cy - 8F, 350F);

        FormUtilsClient.getProvider().setUI(true);

        try
        {
            drawContext.drawItem(stack, 0, 0);

            if (mc != null && mc.textRenderer != null)
            {
                drawContext.drawItemInSlot(mc.textRenderer, stack, 0, 0);
            }
        }
        finally
        {
            FormUtilsClient.getProvider().setUI(false);
            matrices.pop();
        }

        drawContext.draw();
    }


    private static void renderCursorSprite(DrawContext drawContext, float cx, float cy, Transform layout)
    {
        float baseScale = BBSSettings.povCursorScale != null ? BBSSettings.povCursorScale.get() : 1F;
        float sx = HotbarLayoutTransform.safeScale(layout.scale.x) * baseScale;
        float sy = HotbarLayoutTransform.safeScale(layout.scale.y) * baseScale;
        Link textureLink = BBSSettings.povCursorTexture != null ? BBSSettings.povCursorTexture.get() : null;
        Texture texture = textureLink != null ? BBSModClient.getTextures().getTexture(textureLink) : null;
        Batcher2D batcher = new Batcher2D(drawContext);
        MatrixStack matrices = drawContext.getMatrices();

        drawContext.draw();
        matrices.push();
        matrices.translate(cx, cy, 450F);
        matrices.multiply(layout.createRotation());
        matrices.scale(sx, sy, 1F);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (texture != null && texture.width > 0 && texture.height > 0)
        {
            Vector4f rawCrop = BBSSettings.povCursorCrop != null ? BBSSettings.povCursorCrop.get() : null;
            float[] region = computeCropRegion(texture.width, texture.height, rawCrop);
            float drawW = region[2] - region[0];
            float drawH = region[3] - region[1];

            batcher.texturedBox(texture, Colors.WHITE, 0F, 0F, drawW, drawH, region[0], region[1], region[2], region[3], texture.width, texture.height);
        }
        else
        {
            batcher.icon(Icons.CURSOR, Colors.WHITE, 0F, 0F);
        }

        RenderSystem.disableBlend();
        matrices.pop();
    }
}
