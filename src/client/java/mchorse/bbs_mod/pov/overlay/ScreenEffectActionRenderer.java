package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.pov.actions.ScreenEffectPovActionClip;
import mchorse.bbs_mod.pov.actions.StatusEffectEntry;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.recording.ScreenEffectRecorder;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Renders all 13 POV {@link ScreenEffectPovActionClip} overlays in layer order {@code 10..100}
 * and updates world/camera/shader helpers ({@link PovSpyglassZoomHelper}, {@link PovNauseaApplier},
 * {@link PovDarknessHelper}).
 */
public class ScreenEffectActionRenderer
{
    private static final Identifier VIGNETTE_TEX = Identifier.ofVanilla("textures/misc/vignette.png");
    private static final Identifier PUMPKIN_TEX = Identifier.ofVanilla("textures/misc/pumpkinblur.png");
    private static final Identifier SPYGLASS_TEX = Identifier.ofVanilla("textures/misc/spyglass_scope.png");
    private static final Identifier FROST_TEX = Identifier.ofVanilla("textures/misc/powder_snow_outline.png");
    private static final Identifier UNDERWATER_TEX = Identifier.ofVanilla("textures/misc/underwater.png");


    /**
     * Computes remaining-duration fade ramp in {@code [0, 1]} for status-effect fallback visuals.
     */
    public static float computeStatusRamp(int durationTicks, float fadeTicks)
    {
        return durationTicks <= 0 ? 0F : MathUtils.clamp(durationTicks / Math.max(1F, fadeTicks), 0F, 1F);
    }


    private static String normalizeEffectId(String effectId)
    {
        if (effectId == null)
        {
            return "";
        }

        return effectId.startsWith("minecraft:") ? effectId.substring(10) : effectId;
    }


    private static List<ScreenEffectPovActionClip> collectActiveScreenClips(RecordedPovActions actions, float exactTick)
    {
        List<ScreenEffectPovActionClip> active = new ArrayList<>();

        if (actions == null)
        {
            return active;
        }

        for (Clip clip : actions.getClips((int) Math.floor(exactTick)))
        {
            if (clip.enabled.get() && clip instanceof ScreenEffectPovActionClip effect)
            {
                active.add(effect);
            }
        }

        active.sort(Comparator.comparingInt(c -> ScreenEffectPovActionClip.getEffectLayer(c.effectType.get())));

        return active;
    }


    /**
     * Synchronizes world/camera potion & screen effect helpers (Speed/Slowness FOV, spyglass,
     * nausea wobble, night vision, blindness, darkness) prior to world rendering.
     */
    public static void syncWorldEffects(Replay replay, float exactTick, boolean screenEffectsEnabled, boolean actionsEnabled)
    {
        syncWorldEffects(replay == null ? null : replay.povActions, exactTick, screenEffectsEnabled, actionsEnabled);
    }


    /**
     * Synchronizes world/camera potion & screen effect helpers from {@code actions}.
     */
    public static void syncWorldEffects(RecordedPovActions actions, float exactTick, boolean screenEffectsEnabled, boolean actionsEnabled)
    {
        if (actions == null || (!screenEffectsEnabled && !actionsEnabled))
        {
            PovSpyglassZoomHelper.reset();
            PovNauseaApplier.reset();
            PovDarknessHelper.reset();

            return;
        }

        float spyglass = 0F;
        float frost = 0F;
        float nausea = 0F;
        float nightVision = 0F;
        float blindness = 0F;
        float darkness = 0F;
        float darknessPulse = 0F;
        int speedAmp = -1;
        int slownessAmp = -1;

        if (screenEffectsEnabled)
        {
            for (ScreenEffectPovActionClip clip : collectActiveScreenClips(actions, exactTick))
            {
                float rel = exactTick - clip.tick.get();
                float intensity = clip.resolveIntensity(rel);
                String type = clip.effectType.get();

                if (ScreenEffectPovActionClip.EFFECT_SPYGLASS.equals(type)) spyglass = Math.max(spyglass, intensity);
                else if (ScreenEffectPovActionClip.EFFECT_FROST.equals(type)) frost = Math.max(frost, intensity);
                else if (ScreenEffectPovActionClip.EFFECT_NAUSEA.equals(type)) nausea = Math.max(nausea, intensity);
                else if (ScreenEffectPovActionClip.EFFECT_NIGHT_VISION.equals(type)) nightVision = Math.max(nightVision, intensity);
                else if (ScreenEffectPovActionClip.EFFECT_BLINDNESS.equals(type)) blindness = Math.max(blindness, intensity);
                else if (ScreenEffectPovActionClip.EFFECT_DARKNESS.equals(type))
                {
                    darkness = Math.max(darkness, intensity);
                    darknessPulse = Math.max(darknessPulse, clip.resolvePulse(rel));
                }
            }
        }

        for (StatusEffectEntry entry : StatusEffectsActionRenderer.collectAllActiveEffects(actions, exactTick))
        {
            String id = normalizeEffectId(entry.effectId);

            if ("speed".equals(id))
            {
                speedAmp = Math.max(speedAmp, entry.amplifier);
            }
            else if ("slowness".equals(id))
            {
                slownessAmp = Math.max(slownessAmp, entry.amplifier);
            }
            else if ("nausea".equals(id))
            {
                nausea = Math.max(nausea, computeStatusRamp(entry.durationTicks, 20F));
            }
            else if ("night_vision".equals(id))
            {
                nightVision = Math.max(nightVision, ScreenEffectRecorder.computeNightVisionIntensity(entry.durationTicks));
            }
            else if ("blindness".equals(id))
            {
                blindness = Math.max(blindness, computeStatusRamp(entry.durationTicks, 20F));
            }
            else if ("darkness".equals(id))
            {
                darkness = Math.max(darkness, computeStatusRamp(entry.durationTicks, 20F));
            }
        }

        PovSpyglassZoomHelper.update(spyglass, frost);
        PovSpyglassZoomHelper.updateStatusFov(PovSpyglassZoomHelper.computeStatusFovMultiplier(speedAmp, slownessAmp));
        PovNauseaApplier.update(nausea, exactTick);
        PovDarknessHelper.update(nightVision, blindness, darkness, darknessPulse);
    }


