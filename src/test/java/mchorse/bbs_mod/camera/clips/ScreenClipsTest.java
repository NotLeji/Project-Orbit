package mchorse.bbs_mod.camera.clips;

import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.screen.AspectRatioPreset;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorEffect;
import mchorse.bbs_mod.camera.clips.screen.GrainEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.camera.clips.screen.LayeredEffect;
import mchorse.bbs_mod.camera.clips.screen.LetterboxEffect;
import mchorse.bbs_mod.camera.clips.screen.TintClip;
import mchorse.bbs_mod.camera.clips.screen.LetterboxClip;
import mchorse.bbs_mod.camera.clips.screen.TintEffect;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.graphics.screen.ScreenEffectRenderer;
import mchorse.bbs_mod.ui.film.FrameOverlays;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.ArrayList;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Headless checks for screen post-processing clips, effect layering, and serialization.
 */
public class ScreenClipsTest
{
    private static int checks;
    private static int failures;


    public static void main(String[] args)
    {
        checks = 0;
        failures = 0;

        testLayeredEffectSorting();
        testTintClipContextCarrier();
        testColorClip();
        testLetterboxClip();
        testVignetteClip();
        testHalftoneClip();
        testLayerAndTrackCollection();

        if (failures > 0)
        {
            throw new AssertionError(failures + " of " + checks + " screen clips checks failed");
        }

        System.out.println("ScreenClipsTest: " + checks + " checks passed!");
    }


    private static void testLayeredEffectSorting()
    {
        TintEffect layer2First = new TintEffect();
        layer2First.layer = 2;
        layer2First.renderOrder = 0;

        TintEffect layer0Second = new TintEffect();
        layer0Second.layer = 0;
        layer0Second.renderOrder = 5;

        TintEffect layer0First = new TintEffect();
        layer0First.layer = 0;
        layer0First.renderOrder = 1;

        List<LayeredEffect> list = new ArrayList<>(Arrays.asList(layer2First, layer0Second, layer0First));

        list.sort(LayeredEffect.COMPARATOR);

        check(list.get(0) == layer0First, "Lower layer and lower renderOrder sort first");
        check(list.get(1) == layer0Second, "Same layer breaks ties by renderOrder ascending");
        check(list.get(2) == layer2First, "Higher layer sorts last");
    }


    private static void testTintClipContextCarrier()
    {
        ClipContext<Clip, Position> context = dummyContext(0, 0F);
        List<TintEffect> first = TintClip.getTints(context);
        TintEffect tint = new TintEffect();

        tint.layer = 3;
        tint.renderOrder = 2;
        tint.color = 0x80FF0000;
        first.add(tint);

        List<TintEffect> second = TintClip.getTints(context);

        check(first == second, "TintClip.getTints returns stable context-scoped list");
        check(second.size() == 1 && second.get(0).color == 0x80FF0000, "TintEffect preserves tint color");
        check(second.get(0).layer() == 3 && second.get(0).renderOrder() == 2, "TintEffect exposes layer and renderOrder");
    }


    private static void testLayerAndTrackCollection()
    {
        ColorEffect color = new ColorEffect();
        color.layer = 2;

        LetterboxEffect letterbox = new LetterboxEffect();
        letterbox.layer = 0;

        GrainEffect grain = new GrainEffect();
        grain.layer = 2;

        HalftoneEffect halftone = new HalftoneEffect();
        halftone.layer = 4;

        TintEffect tint = new TintEffect();
        tint.layer = 1;

        List<Integer> layers = ScreenEffectRenderer.collectLayers(
            Arrays.asList(color),
            Arrays.asList(letterbox),
            Arrays.asList(grain),
            Arrays.asList(halftone),
            Arrays.asList(tint)
        );

        check(Arrays.asList(0, 1, 2, 4).equals(layers), "collectLayers sorts and deduplicates layers ascending");

        ImageOverlay img = new ImageOverlay();
        Subtitle sub = new Subtitle();
        Map<ImageOverlay, Integer> imageLayers = new IdentityHashMap<>();
        Map<Subtitle, Integer> subtitleLayers = new IdentityHashMap<>();

        imageLayers.put(img, 3);
        subtitleLayers.put(sub, 5);

        TreeSet<Integer> tracks = FrameOverlays.collectTracks(
            Arrays.asList(color),
            Arrays.asList(letterbox),
            Arrays.asList(grain),
            Arrays.asList(halftone),
            Arrays.asList(tint),
            imageLayers,
            subtitleLayers
        );

        check(Arrays.asList(0, 1, 2, 3, 4, 5).equals(new ArrayList<>(tracks)), "collectTracks interleaves effect and overlay tracks");
    }


