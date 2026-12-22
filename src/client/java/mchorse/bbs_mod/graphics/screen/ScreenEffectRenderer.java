package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.camera.clips.screen.ColorEffect;
import mchorse.bbs_mod.camera.clips.screen.GrainEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneEffect;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameEffect;
import mchorse.bbs_mod.camera.clips.screen.LayeredEffect;
import mchorse.bbs_mod.camera.clips.screen.LetterboxEffect;
import mchorse.bbs_mod.camera.clips.screen.ShaderEffect;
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
        renderLayer(batcher, layer, screenW, screenH, effects, letterboxEffects, grainEffects, halftoneEffects, tintEffects, List.of(), List.of());
    }


    public static void renderLayer(Batcher2D batcher, int layer, int screenW, int screenH,
        List<ColorEffect> effects, List<LetterboxEffect> letterboxEffects, List<GrainEffect> grainEffects,
        List<HalftoneEffect> halftoneEffects, List<TintEffect> tintEffects,
        List<ImpactFrameEffect> impactEffects, List<ShaderEffect> shaderPassEffects)
    {
        List<ColorEffect> overlayEffects = new ArrayList<>();
        List<ColorEffect> shaderEffects = new ArrayList<>();
        List<GrainEffect> layerGrain = new ArrayList<>();
        List<HalftoneEffect> layerHalftone = new ArrayList<>();
        List<LetterboxEffect> layerLetterbox = new ArrayList<>();
        List<TintEffect> layerTints = new ArrayList<>();
        List<ImpactFrameEffect> layerImpact = new ArrayList<>();
        List<ShaderEffect> layerShaders = new ArrayList<>();

        collectLayerEffects(layer, effects, overlayEffects, shaderEffects);
        collectMatchingLayer(layer, grainEffects, layerGrain);
        collectMatchingLayer(layer, halftoneEffects, layerHalftone);
        collectMatchingLayer(layer, letterboxEffects, layerLetterbox);
        collectMatchingLayer(layer, tintEffects, layerTints);
        collectMatchingLayer(layer, impactEffects, layerImpact);
        collectMatchingLayer(layer, shaderPassEffects, layerShaders);

        renderFlatOverlays(batcher, overlayEffects, screenW, screenH);

        boolean ranRawGl = false;

        if (!shaderEffects.isEmpty() || !layerGrain.isEmpty() || !layerHalftone.isEmpty())
        {
            batcher.flush();
            ColorGradeRenderer.apply(shaderEffects, layerGrain, layerHalftone);
            ranRawGl = true;
        }

        if (!layerImpact.isEmpty())
        {
            if (!ranRawGl)
            {
                batcher.flush();
            }

            ImpactFrameRenderer.apply(layerImpact);
            ranRawGl = true;
        }

        if (!layerShaders.isEmpty())
        {
            if (!ranRawGl)
            {
                batcher.flush();
            }

            CustomShaderRenderer.apply(layerShaders);
            ranRawGl = true;
        }

        if (ranRawGl)
        {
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

            if (effect.hasOverlay && !effect.hasMask())
            {
                overlayEffects.add(effect);
            }

            if (effect.hasGrade || effect.hasVignette || effect.hasDistort || effect.hasCinematic || (effect.hasOverlay && effect.hasMask()))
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
        return collectLayers(effects, letterboxEffects, grainEffects, halftoneEffects, tintEffects, List.of(), List.of());
    }


    /**
     * Collects every unique timeline layer present across all screen effect lists, sorted ascending.
     */
    public static List<Integer> collectLayers(List<ColorEffect> effects, List<LetterboxEffect> letterboxEffects,
        List<GrainEffect> grainEffects, List<HalftoneEffect> halftoneEffects, List<TintEffect> tintEffects,
        List<ImpactFrameEffect> impactEffects, List<ShaderEffect> shaderEffects)
    {
        List<Integer> layers = new ArrayList<>();

        collectLayerNumbers(layers, effects);
        collectLayerNumbers(layers, letterboxEffects);
        collectLayerNumbers(layers, grainEffects);
        collectLayerNumbers(layers, halftoneEffects);
        collectLayerNumbers(layers, tintEffects);
        collectLayerNumbers(layers, impactEffects);
        collectLayerNumbers(layers, shaderEffects);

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
        int transparent = Colors.setA(color, 0F);
        float smooth = MathUtils.clamp(effect.smoothness, 0F, 1F);
        int clampedBarH = Math.max(0, Math.min(screenH / 2, barH));
        int smoothH = clampedBarH > 0 ? (int) (clampedBarH * smooth) : 0;
        int solidH = clampedBarH - smoothH;
        int botInnerY = screenH - clampedBarH;
        int botSolidY = screenH - solidH;

        int barW = Math.max(1, Math.round(screenW * effect.width));
        int barX = Math.max(0, (screenW - barW) / 2);
        int rightBarX = barX + barW;
        int rightPillarW = Math.max(0, screenW - rightBarX);
        int smoothW = barX > 0 ? (int) (barX * smooth) : 0;
        int smoothWRight = rightPillarW > 0 ? (int) (rightPillarW * smooth) : 0;
        int solidW = barX - smoothW;
        int rightSolidX = rightBarX + smoothWRight;

        if (solidH > 0)
        {
            batcher.box(0, 0, screenW, solidH, color);
            batcher.box(0, botSolidY, screenW, screenH, color);
        }

        if (solidW > 0)
        {
            batcher.box(0, solidH, solidW, botSolidY, color);
        }

        if (rightSolidX < screenW)
        {
            batcher.box(rightSolidX, solidH, screenW, botSolidY, color);
        }

        if (smoothH > 0)
        {
            batcher.gradientVBox(barX, solidH, rightBarX, clampedBarH, color, transparent);
            batcher.gradientVBox(barX, botInnerY, rightBarX, botSolidY, transparent, color);
        }

        if (smoothW > 0)
        {
            batcher.gradientHBox(solidW, clampedBarH, barX, botInnerY, color, transparent);
        }

        if (smoothWRight > 0)
        {
            batcher.gradientHBox(rightBarX, clampedBarH, rightSolidX, botInnerY, transparent, color);
        }

        if (smoothH > 0 && smoothW > 0)
        {
            renderCornerFeather(batcher, solidW, solidH, barX, clampedBarH, color, false, false);
            renderCornerFeather(batcher, solidW, botInnerY, barX, botSolidY, color, false, true);
        }

        if (smoothH > 0 && smoothWRight > 0)
        {
            renderCornerFeather(batcher, rightBarX, solidH, rightSolidX, clampedBarH, color, true, false);
            renderCornerFeather(batcher, rightBarX, botInnerY, rightSolidX, botSolidY, color, true, true);
        }
    }


    private static void renderCornerFeather(Batcher2D batcher, int x1, int y1, int x2, int y2, int color, boolean flipX, boolean flipY)
    {
        if (x2 <= x1 || y2 <= y1)
        {
            return;
        }

        int steps = 8;
        float baseAlpha = Colors.getA(color);
        float w = x2 - x1;
        float h = y2 - y1;

        for (int iy = 0; iy < steps; iy++)
        {
            float vy0 = iy / (float) steps;
            float vy1 = (iy + 1) / (float) steps;
            float cy0 = y1 + h * vy0;
            float ch = y1 + h * vy1 - cy0;
            float v0 = flipY ? 1F - vy0 : vy0;
            float v1 = flipY ? 1F - vy1 : vy1;

            for (int ix = 0; ix < steps; ix++)
            {
                float vx0 = ix / (float) steps;
                float vx1 = (ix + 1) / (float) steps;
                float cx0 = x1 + w * vx0;
                float cw = x1 + w * vx1 - cx0;
                float u0 = flipX ? 1F - vx0 : vx0;
                float u1 = flipX ? 1F - vx1 : vx1;

                int cTL = Colors.setA(color, (1F - u0 * v0) * baseAlpha);
                int cTR = Colors.setA(color, (1F - u1 * v0) * baseAlpha);
                int cBL = Colors.setA(color, (1F - u0 * v1) * baseAlpha);
                int cBR = Colors.setA(color, (1F - u1 * v1) * baseAlpha);

                batcher.box(cx0, cy0, cw, ch, cTL, cTR, cBL, cBR);
            }
        }
    }
}