    /**
     * Synchronizes non-2D world/shader helpers (spyglass zoom, nausea wobble, darkness/blindness/night-vision)
     * and renders active 2D screen effects in ascending {@code getEffectLayer} order.
     */
    public static void renderAndSync(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, int height, boolean enabled)
    {
        renderAndSync(drawContext, mc, replay, exactTick, originX, originY, width, height, enabled, enabled);
    }


    /**
     * Synchronizes world/potion helpers and renders active 2D screen effects + nausea fallback tint.
     */
    public static void renderAndSync(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, int height, boolean screenEffectsEnabled, boolean actionsEnabled)
    {
        syncWorldEffects(replay, exactTick, screenEffectsEnabled, actionsEnabled);

        if (drawContext == null || replay == null || (!screenEffectsEnabled && !actionsEnabled))
        {
            return;
        }

        boolean renderedNauseaTint = false;

        if (screenEffectsEnabled)
        {
            List<ScreenEffectPovActionClip> active = collectActiveScreenClips(replay.povActions, exactTick);

            for (ScreenEffectPovActionClip clip : active)
            {
                float rel = exactTick - clip.tick.get();
                float intensity = clip.resolveIntensity(rel);

                if (intensity <= 0.001F)
                {
                    continue;
                }

                if (ScreenEffectPovActionClip.EFFECT_NAUSEA.equals(clip.effectType.get()))
                {
                    renderedNauseaTint = true;
                }

                renderSingleEffect(drawContext, mc, clip, rel, intensity, exactTick, originX, originY, width, height);
            }
        }

        if (!renderedNauseaTint && PovNauseaApplier.getIntensity() > 0.001F)
        {
            renderNauseaTint(drawContext, PovNauseaApplier.getIntensity() * 0.2F, originX, originY, width, height);
        }
    }