    private static void testColorClip()
    {
        ColorClip base = new ColorClip();
        Clip created = base.copy();

        check(created instanceof ColorClip, "ColorClip.copy returns ColorClip");
        check(base.channels.length == 14, "ColorClip declares 14 channels");

        base.layer.set(0);
        base.brightness.insert(0F, 1.0D);

        ColorClip top = new ColorClip();

        top.layer.set(2);
        top.contrast.insert(0F, 2.0D);
        top.overlayAlpha.insert(0F, 2.0D);
        top.overlayColor.set(0xFFFF0000);

        ClipContext<Clip, Position> context = dummyContext(0, 0F);
        Position position = new Position();

        context.count = 0;
        base.apply(context, position);
        context.count = 1;
        top.apply(context, position);

        List<ColorEffect> effects = ColorClip.getEffects(context);

        check(effects.size() == 2, "Two ColorClips on different layers emit two distinct effects");
        check(effects.get(0).layer() == 0 && Math.abs(effects.get(0).brightness - 0.25F) < 1e-4F, "First ColorClip sets layer 0 brightness");
        check(effects.get(1).layer() == 2 && Math.abs(effects.get(1).contrast - 0.5F) < 1e-4F, "Second ColorClip sets layer 2 contrast");
        check(effects.get(1).hasOverlay, "ColorClip overlayAlpha enables flat overlay");
    }


    private static void testLetterboxClip()
    {
        LetterboxClip clip = new LetterboxClip();

        check(clip.copy() instanceof LetterboxClip, "LetterboxClip.copy returns LetterboxClip");
        check(Math.abs(clip.height.get() - 0.48D) < 1e-4D, "Letterbox default height is 0.48");
        check(Math.abs(clip.width.get() - 1.0D) < 1e-4D, "Letterbox default width is 1.0");
        check(clip.channels.length == 8, "LetterboxClip declares 8 channels");
        check(clip.get("height") instanceof ValueDouble, "height is ValueDouble at root");
        check(clip.get("width") instanceof ValueDouble, "width is ValueDouble at root");
        check(clip.get("smoothness") instanceof ValueDouble, "smoothness is ValueDouble at root");
        check(clip.get("color") instanceof ValueColor, "color is ValueColor at root");
        check(clip.get("channels") instanceof ValueGroup, "channels is ValueGroup");
        check(clip.channelsGroup.get("height") instanceof KeyframeChannel, "channelsGroup contains height channel");

        float canvasRatio = 16F / 9F;

        clip.aspectPreset.set(AspectRatioPreset.SCOPE_239.ordinal());
        clip.applyAspectRatioPreset(canvasRatio);

        double expectedHeight = 2D * (1D - (double) canvasRatio / 2.39D);

        check(Math.abs(clip.height.get() - expectedHeight) < 1e-3D, "Scope 2.39 preset computes horizontal letterbox height");
        check(Math.abs(clip.width.get() - 1.0D) < 1e-3D, "Scope 2.39 preset keeps width at 1.0");

        clip.aspectPreset.set(AspectRatioPreset.SHORTS_916.ordinal());
        clip.applyAspectRatioPreset(canvasRatio);

        double expectedWidth = (9D / 16D) / (double) canvasRatio;

        check(Math.abs(clip.height.get()) < 1e-3D, "Shorts 9:16 preset clears horizontal bar height");
        check(Math.abs(clip.width.get() - expectedWidth) < 1e-3D, "Shorts 9:16 preset computes pillarbox width");

        ClipContext<Clip, Position> context = dummyContext(0, 0F);

        clip.apply(context, new Position());

        List<LetterboxEffect> effects = LetterboxClip.getEffects(context);

        check(effects.size() == 1 && Math.abs(effects.get(0).width - (float) expectedWidth) < 1e-3F, "Pillarbox emits LetterboxEffect even when height is 0");

        clip.aspectPreset.set(AspectRatioPreset.CUSTOM.ordinal());
        clip.height.set(0.35D);
        clip.width.set(0.80D);
        clip.applyAspectRatioPreset(canvasRatio);
        check(Math.abs(clip.height.get() - 0.35D) < 1e-3D && Math.abs(clip.width.get() - 0.80D) < 1e-3D, "Custom preset leaves height/width untouched");

        MapType legacyData = new MapType();

        legacyData.putDouble("smoothness", 0.35D);
        legacyData.put("height", new ListType());

        LetterboxClip loaded = new LetterboxClip();

        loaded.fromData(legacyData);
        check(Math.abs(loaded.smoothness.get() - 0.35D) < 1e-4D, "LetterboxClip loads legacy root channels cleanly");
    }


