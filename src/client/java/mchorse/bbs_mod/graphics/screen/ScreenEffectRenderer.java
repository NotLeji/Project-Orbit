package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.camera.clips.screen.ColorEffect;
import mchorse.bbs_mod.camera.clips.screen.GrainEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneEffect;
import mchorse.bbs_mod.camera.clips.screen.LayeredEffect;
import mchorse.bbs_mod.camera.clips.screen.LetterboxEffect;
import mchorse.bbs_mod.camera.clips.screen.TintEffect;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders layered screen-space effects in timeline track order.
 */
public class ScreenEffectRenderer
{
    /**
     * Renders one timeline track's overlays: flat color overlays, fullscreen shader pass,
     * letterbox/pillarbox bars, and fullscreen tint overlays.
     */
    public static void renderLayer(Batcher2D batcher, int layer, int screenW, int screenH,
        List<ColorEffect> effects, List<LetterboxEffect> letterboxEffects, List<GrainEffect> grainEffects,
        List<HalftoneEffect> halftoneEffects, List<TintEffect> tintEffects)
    {
        List<ColorEffect> overlayEffects = new ArrayList<>();
        List<ColorEffect> shaderEffects = new ArrayList<>();
        List<GrainEffect> layerGrain = new ArrayList<>();
        List<HalftoneEffect> layerHalftone = new ArrayList<>();
        List<LetterboxEffect> layerLetterbox = new ArrayList<>();
        List<TintEffect> layerTints = new ArrayList<>();

        collectLayerEffects(layer, effects, overlayEffects, shaderEffects);
        collectMatchingLayer(layer, grainEffects, layerGrain);
        collectMatchingLayer(layer, halftoneEffects, layerHalftone);
        collectMatchingLayer(layer, letterboxEffects, layerLetterbox);
        collectMatchingLayer(layer, tintEffects, layerTints);

        renderFlatOverlays(batcher, overlayEffects, screenW, screenH);

        if (!shaderEffects.isEmpty() || !layerGrain.isEmpty() || !layerHalftone.isEmpty())
        {
            batcher.flush();
            ColorGradeRenderer.apply(shaderEffects, layerGrain, layerHalftone);
            ColorGradeRenderer.resyncMinecraftState(batcher);
        }

        renderLetterboxList(batcher, layerLetterbox, screenW, screenH);
        renderTintList(batcher, layerTints, screenW, screenH);
    }


    private static void collectLayerEffects(int layer, List<ColorEffect> effects, List<ColorEffect> overlayEffects, List<ColorEffect> shaderEffects)
    {
        for (ColorEffect effect : effects)
        {
            if (effect.layer() != layer)
            {
                continue;
            }

            if (effect.hasOverlay)
            {
                overlayEffects.add(effect);
            }

            if (effect.hasGrade || effect.hasVignette || effect.hasDistort || effect.hasCinematic)
            {
                shaderEffects.add(effect);
            }
        }

        overlayEffects.sort(LayeredEffect.COMPARATOR);
        shaderEffects.sort(LayeredEffect.COMPARATOR);
    }


    private static <T extends LayeredEffect> void collectMatchingLayer(int layer, List<T> source, List<T> dest)
    {
        for (T effect : source)
        {
            if (effect.layer() == layer)
            {
                dest.add(effect);
            }
        }

        dest.sort(LayeredEffect.COMPARATOR);
    }


    private static void renderFlatOverlays(Batcher2D batcher, List<ColorEffect> overlayEffects, int screenW, int screenH)
    {
        if (overlayEffects.isEmpty())
        {
            return;
        }

        Matrix4f cache = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorter = RenderSystem.getVertexSorting();
        Matrix4f ortho = new Matrix4f().ortho(0, screenW, screenH, 0, -1000, 3000);

        RenderSystem.setProjectionMatrix(ortho, VertexSorter.BY_Z);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (ColorEffect effect : overlayEffects)
        {
            batcher.box(0, 0, screenW, screenH, effect.overlayColor);
        }

        batcher.flush();
        RenderSystem.setProjectionMatrix(cache, sorter);
        RenderSystem.enableCull();
    }


    private static void renderLetterboxList(Batcher2D batcher, List<LetterboxEffect> letterboxEffects, int screenW, int screenH)
    {
        if (letterboxEffects.isEmpty())
        {
            return;
        }

        Matrix4f cache = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorter = RenderSystem.getVertexSorting();
        Matrix4f ortho = new Matrix4f().ortho(0, screenW, screenH, 0, -1000, 3000);

        RenderSystem.setProjectionMatrix(ortho, VertexSorter.BY_Z);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (LetterboxEffect le : letterboxEffects)
        {
            renderLetterbox(batcher, le, screenW, screenH);
        }

        batcher.flush();
        RenderSystem.setProjectionMatrix(cache, sorter);
        RenderSystem.enableCull();
    }


    private static void renderTintList(Batcher2D batcher, List<TintEffect> tintEffects, int screenW, int screenH)
    {
        if (tintEffects.isEmpty())
        {
            return;
        }

        Matrix4f cache = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorter = RenderSystem.getVertexSorting();
        Matrix4f ortho = new Matrix4f().ortho(0, screenW, screenH, 0, -100, 100);

        RenderSystem.setProjectionMatrix(ortho, VertexSorter.BY_Z);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (TintEffect te : tintEffects)
        {
            batcher.box(0, 0, screenW, screenH, te.color);
        }

        batcher.flush();
        RenderSystem.setProjectionMatrix(cache, sorter);
        RenderSystem.enableCull();
    }