    private static void renderSingleEffect(DrawContext drawContext, MinecraftClient mc, ScreenEffectPovActionClip clip,
        float rel, float intensity, float exactTick, int originX, int originY, int width, int height)
    {
        String type = clip.effectType.get();

        switch (type)
        {
            case ScreenEffectPovActionClip.EFFECT_SUFFOCATION -> renderSuffocation(drawContext, mc, clip.resolveBlockItem(rel), intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_UNDERWATER -> renderTiledTexture(drawContext, UNDERWATER_TEX, intensity * 0.45F, 1F, 1F, 1F, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_PUMPKIN -> renderFullscreenTexture(drawContext, PUMPKIN_TEX, intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_SPYGLASS -> renderSpyglass(drawContext, intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_FROST -> renderFullscreenTexture(drawContext, FROST_TEX, intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_PORTAL -> renderPortal(drawContext, mc, intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_FIRE -> renderFireOverlay(drawContext, intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_VIGNETTE -> renderVignette(drawContext, intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_TOTEM -> renderTotemPop(drawContext, mc, clip, rel, intensity, originX, originY, width, height);
            case ScreenEffectPovActionClip.EFFECT_NAUSEA -> renderNauseaTint(drawContext, intensity * 0.2F, originX, originY, width, height);
            default -> {}
        }
    }


    private static void renderSuffocation(DrawContext drawContext, MinecraftClient mc, ItemStack item, float intensity,
        int originX, int originY, int width, int height)
    {
        Block block = Blocks.STONE;

        if (item != null && !item.isEmpty() && item.getItem() instanceof BlockItem blockItem)
        {
            block = blockItem.getBlock();
        }

        if (mc == null || mc.getBlockRenderManager() == null)
        {
            return;
        }

        Sprite sprite = mc.getBlockRenderManager().getModels().getModelParticleSprite(block.getDefaultState());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(0.1F, 0.1F, 0.1F, intensity);
        drawContext.drawSprite(originX, originY, 0, width, height, sprite);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }


    private static void renderPortal(DrawContext drawContext, MinecraftClient mc, float intensity,
        int originX, int originY, int width, int height)
    {
        if (mc == null || mc.getBlockRenderManager() == null)
        {
            return;
        }

        Sprite sprite = mc.getBlockRenderManager().getModels().getModelParticleSprite(Blocks.NETHER_PORTAL.getDefaultState());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, intensity * 0.8F);
        drawContext.drawSprite(originX, originY, 0, width, height, sprite);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }


    private static void renderFireOverlay(DrawContext drawContext, float intensity,
        int originX, int originY, int width, int height)
    {
        Sprite sprite = ModelLoader.FIRE_1.getSprite();
        int y = originY + height / 2;
        int h = height - height / 2;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 0.9F * intensity);
        drawContext.drawSprite(originX, y, 0, width, h, sprite);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }


    private static void renderSpyglass(DrawContext drawContext, float intensity,
        int originX, int originY, int width, int height)
    {
        float side = Math.min(width, height) * 0.5F * (0.5F + 0.625F * intensity);
        int size = Math.max(16, Math.round(side * 2F));
        int left = originX + (width - size) / 2;
        int top = originY + (height - size) / 2;
        int right = left + size;
        int bottom = top + size;
        int black = ((Math.round(intensity * 255F) & 0xFF) << 24);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, intensity);
        drawContext.drawTexture(SPYGLASS_TEX, left, top, 0F, 0F, size, size, size, size);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();

        drawContext.fill(originX, originY, originX + width, top, black);
        drawContext.fill(originX, bottom, originX + width, originY + height, black);
        drawContext.fill(originX, top, left, bottom, black);
        drawContext.fill(right, top, originX + width, bottom, black);
    }


    private static void renderVignette(DrawContext drawContext, float intensity,
        int originX, int originY, int width, int height)
    {
        float v = MathUtils.clamp(intensity, 0F, 1F);

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
            GlStateManager.SrcFactor.ZERO,
            GlStateManager.DstFactor.ONE_MINUS_SRC_COLOR,
            GlStateManager.SrcFactor.ONE,
            GlStateManager.DstFactor.ZERO
        );
        RenderSystem.setShaderColor(v, v, v, 1F);
        drawContext.drawTexture(VIGNETTE_TEX, originX, originY, 0F, 0F, width, height, width, height);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }


    private static void renderTotemPop(DrawContext drawContext, MinecraftClient mc, ScreenEffectPovActionClip clip,
        float rel, float intensity, int originX, int originY, int width, int height)
    {
        float p = clip.resolveProgress(rel);

        if (p <= 0F || p >= 1F)
        {
            return;
        }

        ItemStack stack = clip.resolveBlockItem(rel);

        if (stack.isEmpty())
        {
            stack = new ItemStack(Items.TOTEM_OF_UNDYING);
        }

        float inv = 1F - p;
        float sin = MathHelper.sin(p * MathUtils.PI);
        float scale = Math.min(width, height) * 0.38F * sin * intensity;
        MatrixStack matrices = drawContext.getMatrices();

        drawContext.draw();
        matrices.push();
        matrices.translate(originX + width * 0.5F, originY + height * 0.5F, 150F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(inv * inv * 45F));
        matrices.scale(scale / 16F, scale / 16F, 1F);

        FormUtilsClient.getProvider().setUI(true);

        try
        {
            drawContext.drawItem(stack, -8, -8);
        }
        finally
        {
            FormUtilsClient.getProvider().setUI(false);
            matrices.pop();
        }

        drawContext.draw();
    }


    private static void renderNauseaTint(DrawContext drawContext, float alpha, int originX, int originY, int width, int height)
    {
        int a = MathUtils.clamp(Math.round(alpha * 255F), 0, 255);

        if (a > 0)
        {
            drawContext.fill(originX, originY, originX + width, originY + height, (a << 24) | 0x00409920);
        }
    }


    private static void renderFullscreenTexture(DrawContext drawContext, Identifier texture, float alpha,
        int originX, int originY, int width, int height)
    {
        renderTiledTexture(drawContext, texture, alpha, 1F, 1F, 1F, originX, originY, width, height);
    }


    private static void renderTiledTexture(DrawContext drawContext, Identifier texture, float alpha,
        float r, float g, float b, int originX, int originY, int width, int height)
    {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(r, g, b, MathUtils.clamp(alpha, 0F, 1F));
        drawContext.drawTexture(texture, originX, originY, 0F, 0F, width, height, width, height);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }
}