    private static void testVignetteClip()
    {
        VignetteClip clip = new VignetteClip();

        check(clip.copy() instanceof VignetteClip, "VignetteClip.copy returns VignetteClip");
        check(clip.channels.length == 2, "VignetteClip declares 2 channels");
        clip.strength.insert(0F, 2D);
        clip.smoothness.insert(0F, 3D);
        clip.color.set(0xFF112233);

        ClipContext<Clip, Position> context = dummyContext(0, 0F);

        clip.apply(context, new Position());

        List<ColorEffect> effects = ColorClip.getEffects(context);

        check(effects.size() == 1 && effects.get(0).hasVignette, "VignetteClip emits ColorEffect with hasVignette");

        if (effects.size() == 1)
        {
            check(Math.abs(effects.get(0).vignetteStrength - 0.5F) < 1e-4F, "Vignette strength scales by 0.25");
            check(Math.abs(effects.get(0).vignetteSmoothness - 0.75F) < 1e-4F, "Vignette smoothness scales by 0.25");
            check(effects.get(0).vignetteColor == 0xFF112233, "Vignette preserves color");
        }
    }


    private static void testHalftoneClip()
    {
        HalftoneClip clip = new HalftoneClip();

        check(clip.copy() instanceof HalftoneClip, "HalftoneClip.copy returns HalftoneClip");
        check(clip.inkColor.get() == 0xFF000000, "Halftone defaults to opaque black ink");

        ClipContext<Clip, Position> context = dummyContext(0, 0F);

        clip.apply(context, new Position());

        List<HalftoneEffect> effects = HalftoneClip.getEffects(context);

        check(effects.size() == 1 && Math.abs(effects.get(0).cells - 130F) < 1e-4F, "Halftone uses default cells when keyframe channel empty");

        clip.cells.insert(0F, 200D);
        clip.angle.insert(0F, 30D);
        clip.mode.set(HalftoneEffect.MODE_COLOR);
        effects.clear();
        clip.apply(context, new Position());
        check(effects.size() == 1 && effects.get(0).mode == HalftoneEffect.MODE_COLOR && Math.abs(effects.get(0).cells - 200F) < 1e-4F, "Halftone keyframes override defaults");
    }

    @SuppressWarnings("unchecked")
    private static ClipContext<Clip, Position> dummyContext(int ticks, float transition)
    {
        ClipContext<Clip, Position> context = new ClipContext<Clip, Position>()
        {
            @Override
            public boolean apply(Clip clip, Position position)
            {
                return false;
            }
        };

        context.setup(ticks, ticks, transition);

        return context;
    }


    private static void check(boolean condition, String message)
    {
        checks += 1;

        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + message);
        }
    }
}