    /**
     * Collects every unique timeline layer present across all screen effect lists, sorted ascending.
     */
    public static List<Integer> collectLayers(List<ColorEffect> effects, List<LetterboxEffect> letterboxEffects,
        List<GrainEffect> grainEffects, List<HalftoneEffect> halftoneEffects, List<TintEffect> tintEffects)
    {
        List<Integer> layers = new ArrayList<>();

        collectLayerNumbers(layers, effects);
        collectLayerNumbers(layers, letterboxEffects);
        collectLayerNumbers(layers, grainEffects);
        collectLayerNumbers(layers, halftoneEffects);
        collectLayerNumbers(layers, tintEffects);

        layers.sort(null);

        List<Integer> unique = new ArrayList<>(layers.size());

        for (int layer : layers)
        {
            if (unique.isEmpty() || unique.get(unique.size() - 1) != layer)
            {
                unique.add(layer);
            }
        }

        return unique;
    }


    private static void collectLayerNumbers(List<Integer> layers, List<? extends LayeredEffect> effects)
    {
        for (LayeredEffect effect : effects)
        {
            layers.add(effect.layer());
        }
    }


    private static void renderLetterbox(Batcher2D batcher, LetterboxEffect effect, int screenW, int screenH)
    {
        if (effect.width <= 0F && effect.size <= 0F)
        {
            return;
        }

        int barH = (int) (screenH * effect.size);
        float barWidthFactor = effect.width;
        int barW = Math.max(1, Math.round(screenW * barWidthFactor));
        int barX = (screenW - barW) / 2;

        if (barH <= 0 && barX <= 0)
        {
            return;
        }

        float zoom = effect.zoom <= 0F ? 1F : effect.zoom;
        boolean transformed = effect.rotation != 0F || zoom != 1F || effect.offsetX != 0F || effect.offsetY != 0F;

        if (transformed)
        {
            MatrixStack stack = batcher.getContext().getMatrices();

            stack.push();
            stack.translate(effect.offsetX * screenW, effect.offsetY * screenH, 0F);
            stack.translate(screenW / 2F, screenH / 2F, 0F);
            stack.multiply(RotationAxis.POSITIVE_Z.rotation(MathUtils.toRad(effect.rotation)));
            stack.scale(zoom, zoom, 1F);
            stack.translate(-screenW / 2F, -screenH / 2F, 0F);
            renderLetterboxBars(batcher, effect, screenW, screenH, barH);
            stack.pop();
        }
        else
        {
            renderLetterboxBars(batcher, effect, screenW, screenH, barH);
        }
    }


    private static void renderLetterboxBars(Batcher2D batcher, LetterboxEffect effect, int screenW, int screenH, int barH)
    {
        int color = effect.color;
        int smoothH = (int) (barH * MathUtils.clamp(effect.smoothness, 0F, 1F));
        float barWidthFactor = effect.width;
        int barW = Math.max(1, Math.round(screenW * barWidthFactor));
        int barX = (screenW - barW) / 2;
        int rightBarX = barX + barW;

        /* Pillarbox (vertical side bars) when barX > 0 */
        if (barX > 0)
        {
            int smoothW = (int) (barX * MathUtils.clamp(effect.smoothness, 0F, 1F));
            int rightPillarW = screenW - rightBarX;
            int smoothWRight = (int) (rightPillarW * MathUtils.clamp(effect.smoothness, 0F, 1F));

            if (smoothW > 0 || smoothWRight > 0)
            {
                int solidW = barX - smoothW;
                int solidWRight = rightPillarW - smoothWRight;
                int transparent = Colors.setA(color, 0F);

                batcher.box(0, 0, solidW, screenH, color);
                batcher.gradientHBox(solidW, 0, barX, screenH, color, transparent);

                batcher.gradientHBox(rightBarX, 0, rightBarX + smoothWRight, screenH, transparent, color);
                batcher.box(rightBarX + smoothWRight, 0, screenW, screenH, color);
            }
            else
            {
                batcher.box(0, 0, barX, screenH, color);
                batcher.box(rightBarX, 0, screenW, screenH, color);
            }
        }

        /* Letterbox (horizontal top/bottom bars) when barH > 0 */
        if (barH > 0)
        {
            if (smoothH > 0)
            {
                int solidH = barH - smoothH;
                int transparent = Colors.setA(color, 0F);

                batcher.box(0, 0, screenW, solidH, color);
                batcher.box(0, screenH - solidH, screenW, screenH, color);

                batcher.gradientVBox(barX, solidH, rightBarX, barH, color, transparent);
                batcher.gradientVBox(barX, screenH - barH, rightBarX, screenH - solidH, transparent, color);

                if (barX > 0)
                {
                    batcher.box(0, solidH, barX, barH, color);
                    batcher.box(0, screenH - barH, barX, screenH - solidH, color);

                    batcher.box(rightBarX, solidH, screenW, barH, color);
                    batcher.box(rightBarX, screenH - barH, screenW, screenH - solidH, color);
                }
            }
            else
            {
                batcher.box(0, 0, screenW, barH, color);
                batcher.box(0, screenH - barH, screenW, screenH, color);
            }
        }
    }
}
