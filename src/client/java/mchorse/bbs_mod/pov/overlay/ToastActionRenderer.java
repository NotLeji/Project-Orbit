package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.pov.actions.ToastPovActionClip;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Renders up to 5 stacked vanilla-style toasts ({@code y = 4 + slot * 34}) with quadratic
 * ease-out slide-in/out over {@code clamp(round(duration * 0.15F), 4, 15)} ticks.
 */
public class ToastActionRenderer
{
    public static final int MAX_TOASTS = 5;
    public static final int TOAST_WIDTH = 160;
    public static final int TOAST_HEIGHT = 32;
    public static final int BASE_Y = 4;
    public static final int ROW_STRIDE = 34;

    private static final Identifier TEX_ADVANCEMENT = Identifier.ofVanilla("toast/advancement");
    private static final Identifier TEX_RECIPE = Identifier.ofVanilla("toast/recipe");
    private static final Identifier TEX_TUTORIAL = Identifier.ofVanilla("toast/tutorial");
    private static final Identifier TEX_SYSTEM = Identifier.ofVanilla("toast/system");


    /**
     * Computes slide transition duration in ticks: {@code clamp(round(duration * 0.15F), 4, 15)}.
     */
    public static int computeSlideDuration(int clipDuration)
    {
        return MathUtils.clamp(Math.round(clipDuration * 0.15F), 4, 15);
    }


    /**
     * Computes horizontal slide offset in pixels ({@code 0} = fully visible, {@code 160} = off-screen).
     */
    public static float computeSlideOffsetX(float relativeTick, int clipDuration)
    {
        float slide = computeSlideDuration(clipDuration);
        float progress = 1F;

        if (relativeTick < slide)
        {
            float t = MathUtils.clamp(relativeTick / slide, 0F, 1F);

            progress = 1F - (1F - t) * (1F - t);
        }
        else if (relativeTick > clipDuration - slide)
        {
            float rem = MathUtils.clamp((clipDuration - relativeTick) / slide, 0F, 1F);

            progress = 1F - (1F - rem) * (1F - rem);
        }

        return (1F - progress) * TOAST_WIDTH;
    }


    /**
     * Renders up to 5 active toast notifications for {@code replay} at {@code exactTick}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width)
    {
        if (drawContext == null || mc == null || replay == null)
        {
            return;
        }

        List<ToastPovActionClip> active = new ArrayList<>();

        for (Clip clip : replay.povActions.getClips((int) Math.floor(exactTick)))
        {
            if (clip.enabled.get() && clip instanceof ToastPovActionClip toast)
            {
                float rel = exactTick - toast.tick.get();

                if (toast.isToastVisible(rel))
                {
                    active.add(toast);
                }
            }
        }

        if (active.isEmpty())
        {
            return;
        }

        active.sort(Comparator.comparingInt((ToastPovActionClip t) -> t.layer.get()).thenComparingInt(t -> t.tick.get()));

        int count = Math.min(MAX_TOASTS, active.size());
        MatrixStack matrices = drawContext.getMatrices();

        for (int slot = 0; slot < count; slot++)
        {
            ToastPovActionClip clip = active.get(slot);
            float rel = exactTick - clip.tick.get();
            float slideOffset = computeSlideOffsetX(rel, clip.duration.get());
            float x = originX + width - TOAST_WIDTH + slideOffset;
            float y = originY + BASE_Y + slot * ROW_STRIDE;

            matrices.push();
            matrices.translate(x, y, 200F);
            renderSingleToast(drawContext, mc, clip, rel);
            matrices.pop();
        }
    }


    private static void renderSingleToast(DrawContext drawContext, MinecraftClient mc, ToastPovActionClip clip, float rel)
    {
        String frame = clip.frameType.get();
        Link custom = clip.customTexture.get();
        Texture customTex = custom != null ? BBSModClient.getTextures().getTexture(custom) : null;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (customTex != null && customTex.width > 0 && customTex.height > 0)
        {
            drawContext.draw();
            new Batcher2D(drawContext).texturedBox(customTex, Colors.WHITE, 0F, 0F, TOAST_WIDTH, TOAST_HEIGHT, 0F, 0F, customTex.width, customTex.height, customTex.width, customTex.height);
        }
        else
        {
            Identifier sprite = switch (frame)
            {
                case ToastPovActionClip.FRAME_RECIPE -> TEX_RECIPE;
                case ToastPovActionClip.FRAME_TUTORIAL -> TEX_TUTORIAL;
                case ToastPovActionClip.FRAME_SYSTEM -> TEX_SYSTEM;
                default -> TEX_ADVANCEMENT;
            };

            drawContext.drawGuiTexture(sprite, 0, 0, TOAST_WIDTH, TOAST_HEIGHT);
        }

        RenderSystem.disableBlend();

        ItemStack iconItem = clip.resolveIconItem(rel);

        if (!iconItem.isEmpty())
        {
            FormUtilsClient.getProvider().setUI(true);

            try
            {
                drawContext.drawItem(iconItem, 8, 8);
            }
            finally
            {
                FormUtilsClient.getProvider().setUI(false);
            }
        }

        if (mc.textRenderer != null)
        {
            int titleColor = switch (frame)
            {
                case ToastPovActionClip.FRAME_CHALLENGE -> 0xFFFF55FF;
                case ToastPovActionClip.FRAME_GOAL -> 0xFF55FF55;
                case ToastPovActionClip.FRAME_SYSTEM -> 0xFFFFFFFF;
                default -> 0xFFFFFF00;
            };
            String title = clip.resolveTitle(rel);
            String desc = clip.resolveDescription(rel);
            int textX = iconItem.isEmpty() ? 12 : 30;

            if (desc.isEmpty())
            {
                drawContext.drawText(mc.textRenderer, title, textX, 12, titleColor, false);
            }
            else
            {
                drawContext.drawText(mc.textRenderer, title, textX, 7, titleColor, false);
                drawContext.drawText(mc.textRenderer, desc, textX, 18, 0xFFFFFFFF, false);
            }
        }
    }
}
