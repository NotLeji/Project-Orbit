package mchorse.bbs_mod.ui.film;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.clips.screen.CinematicClip;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorEffect;
import mchorse.bbs_mod.camera.clips.screen.GrainEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameEffect;
import mchorse.bbs_mod.camera.clips.screen.LetterboxEffect;
import mchorse.bbs_mod.camera.clips.screen.LetterboxClip;
import mchorse.bbs_mod.camera.clips.screen.ShaderClip;
import mchorse.bbs_mod.camera.clips.screen.ShaderEffect;
import mchorse.bbs_mod.camera.clips.screen.TintClip;
import mchorse.bbs_mod.camera.clips.screen.TintEffect;
import mchorse.bbs_mod.graphics.screen.ScreenEffectRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Draws every overlay of the finished frame in ascending timeline track order: screen post-processing
 * effects, images, and subtitles per track, followed by any addon-registered overlay renderers.
 */
public class FrameOverlays
{
    private static final List<IFrameOverlayRenderer> RENDERERS = new ArrayList<>();


    /**
     * Clears or initializes the addon overlay registry before {@code RegisterFrameOverlaysEvent}.
     */
    public static void setup()
    {
        RENDERERS.clear();
    }


    public static void register(IFrameOverlayRenderer renderer)
    {
        RENDERERS.add(renderer);
    }


    public static void render(MatrixStack stack, Batcher2D batcher, ClipContext context)
    {
        if (context == null)
        {
            return;
        }

        List<ColorEffect> colorEffects = ColorClip.getEffects(context);
        List<LetterboxEffect> letterboxEffects = LetterboxClip.getEffects(context);
        List<GrainEffect> grainEffects = CinematicClip.getGrainEffects(context);
        List<HalftoneEffect> halftoneEffects = HalftoneClip.getEffects(context);
        List<ImpactFrameEffect> impactEffects = ImpactFrameClip.getEffects(context);
        List<ShaderEffect> shaderEffects = ShaderClip.getEffects(context);
        List<TintEffect> tintEffects = TintClip.getTints(context);
        List<ImageOverlay> images = ImageClip.getImages(context);
        List<Subtitle> subtitles = SubtitleClip.getSubtitles(context);

        boolean hasLayered = !colorEffects.isEmpty() || !letterboxEffects.isEmpty()
            || !grainEffects.isEmpty() || !halftoneEffects.isEmpty()
            || !impactEffects.isEmpty() || !shaderEffects.isEmpty()
            || !tintEffects.isEmpty() || !images.isEmpty() || !subtitles.isEmpty();

        if (!hasLayered && RENDERERS.isEmpty())
        {
            return;
        }

        if (hasLayered)
        {
            MinecraftClient mc = MinecraftClient.getInstance();
            int screenW = Math.max(1, mc.getWindow().getScaledWidth());
            int screenH = Math.max(1, mc.getWindow().getScaledHeight());
            int[] prevViewport = new int[4];

            GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);
            RenderSystem.disableDepthTest();

            Map<Object, Integer> overlayLayers = trackOfOverlays(context);
            Map<ImageOverlay, Integer> imageLayers = mapByLayer(images, overlayLayers);
            Map<Subtitle, Integer> subtitleLayers = mapByLayer(subtitles, overlayLayers);

            for (int track : collectTracks(colorEffects, letterboxEffects, grainEffects, halftoneEffects, tintEffects, impactEffects, shaderEffects, imageLayers, subtitleLayers))
            {
                ScreenEffectRenderer.renderLayer(batcher, track, screenW, screenH, colorEffects, letterboxEffects, grainEffects, halftoneEffects, tintEffects, impactEffects, shaderEffects);
                UIImageRenderer.renderImages(stack, batcher, atLayer(images, imageLayers, track));
                UISubtitleRenderer.renderSubtitles(stack, batcher, atLayer(subtitles, subtitleLayers, track));
                batcher.flush();
            }
            colorEffects.clear();
            letterboxEffects.clear();
            grainEffects.clear();
            halftoneEffects.clear();
            impactEffects.clear();
            shaderEffects.clear();

            tintEffects.clear();
            RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
            RenderSystem.enableDepthTest();
        }

        for (IFrameOverlayRenderer renderer : RENDERERS)
        {
            renderer.render(stack, batcher, context);
        }
    }


    /**
     * Returns all tracks that carry at least one effect or overlay, sorted ascending.
     */
    public static TreeSet<Integer> collectTracks(List<ColorEffect> effects, List<LetterboxEffect> letterboxEffects,
        List<GrainEffect> grainEffects, List<HalftoneEffect> halftoneEffects, List<TintEffect> tintEffects,
        Map<ImageOverlay, Integer> imageLayers, Map<Subtitle, Integer> subtitleLayers)
    {
        return collectTracks(effects, letterboxEffects, grainEffects, halftoneEffects, tintEffects, List.of(), List.of(), imageLayers, subtitleLayers);
    }


    /**
     * Returns all tracks that carry at least one effect or overlay, sorted ascending.
     */
    public static TreeSet<Integer> collectTracks(List<ColorEffect> effects, List<LetterboxEffect> letterboxEffects,
        List<GrainEffect> grainEffects, List<HalftoneEffect> halftoneEffects, List<TintEffect> tintEffects,
        List<ImpactFrameEffect> impactEffects, List<ShaderEffect> shaderEffects,
        Map<ImageOverlay, Integer> imageLayers, Map<Subtitle, Integer> subtitleLayers)
    {
        TreeSet<Integer> tracks = new TreeSet<>(ScreenEffectRenderer.collectLayers(effects, letterboxEffects, grainEffects, halftoneEffects, tintEffects, impactEffects, shaderEffects));

        tracks.addAll(imageLayers.values());
        tracks.addAll(subtitleLayers.values());

        return tracks;
    }


    private static Map<Object, Integer> trackOfOverlays(ClipContext context)
    {
        Map<Object, Integer> layers = new IdentityHashMap<>();

        if (context.clips == null)
        {
            return layers;
        }

        for (Clip clip : context.clips.get())
        {
            if (clip instanceof ImageClip image)
            {
                layers.put(image.getOverlay(), image.layer.get());
            }
            else if (clip instanceof SubtitleClip subtitle)
            {
                layers.put(subtitle.getSubtitle(), subtitle.layer.get());
            }
        }

        return layers;
    }


    private static <T> Map<T, Integer> mapByLayer(List<T> overlays, Map<Object, Integer> layers)
    {
        Map<T, Integer> byLayer = new IdentityHashMap<>(overlays.size());

        for (T overlay : overlays)
        {
            byLayer.put(overlay, layers.getOrDefault(overlay, 0));
        }

        return byLayer;
    }


    private static <T> List<T> atLayer(List<T> overlays, Map<T, Integer> layers, int track)
    {
        List<T> here = new ArrayList<>();

        for (T overlay : overlays)
        {
            if (layers.get(overlay) == track)
            {
                here.add(overlay);
            }
        }

        return here;
    }


    public static interface IFrameOverlayRenderer
    {
        public void render(MatrixStack stack, Batcher2D batcher, ClipContext context);
    }
}
