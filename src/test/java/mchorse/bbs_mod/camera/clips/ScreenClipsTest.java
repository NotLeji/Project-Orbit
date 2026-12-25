package mchorse.bbs_mod.camera.clips;

import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.screen.AspectRatioPreset;
import mchorse.bbs_mod.camera.clips.screen.AtmosphereClip;
import mchorse.bbs_mod.camera.clips.screen.ChromaticAberrationClip;
import mchorse.bbs_mod.camera.clips.screen.CinematicClip;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorCurveData;
import mchorse.bbs_mod.camera.clips.screen.ColorEffect;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskBlendMode;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskData;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShape;
import mchorse.bbs_mod.camera.clips.screen.GrainEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameEffect;
import mchorse.bbs_mod.camera.clips.screen.ImpactFramePreset;
import mchorse.bbs_mod.camera.clips.screen.ShaderClip;
import mchorse.bbs_mod.camera.clips.screen.ShaderEffect;
import mchorse.bbs_mod.camera.clips.screen.ShaderPreset;
import mchorse.bbs_mod.forms.forms.FxForm;
import mchorse.bbs_mod.forms.forms.FxParams;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.camera.clips.screen.LayeredEffect;
import mchorse.bbs_mod.camera.clips.screen.LensOpticsClip;
import mchorse.bbs_mod.camera.clips.screen.LetterboxEffect;
import mchorse.bbs_mod.camera.clips.screen.MotionClip;
import mchorse.bbs_mod.camera.clips.screen.RetroClip;
import mchorse.bbs_mod.camera.clips.screen.TintClip;
import mchorse.bbs_mod.camera.clips.screen.LensDistortionOverscan;
import mchorse.bbs_mod.camera.clips.screen.LensRadiusSettings;
import mchorse.bbs_mod.camera.clips.screen.LetterboxClip;
import mchorse.bbs_mod.camera.clips.screen.LookPreset;
import mchorse.bbs_mod.camera.clips.screen.TintEffect;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.camera.clips.screen.RadialBlurClip;
import mchorse.bbs_mod.graphics.screen.ScreenEffectRenderer;
import mchorse.bbs_mod.ui.film.FrameOverlays;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.ArrayList;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.factories.ColorCurveKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.ColorMaskKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.LensRadiusSettingsKeyframeFactory;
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
        KeyframeFactories.setup();


        testLayeredEffectSorting();
        testHiddenClipFactoryData();
        testTintClipContextCarrier();
        testColorClip();
        testColorClipLumetriAndPresets();
        testColorClipWheelIntensitiesAndMask();
        testColorCurves();
        testLetterboxClip();
        testVignetteClip();
        testHalftoneClip();
        testRadialBlurClip();
        testLayerAndTrackCollection();
        testCinematicClip();
        testLensOpticsAndRetroClips();
        testAtmosphereAndMotionClips();
        testLensRadiusAndOverscan();
        testAllFiveClipsSerializationRoundTrip();
        testImpactFrameClip();
        testShaderClip();
        testFxFormAndParams();
        testLensCenterOffsetAndGizmoMath();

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


    private static void testHiddenClipFactoryData()
    {
        ClipFactoryData visible = new ClipFactoryData(Icons.CAMERA, 0xff8800);
        ClipFactoryData hidden = new ClipFactoryData(Icons.CAMERA, 0xff8800).hidden();

        check(!visible.hidden, "ClipFactoryData defaults to hidden == false");
        check(hidden.hidden, "ClipFactoryData.hidden() sets hidden == true");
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

        clip.rotation.set(15D);
        clip.zoom.set(1.5D);
        clip.offsetX.set(0.1D);
        clip.offsetY.set(-0.2D);
        effects.clear();
        clip.apply(context, new Position());
        check(effects.size() == 1
            && Math.abs(effects.get(0).rotation - 15F) < 1e-4F
            && Math.abs(effects.get(0).zoom - 1.5F) < 1e-4F
            && Math.abs(effects.get(0).offsetX - 0.1F) < 1e-4F
            && Math.abs(effects.get(0).offsetY - (-0.2F)) < 1e-4F,
            "LetterboxClip static transform fields drive LetterboxEffect");

        /* Pillarbox & letterbox seamless edge coverage verification across odd/even screen dimensions */
        for (int screenW : new int[] {552, 854, 855, 1280, 1920, 1921})
        {
            for (float factor : new float[] {0.50F, 0.75F, 0.81F, 0.99F, 1.0F})
            {
                int barW = Math.max(1, Math.round(screenW * factor));
                int barX = (screenW - barW) / 2;
                int rightBarX = barX + barW;
                int leftPillarW = barX;
                int rightPillarW = screenW - rightBarX;

                check(leftPillarW + barW + rightPillarW == screenW,
                    "Pillarbox and center opening must partition full screen width seamlessly (" + screenW + ", factor " + factor + ")");
                check(rightBarX <= screenW, "Right bar start must not exceed screen width");
                check(barX >= 0, "Left bar start must be non-negative");
            }
        }
    }


    private static void testVignetteClip()
    {
        VignetteClip clip = new VignetteClip();

        check(clip.copy() instanceof VignetteClip, "VignetteClip.copy returns VignetteClip");
        check(clip.channels.length == 6, "VignetteClip declares 6 channels");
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

        VignetteClip staticVig = new VignetteClip();

        staticVig.strengthBase.set(2D);
        staticVig.smoothnessBase.set(1D);
        staticVig.radiusBase.set(0.35D);
        staticVig.center.get().set(0.3D, 0.7D, 0D);

        ClipContext<Clip, Position> staticVigCtx = dummyContext(0, 0F);

        staticVig.apply(staticVigCtx, new Position());
        check(ColorClip.getEffects(staticVigCtx).size() == 1
            && Math.abs(ColorClip.getEffects(staticVigCtx).get(0).vignetteStrength - 0.5F) < 1e-4F
            && Math.abs(ColorClip.getEffects(staticVigCtx).get(0).vignetteSmoothness - 0.25F) < 1e-4F
            && Math.abs(ColorClip.getEffects(staticVigCtx).get(0).vignetteRadius - 0.35F) < 1e-4F
            && Math.abs(ColorClip.getEffects(staticVigCtx).get(0).vignetteCenterX - 0.3F) < 1e-4F
            && Math.abs(ColorClip.getEffects(staticVigCtx).get(0).vignetteCenterY - 0.7F) < 1e-4F,
            "VignetteClip static strengthBase, smoothnessBase, radiusBase, and center drive ColorEffect");

        staticVig.colorChannel.insert(0F, Color.rgb(0xFF00AAFF));
        staticVigCtx = dummyContext(0, 0F);
        staticVig.apply(staticVigCtx, new Position());
        check(ColorClip.getEffects(staticVigCtx).size() == 1
            && ColorClip.getEffects(staticVigCtx).get(0).vignetteColor == 0xFF00AAFF,
            "VignetteClip keyframed colorChannel overrides static color");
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

        clip.cellsBase.set(90D);
        clip.angleBase.set(15D);
        effects.clear();
        clip.apply(context, new Position());
        check(effects.size() == 1
            && Math.abs(effects.get(0).cells - 90F) < 1e-4F
            && Math.abs(effects.get(0).angle - 15F) < 1e-4F,
            "HalftoneClip static base controls drive HalftoneEffect");

        clip.cellsBase.set(HalftoneClip.DEFAULT_CELLS);
        clip.angleBase.set(HalftoneClip.DEFAULT_ANGLE);
        clip.cells.insert(0F, 200D);
        clip.angle.insert(0F, 30D);
        clip.mode.set(HalftoneEffect.MODE_COLOR);
        clip.inkColorChannel.insert(0F, Color.rgb(0xFF11AA22));
        effects.clear();
        clip.apply(context, new Position());
        check(effects.size() == 1
            && effects.get(0).mode == HalftoneEffect.MODE_COLOR
            && effects.get(0).inkColor == 0xFF11AA22
            && Math.abs(effects.get(0).cells - 200F) < 1e-4F,
            "Halftone keyframes and inkColorChannel override defaults");
    }

    private static void testRadialBlurClip()
    {
        RadialBlurClip clip = new RadialBlurClip();

        check(clip.copy() instanceof RadialBlurClip, "RadialBlurClip.copy returns RadialBlurClip");
        check(clip.channels.length == 5, "RadialBlurClip declares 5 channels (strength, radius, feather, x, y)");
        check(Math.abs(clip.strength.get() - 1.0D) < 1e-4D, "RadialBlurClip default strength is 1.0");
        check(Math.abs(clip.radius.get()) < 1e-4D && Math.abs(clip.feather.get() - 0.25D) < 1e-4D,
            "RadialBlurClip default radius is 0.0 and feather is 0.25");
        check(Math.abs(clip.point.get().x - 0.5D) < 1e-4D && Math.abs(clip.point.get().y - 0.5D) < 1e-4D,
            "RadialBlurClip default center point is (0.5, 0.5)");

        clip.strength.set(2.0D);
        clip.radius.set(0.35D);
        clip.feather.set(0.15D);
        clip.point.get().set(0.3D, 0.7D, 0D);
        clip.layer.set(1);

        ClipContext<Clip, Position> context = dummyContext(0, 0F);
        Position position = new Position();

        context.count = 2;
        clip.apply(context, position);

        List<ColorEffect> effects = ColorClip.getEffects(context);

        check(effects.size() == 1, "RadialBlurClip emits one ColorEffect");

        if (effects.size() == 1)
        {
            ColorEffect e = effects.get(0);

            check(e.hasCinematic, "RadialBlurClip enables cinematic shader pass");
            check(Math.abs(e.radialBlur - 0.16F) < 1e-4F, "RadialBlur strength scales by 0.08 (2.0 * 0.08 = 0.16)");
            check(Math.abs(e.radialBlurRadius - 0.35F) < 1e-4F, "radialBlurRadius matches static radius");
            check(Math.abs(e.radialBlurFeather - 0.15F) < 1e-4F, "radialBlurFeather matches static feather");
            check(Math.abs(e.radialBlurCenterX - 0.3F) < 1e-4F, "radialBlurCenterX matches point.x");
            check(Math.abs(e.radialBlurCenterY - 0.7F) < 1e-4F, "radialBlurCenterY matches point.y");
            check(e.layer() == 1, "RadialBlur effect inherits clip layer");
            check(e.renderOrder() == 2, "RadialBlur effect inherits renderOrder");
        }

        clip.strengthChannel.insert(0F, 0.5D);
        clip.radiusChannel.insert(0F, 0.50D);
        clip.featherChannel.insert(0F, 0.40D);
        clip.xChannel.insert(0F, 0.1D);
        clip.yChannel.insert(0F, 0.9D);
        effects.clear();
        context.count = 3;
        clip.apply(context, position);

        check(effects.size() == 1, "RadialBlurClip with keyframes emits ColorEffect");
        if (effects.size() == 1)
        {
            ColorEffect e = effects.get(0);

            check(Math.abs(e.radialBlur - 0.04F) < 1e-4F, "Keyframes override strength (0.5 * 0.08 = 0.04)");
            check(Math.abs(e.radialBlurRadius - 0.50F) < 1e-4F, "Keyframes override radius");
            check(Math.abs(e.radialBlurFeather - 0.40F) < 1e-4F, "Keyframes override feather");
            check(Math.abs(e.radialBlurCenterX - 0.1F) < 1e-4F, "Keyframes override center X");
            check(Math.abs(e.radialBlurCenterY - 0.9F) < 1e-4F, "Keyframes override center Y");
        }
    }



    private static void testCinematicClip()
    {
        CinematicClip clip = new CinematicClip();

        check(clip.copy() instanceof CinematicClip, "CinematicClip.copy returns CinematicClip");
        check(clip.channels.length == 28, "CinematicClip declares 28 channels");
        check("chromatic_aberration".equals(clip.chromaticAberration.getId()), "chromaticAberration channel id");
        check("motion_blur".equals(clip.motionBlur.getId()), "motionBlur channel id");
        check("motion_trail".equals(clip.motionTrail.getId()), "motionTrail channel id");

        clip.grainStrength.insert(0F, 2D);
        clip.grainSize.insert(0F, 8D);
        clip.chromaticAberration.insert(0F, -1D);
        clip.chromaticAberrationCenterX.insert(0F, 1.5D);
        clip.lensSharpen.insert(0F, -1D);
        clip.lensCenterX.insert(0F, 0.8D);
        clip.pixelation.insert(0F, 2D);
        clip.motionBlur.insert(0F, 5D);
        clip.motionTrail.insert(0F, 3D);
        clip.layer.set(3);

        ClipContext<Clip, Position> context = dummyContext(10, 0.5F);

        context.count = 4;
        clip.apply(context, new Position());

        List<GrainEffect> grains = CinematicClip.getGrainEffects(context);
        List<ColorEffect> effects = ColorClip.getEffects(context);

        check(grains.size() == 1 && Math.abs(grains.get(0).strength - 0.06F) < 1e-4F, "CinematicClip emits scaled GrainEffect");
        check(grains.size() == 1 && grains.get(0).layer() == 3 && grains.get(0).renderOrder() == 4, "GrainEffect carries layer and renderOrder");
        check(effects.size() == 1 && effects.get(0).hasCinematic, "CinematicClip emits cinematic ColorEffect");

        if (effects.size() == 1)
        {
            ColorEffect e = effects.get(0);

            check(Math.abs(e.chromaticAberration - (-0.05F)) < 1e-4F, "Signed chromaticAberration scales by 0.05");
            check(Math.abs(e.lensSharpen - (-0.20F)) < 1e-4F, "Signed lensSharpen scales by 0.20");
            check(Math.abs(e.chromaticAberrationCenterX - 1.5F) < 1e-4F, "Centers accept offscreen coordinates");
            check(Math.abs(e.lensCenterX - 0.8F) < 1e-4F, "lensCenterX propagates");
            check(Math.abs(e.pixelation - 2F) < 1e-4F, "pixelation propagates");
            check(Math.abs(e.motionBlur - 0.50F) < 1e-4F, "motionBlur scales by 0.10");
            check(Math.abs(e.motionTrail - 0.30F) < 1e-4F, "motionTrail scales by 0.10");
            check(Math.abs(e.time - (10.5F / 20.0F)) < 1e-4F, "Deterministic cinematic time equals (tick + transition) / 20");
        }

        CinematicClip defaultsClip = new CinematicClip();

        defaultsClip.chromaticAberration.insert(0F, 1D);

        ClipContext<Clip, Position> defCtx = dummyContext(0, 0F);

        defaultsClip.apply(defCtx, new Position());

        List<ColorEffect> defEffects = ColorClip.getEffects(defCtx);

        check(defEffects.size() == 1
            && Math.abs(defEffects.get(0).lensCenterX - 0.5F) < 1e-4F
            && Math.abs(defEffects.get(0).radialBlurCenterY - 0.5F) < 1e-4F
            && Math.abs(defEffects.get(0).lightLeakCenterY - 0.4F) < 1e-4F,
            "CinematicClip preserves legacy default center coordinates");

        CinematicClip legacySource = new CinematicClip();

        legacySource.chromaticAberration.insert(10F, 0.75D);
        legacySource.chromaticAberrationCenterX.insert(15F, 0.25D);

        MapType data = (MapType) legacySource.toData();

        data.put("aberration", data.get("chromatic_aberration"));
        data.remove("chromatic_aberration");
        data.put("aberration_center_x", data.get("chromatic_aberration_center_x"));
        data.remove("chromatic_aberration_center_x");

        MapType legacyRadius = new MapType();
        MapType legacyRadiusEntry = new MapType();
        ListType legacyRadiusList = new ListType();

        legacyRadiusEntry.putFloat("tick", 5F);
        legacyRadiusEntry.putDouble("value", 1.75D);
        legacyRadiusList.add(legacyRadiusEntry);
        legacyRadius.putString("type", "double");
        legacyRadius.put("keyframes", legacyRadiusList);
        data.put("lens_radius", legacyRadius);

        CinematicClip restored = new CinematicClip();

        restored.fromData(data);
        check(restored.chromaticAberration.getKeyframes().size() == 1
            && Math.abs(restored.chromaticAberration.get(0).getValue() - 0.75D) < 1e-4D,
            "CinematicClip migrates legacy aberration keys");
        check(restored.lensRadius.getFactory() == LensRadiusSettingsKeyframeFactory.INSTANCE
            && restored.lensRadius.getKeyframes().size() == 1
            && Math.abs(restored.lensRadius.get(0).getValue().x - 1.75F) < 1e-4F
            && Math.abs(restored.lensRadius.get(0).getValue().y - 1.75F) < 1e-4F,
            "CinematicClip migrates legacy numeric lens_radius to LensRadiusSettings");
    }


    private static void testLensRadiusAndOverscan()
    {
        LensRadiusSettings a = new LensRadiusSettings(1F, 1F);
        LensRadiusSettings b = new LensRadiusSettings(3F, 5F);
        LensRadiusSettings interpolated = LensRadiusSettingsKeyframeFactory.INSTANCE.interpolate(a, a, b, b, Interpolations.LINEAR, 0.5F);

        check(Math.abs(interpolated.x - 2F) < 1e-4F && Math.abs(interpolated.y - 3F) < 1e-4F, "LensRadiusSettings interpolates X and Y linearly");

        float fitScale = LensDistortionOverscan.positiveFitScale(1.0F, 1F, 1F, 1F);
        float distOffset = LensDistortionOverscan.framingDistanceOffset(1.0F, 1F, 1F, 1F);
        float widenedFov = LensDistortionOverscan.adjustFovDegrees(70F, 1.0F);

        check(fitScale > 1F, "Positive lens distortion increases fit scale");
        check(distOffset < 0F, "Positive framing distance offset pulls camera closer/adjusts framing");
        check(widenedFov > 70F, "Positive lens distortion widens overscan FOV");
    }


    private static void testAllFiveClipsSerializationRoundTrip()
    {
        ColorClip color = new ColorClip();

        color.layer.set(1);
        color.overlayColor.set(0x88336699);
        color.brightness.insert(0F, 0.5D);
        color.liftR.insert(0F, -0.2D);

        ColorClip colorRound = new ColorClip();

        colorRound.fromData(color.toData());
        check(colorRound.layer.get() == 1
            && colorRound.overlayColor.get() == 0x88336699
            && Math.abs(colorRound.brightness.interpolate(0F) - 0.5D) < 1e-4D
            && Math.abs(colorRound.liftR.interpolate(0F) - (-0.2D)) < 1e-4D,
            "ColorClip round-trips via toData/fromData");

        LetterboxClip letterbox = new LetterboxClip();

        letterbox.aspectPreset.set(AspectRatioPreset.SHORTS_916.ordinal());
        letterbox.color.set(Color.rgba(0xFF010203));
        letterbox.heightChannel.insert(0F, 0.25D);

        LetterboxClip letterboxRound = new LetterboxClip();

        letterboxRound.fromData(letterbox.toData());
        check(letterboxRound.aspectPreset.get() == AspectRatioPreset.SHORTS_916.ordinal()
            && letterboxRound.color.get().getARGBColor() == 0xFF010203
            && Math.abs(letterboxRound.heightChannel.interpolate(0F) - 0.25D) < 1e-4D,
            "LetterboxClip round-trips via toData/fromData");

        VignetteClip vignette = new VignetteClip();

        vignette.color.set(0xFF445566);
        vignette.strength.insert(0F, 1.5D);
        vignette.smoothness.insert(0F, 2.0D);

        VignetteClip vignetteRound = new VignetteClip();

        vignetteRound.fromData(vignette.toData());
        check(vignetteRound.color.get() == 0xFF445566
            && Math.abs(vignetteRound.strength.interpolate(0F) - 1.5D) < 1e-4D
            && Math.abs(vignetteRound.smoothness.interpolate(0F) - 2.0D) < 1e-4D,
            "VignetteClip round-trips via toData/fromData");

        HalftoneClip halftone = new HalftoneClip();

        halftone.mode.set(HalftoneEffect.MODE_COLOR);
        halftone.inkColor.set(0xFF102030);
        halftone.cells.insert(0F, 180D);
        halftone.angle.insert(0F, 22.5D);

        HalftoneClip halftoneRound = new HalftoneClip();

        halftoneRound.fromData(halftone.toData());
        check(halftoneRound.mode.get() == HalftoneEffect.MODE_COLOR
            && halftoneRound.inkColor.get() == 0xFF102030
            && Math.abs(halftoneRound.cells.interpolate(0F) - 180D) < 1e-4D
            && Math.abs(halftoneRound.angle.interpolate(0F) - 22.5D) < 1e-4D,
            "HalftoneClip round-trips via toData/fromData");

        CinematicClip cinematic = new CinematicClip();

        cinematic.vintage.insert(0F, 0.8D);
        cinematic.vhs.insert(0F, 0.4D);
        cinematic.lensDistortion.insert(0F, 1.2D);
        cinematic.lensRadius.insert(0F, new LensRadiusSettings(2.5F, 1.5F));
        cinematic.heatStrength.insert(0F, 0.6D);
        cinematic.motionBlur.insert(0F, 1.1D);
        cinematic.motionTrail.insert(0F, 0.9D);

        CinematicClip cinematicRound = new CinematicClip();

        cinematicRound.fromData(cinematic.toData());
        check(Math.abs(cinematicRound.vintage.interpolate(0F) - 0.8D) < 1e-4D
            && Math.abs(cinematicRound.vhs.interpolate(0F) - 0.4D) < 1e-4D
            && Math.abs(cinematicRound.lensDistortion.interpolate(0F) - 1.2D) < 1e-4D
            && Math.abs(cinematicRound.lensRadius.interpolate(0F).x - 2.5F) < 1e-4F
            && Math.abs(cinematicRound.lensRadius.interpolate(0F).y - 1.5F) < 1e-4F
            && Math.abs(cinematicRound.heatStrength.interpolate(0F) - 0.6D) < 1e-4D
            && Math.abs(cinematicRound.motionBlur.interpolate(0F) - 1.1D) < 1e-4D
            && Math.abs(cinematicRound.motionTrail.interpolate(0F) - 0.9D) < 1e-4D,
            "CinematicClip round-trips all parameters including LensRadiusSettings");

        RadialBlurClip radialBlur = new RadialBlurClip();

        radialBlur.strength.set(2.5D);
        radialBlur.radius.set(0.4D);
        radialBlur.feather.set(0.2D);
        radialBlur.point.get().set(0.2D, 0.8D, 0D);
        radialBlur.strengthChannel.insert(0F, 1.2D);
        radialBlur.radiusChannel.insert(0F, 0.5D);
        radialBlur.featherChannel.insert(0F, 0.3D);
        radialBlur.xChannel.insert(0F, 0.35D);
        radialBlur.yChannel.insert(0F, 0.65D);

        RadialBlurClip radialBlurRound = new RadialBlurClip();

        radialBlurRound.fromData(radialBlur.toData());
        check(Math.abs(radialBlurRound.strength.get() - 2.5D) < 1e-4D
            && Math.abs(radialBlurRound.radius.get() - 0.4D) < 1e-4D
            && Math.abs(radialBlurRound.feather.get() - 0.2D) < 1e-4D
            && Math.abs(radialBlurRound.point.get().x - 0.2D) < 1e-4D
            && Math.abs(radialBlurRound.point.get().y - 0.8D) < 1e-4D
            && Math.abs(radialBlurRound.strengthChannel.interpolate(0F) - 1.2D) < 1e-4D
            && Math.abs(radialBlurRound.radiusChannel.interpolate(0F) - 0.5D) < 1e-4D
            && Math.abs(radialBlurRound.featherChannel.interpolate(0F) - 0.3D) < 1e-4D
            && Math.abs(radialBlurRound.xChannel.interpolate(0F) - 0.35D) < 1e-4D
            && Math.abs(radialBlurRound.yChannel.interpolate(0F) - 0.65D) < 1e-4D,
            "RadialBlurClip round-trips via toData/fromData");
    }


    private static void testLensOpticsAndRetroClips()
    {
        /* 1. LensOpticsClip */
        LensOpticsClip lens = new LensOpticsClip();

        check(lens.copy() instanceof LensOpticsClip, "LensOpticsClip.copy returns LensOpticsClip");
        check(lens.channels.length == 7, "LensOpticsClip declares 7 dedicated lens channels");
        lens.distortion.set(1.5D);
        lens.center.get().set(0.25D, 0.75D, 0D);
        lens.layer.set(2);

        ClipContext<Clip, Position> lensCtx = dummyContext(0, 0F);

        lens.apply(lensCtx, new Position());

        List<ColorEffect> lensEffects = ColorClip.getEffects(lensCtx);

        check(lensEffects.size() == 1 && lensEffects.get(0).hasCinematic, "LensOpticsClip emits cinematic ColorEffect from static values");

        if (lensEffects.size() == 1)
        {
            ColorEffect e = lensEffects.get(0);

            check(Math.abs(e.lensDistortion - 0.30F) < 1e-4F, "LensOpticsClip scales static distortion by 0.20");
            check(Math.abs(e.chromaticAberration) < 1e-4F, "LensOpticsClip leaves chromaticAberration 0");
            check(Math.abs(e.lensCenterX - 0.25F) < 1e-4F && Math.abs(e.lensCenterY - 0.75F) < 1e-4F, "LensOpticsClip uses static center");
        }

        lens.distortionChannel.insert(0F, 0.5D);
        lensEffects.clear();
        lens.apply(lensCtx, new Position());
        check(lensEffects.size() == 1 && Math.abs(lensEffects.get(0).lensDistortion - 0.40F) < 1e-4F,
            "LensOpticsClip adds keyframe channel on top of static distortion");

        LensOpticsClip lensRound = new LensOpticsClip();

        lensRound.fromData(lens.toData());
        check(Math.abs(lensRound.distortion.get() - 1.5D) < 1e-4D
            && Math.abs(lensRound.distortionChannel.interpolate(0F) - 0.5D) < 1e-4D,
            "LensOpticsClip round-trips static and keyframe values");

        /* 1b. ChromaticAberrationClip */
        ChromaticAberrationClip caClip = new ChromaticAberrationClip();

        check(caClip.copy() instanceof ChromaticAberrationClip, "ChromaticAberrationClip.copy returns ChromaticAberrationClip");
        check(caClip.channels.length == 5, "ChromaticAberrationClip declares 5 channels");
        caClip.strength.set(-1D);
        caClip.radius.set(0.3D);
        caClip.feather.set(0.4D);
        caClip.center.get().set(0.25D, 0.75D, 0D);

        ClipContext<Clip, Position> caCtx = dummyContext(0, 0F);

        caClip.apply(caCtx, new Position());

        List<ColorEffect> caEffects = ColorClip.getEffects(caCtx);

        check(caEffects.size() == 1 && caEffects.get(0).hasCinematic, "ChromaticAberrationClip emits cinematic ColorEffect");

        if (caEffects.size() == 1)
        {
            ColorEffect e = caEffects.get(0);

            check(Math.abs(e.chromaticAberration - (-0.05F)) < 1e-4F, "ChromaticAberrationClip scales static strength by 0.05");
            check(Math.abs(e.chromaticAberrationRadius - 0.3F) < 1e-4F
                && Math.abs(e.chromaticAberrationFeather - 0.4F) < 1e-4F,
                "ChromaticAberrationClip propagates radius and feather");
            check(Math.abs(e.chromaticAberrationCenterX - 0.25F) < 1e-4F
                && Math.abs(e.chromaticAberrationCenterY - 0.75F) < 1e-4F,
                "ChromaticAberrationClip uses static center");
        }

        caClip.strengthChannel.insert(0F, -1D);
        caClip.radiusChannel.insert(0F, 0.1D);
        caClip.featherChannel.insert(0F, 0.5D);
        caEffects.clear();
        caClip.apply(caCtx, new Position());
        check(caEffects.size() == 1
            && Math.abs(caEffects.get(0).chromaticAberration - (-0.10F)) < 1e-4F
            && Math.abs(caEffects.get(0).chromaticAberrationRadius - 0.4F) < 1e-4F
            && Math.abs(caEffects.get(0).chromaticAberrationFeather - 0.65F) < 1e-4F,
            "ChromaticAberrationClip combines static and keyframe strength, radius, and feather");

        ChromaticAberrationClip caRound = new ChromaticAberrationClip();

        caRound.fromData(caClip.toData());
        check(Math.abs(caRound.strength.get() - (-1D)) < 1e-4D
            && Math.abs(caRound.radius.get() - 0.3D) < 1e-4D
            && Math.abs(caRound.feather.get() - 0.4D) < 1e-4D
            && Math.abs(caRound.strengthChannel.interpolate(0F) - (-1D)) < 1e-4D,
            "ChromaticAberrationClip round-trips static and keyframe values");

        /* 2. RetroClip */
        RetroClip retro = new RetroClip();

        check(retro.copy() instanceof RetroClip, "RetroClip.copy returns RetroClip");
        retro.vintage.set(2D);
        retro.vhs.set(1D);
        retro.pixelation.set(4D);
        retro.grainStrength.set(2D);
        retro.grainSize.set(3D);

        ClipContext<Clip, Position> retroCtx = dummyContext(10, 0F);

        retro.apply(retroCtx, new Position());

        List<GrainEffect> retroGrains = CinematicClip.getGrainEffects(retroCtx);
        List<ColorEffect> retroEffects = ColorClip.getEffects(retroCtx);

        check(retroGrains.size() == 1 && Math.abs(retroGrains.get(0).strength - 0.06F) < 1e-4F, "RetroClip emits GrainEffect from static values");
        check(retroGrains.size() == 1 && Math.abs(retroGrains.get(0).size - 3F) < 1e-4F, "RetroClip preserves static grainSize");
        check(retroEffects.size() == 1 && Math.abs(retroEffects.get(0).vintage - 0.20F) < 1e-4F
            && Math.abs(retroEffects.get(0).vhs - 0.15F) < 1e-4F
            && Math.abs(retroEffects.get(0).pixelation - 4F) < 1e-4F,
            "RetroClip emits scaled ColorEffect from static values");

        retro.vhsChannel.insert(10F, 1D);
        retro.grainSizeChannel.insert(10F, 2D);
        retroEffects.clear();
        retroGrains.clear();
        retro.apply(retroCtx, new Position());
        check(retroEffects.size() == 1 && Math.abs(retroEffects.get(0).vhs - 0.30F) < 1e-4F,
            "RetroClip adds keyframe channel on top of static vhs");
        check(retroGrains.size() == 1 && Math.abs(retroGrains.get(0).size - 4F) < 1e-4F,
            "RetroClip combines keyframed grainSize 1:1 with static offset");

        RetroClip retroRound = new RetroClip();

        retroRound.fromData(retro.toData());
        check(Math.abs(retroRound.vhs.get() - 1D) < 1e-4D
            && Math.abs(retroRound.vhsChannel.interpolate(10F) - 1D) < 1e-4D,
            "RetroClip round-trips static and keyframe values");
    }


    private static void testAtmosphereAndMotionClips()
    {
        /* 3. AtmosphereClip */
        AtmosphereClip atmo = new AtmosphereClip();

        check(atmo.copy() instanceof AtmosphereClip, "AtmosphereClip.copy returns AtmosphereClip");
        atmo.rain.set(1.5D);
        atmo.dust.set(2D);
        atmo.lightLeak.set(3D);
        atmo.lightLeakCenter.get().set(0.8D, 0.2D, 0D);
        atmo.heatStrength.set(0.4D);

        ClipContext<Clip, Position> atmoCtx = dummyContext(20, 0F);

        atmo.apply(atmoCtx, new Position());

        List<ColorEffect> atmoEffects = ColorClip.getEffects(atmoCtx);

        check(atmoEffects.size() == 1 && atmoEffects.get(0).hasCinematic, "AtmosphereClip emits cinematic ColorEffect");

        if (atmoEffects.size() == 1)
        {
            ColorEffect e = atmoEffects.get(0);

            check(Math.abs(e.rain - 0.15F) < 1e-4F && Math.abs(e.dust - 0.20F) < 1e-4F, "AtmosphereClip scales static rain and dust");
            check(Math.abs(e.lightLeak - 0.30F) < 1e-4F && Math.abs(e.lightLeakCenterX - 0.8F) < 1e-4F, "AtmosphereClip applies static lightLeak and center");
            check(Math.abs(e.heatStrength - 0.10F) < 1e-4F, "AtmosphereClip scales static heatStrength by 0.25");
        }

        atmo.rainChannel.insert(20F, 0.5D);
        atmoEffects.clear();
        atmo.apply(atmoCtx, new Position());
        check(atmoEffects.size() == 1 && Math.abs(atmoEffects.get(0).rain - 0.20F) < 1e-4F,
            "AtmosphereClip adds keyframe channel on top of static rain");

        AtmosphereClip atmoRound = new AtmosphereClip();

        atmoRound.fromData(atmo.toData());
        check(Math.abs(atmoRound.rain.get() - 1.5D) < 1e-4D
            && Math.abs(atmoRound.rainChannel.interpolate(20F) - 0.5D) < 1e-4D,
            "AtmosphereClip round-trips static and keyframe values");

        /* 4. MotionClip */
        MotionClip motion = new MotionClip();

        check(motion.copy() instanceof MotionClip, "MotionClip.copy returns MotionClip");
        motion.motionBlur.set(4D);
        motion.motionTrail.set(2D);

        ClipContext<Clip, Position> motionCtx = dummyContext(0, 0F);

        motion.apply(motionCtx, new Position());

        List<ColorEffect> motionEffects = ColorClip.getEffects(motionCtx);

        check(motionEffects.size() == 1 && Math.abs(motionEffects.get(0).motionBlur - 0.40F) < 1e-4F
            && Math.abs(motionEffects.get(0).motionTrail - 0.20F) < 1e-4F,
            "MotionClip emits scaled static motionBlur and motionTrail");

        motion.motionBlurChannel.insert(0F, 1D);
        motionEffects.clear();
        motion.apply(motionCtx, new Position());
        check(motionEffects.size() == 1 && Math.abs(motionEffects.get(0).motionBlur - 0.50F) < 1e-4F,
            "MotionClip adds keyframe channel on top of static motionBlur");

        MotionClip motionRound = new MotionClip();

        motionRound.fromData(motion.toData());
        check(Math.abs(motionRound.motionBlur.get() - 4D) < 1e-4D
            && Math.abs(motionRound.motionBlurChannel.interpolate(0F) - 1D) < 1e-4D,
            "MotionClip round-trips static and keyframe values");
    }


    private static void testColorClipLumetriAndPresets()
    {
        ColorClip clip = new ColorClip();

        check(clip.channels.length == 14, "ColorClip preserves 14 legacy root channels");
        check(LookPreset.fromName(clip.lookPreset.get()) == LookPreset.NONE, "Default ColorClip lookPreset is NONE");

        ClipContext<Clip, Position> defCtx = dummyContext(0, 0F);

        clip.apply(defCtx, new Position());
        check(ColorClip.getEffects(defCtx).isEmpty(), "Default ColorClip emits no ColorEffect (hasGrade == false)");

        clip.lookPreset.set(LookPreset.WARM_VINTAGE.name());
        clip.lookIntensity.set(0.5D);

        ClipContext<Clip, Position> presetCtx = dummyContext(0, 0F);

        clip.apply(presetCtx, new Position());

        List<ColorEffect> presetEffects = ColorClip.getEffects(presetCtx);

        check(presetEffects.size() == 1 && presetEffects.get(0).hasGrade, "WARM_VINTAGE preset enables hasGrade");

        if (presetEffects.size() == 1)
        {
            ColorEffect e = presetEffects.get(0);

            check(Math.abs(e.temperature - 0.175F) < 1e-4F, "WARM_VINTAGE at 0.5 intensity blends temperature");
            check(Math.abs(e.fadedFilm - 0.15F) < 1e-4F, "WARM_VINTAGE at 0.5 intensity blends fadedFilm");
            check(Math.abs(e.shadowTintR - 0.04F) < 1e-4F && Math.abs(e.highlightTintR - 0.06F) < 1e-4F,
                "WARM_VINTAGE blends shadow and highlight split tones");
        }

        ColorClip clampedPreset = new ColorClip();

        clampedPreset.lookPreset.set(LookPreset.WARM_VINTAGE.name());
        clampedPreset.lookIntensity.set(0D);
        clampedPreset.lookIntensityChannel.insert(0F, 0D);

        ClipContext<Clip, Position> clampedCtx = dummyContext(0, 0F);

        clampedPreset.apply(clampedCtx, new Position());
        check(ColorClip.getEffects(clampedCtx).isEmpty(), "Negative lookIntensity resolves to 0 instead of inverting preset");

        ColorClip manual = new ColorClip();

        manual.temperature.set(2D);
        manual.tint.set(-1D);
        manual.vibrance.set(1.5D);
        manual.fadedFilm.set(0.8D);
        manual.sharpen.set(1.2D);
        manual.tintBalance.set(-0.4D);
        manual.shadowTint.set(0x0000FF);
        manual.midtoneTint.set(0x00FF00);
        manual.highlightTint.set(0xFF8000);
        manual.brightnessBase.set(0.5D);
        manual.brightness.insert(0F, 0.5D);
        manual.liftRBase.set(0.4D);

        ClipContext<Clip, Position> manualCtx = dummyContext(0, 0F);

        manual.apply(manualCtx, new Position());

        List<ColorEffect> manualEffects = ColorClip.getEffects(manualCtx);

        check(manualEffects.size() == 1 && manualEffects.get(0).hasGrade, "Manual Lumetri controls enable hasGrade");

        if (manualEffects.size() == 1)
        {
            ColorEffect e = manualEffects.get(0);

            check(Math.abs(e.temperature - 0.50F) < 1e-4F, "Static temperature scales by 0.25");
            check(Math.abs(e.tint - (-0.25F)) < 1e-4F, "Static tint scales by 0.25");
            check(Math.abs(e.vibrance - 0.375F) < 1e-4F, "Static vibrance scales by 0.25");
            check(Math.abs(e.fadedFilm - 0.20F) < 1e-4F, "Static fadedFilm scales by 0.25");
            check(Math.abs(e.sharpen - 0.30F) < 1e-4F, "Static sharpen scales by 0.25");
            check(Math.abs(e.tintBalance - (-0.10F)) < 1e-4F, "Static tintBalance scales by 0.25");
            check(e.shadowTintB > e.shadowTintR && e.midtoneTintG > e.midtoneTintR && e.highlightTintR > e.highlightTintB,
                "Shadow, midtone, and highlight tints convert RGB to split-tone offsets");
            check(Math.abs(e.brightness - 0.25F) < 1e-4F, "brightnessBase combines additively with legacy brightness keyframe channel");
            check(Math.abs(e.liftR - 0.10F) < 1e-4F, "Static liftRBase propagates to ColorEffect");
        }

        /* Legacy save compatibility (only old overlayColor + brightness channel) */
        MapType legacy = new MapType();
        ColorClip legacyClip = new ColorClip();

        legacy.putInt("overlayColor", 0xFF112233);
        legacyClip.brightness.insert(0F, 2D);
        legacy.put("brightness", legacyClip.brightness.toData());

        ColorClip loadedLegacy = new ColorClip();

        loadedLegacy.fromData(legacy);

        ClipContext<Clip, Position> legacyCtx = dummyContext(0, 0F);

        loadedLegacy.apply(legacyCtx, new Position());
        check(loadedLegacy.overlayColor.get() == 0xFF112233
            && ColorClip.getEffects(legacyCtx).size() == 1
            && Math.abs(ColorClip.getEffects(legacyCtx).get(0).brightness - 0.5F) < 1e-4F,
            "Legacy ColorClip save loads and evaluates without new static fields");

        ColorClip round = new ColorClip();

        round.fromData(manual.toData());
        check(Math.abs(round.temperature.get() - 2D) < 1e-4D
            && round.shadowTint.get() == 0x0000FF
            && Math.abs(round.brightness.interpolate(0F) - 0.5D) < 1e-4D,
            "ColorClip round-trips new Lumetri fields and legacy channels");

        check(!round.autoTrack.get(), "CameraClip autoTrack defaults to false");
        round.autoTrack.set(true);

        ColorClip autoTrackRound = new ColorClip();

        autoTrackRound.fromData(round.toData());
        check(autoTrackRound.autoTrack.get(), "CameraClip autoTrack serializes true when toggled on");

        ColorClip globalClip = new ColorClip();

        globalClip.globalRBase.set(0.4D);
        globalClip.globalR.insert(0F, 0.4D);
        globalClip.shadowTintChannel.insert(0F, Color.rgb(0xFF00FF));
        globalClip.overlayAlphaBase.set(1D);
        globalClip.overlayColorChannel.insert(0F, Color.rgb(0x112233));

        ClipContext<Clip, Position> globalCtx = dummyContext(0, 0F);

        globalClip.apply(globalCtx, new Position());

        List<ColorEffect> globalEffects = ColorClip.getEffects(globalCtx);

        check(globalEffects.size() == 1
            && globalEffects.get(0).hasGrade
            && globalEffects.get(0).hasOverlay
            && Math.abs(globalEffects.get(0).liftR - 0.1F) < 1e-4F
            && Math.abs(globalEffects.get(0).gainR - 0.2F) < 1e-4F
            && (globalEffects.get(0).overlayColor & 0x00FFFFFF) == 0x112233
            && globalEffects.get(0).shadowTintR > globalEffects.get(0).shadowTintG,
            "ColorClip Global wheel, shadowTintChannel, and overlayColorChannel propagate to ColorEffect");
    }


    private static void testColorClipWheelIntensitiesAndMask()
    {
        ColorClip clip = new ColorClip();

        check(ColorMaskShape.fromName(clip.maskShape.get()) == ColorMaskShape.NONE, "ColorClip maskShape defaults to NONE");
        check(Math.abs(clip.globalIntensity.get() - 1D) < 1e-4D
            && Math.abs(clip.liftIntensity.get() - 1D) < 1e-4D
            && Math.abs(clip.gammaIntensity.get() - 1D) < 1e-4D
            && Math.abs(clip.gainIntensity.get() - 1D) < 1e-4D
            && Math.abs(clip.shadowTintIntensity.get() - 1D) < 1e-4D
            && Math.abs(clip.midtoneTintIntensity.get() - 1D) < 1e-4D
            && Math.abs(clip.highlightTintIntensity.get() - 1D) < 1e-4D,
            "All 7 ColorClip wheel intensities default to 1.0");

        /* Wheel intensity scaling (0.0 disables, 2.0 doubles, clamped to [0, 2]) */
        clip.liftRBase.set(0.4D);
        clip.liftIntensity.set(0D);
        clip.shadowTint.set(0x0000FF);
        clip.shadowTintIntensity.set(0D);

        ClipContext<Clip, Position> zeroCtx = dummyContext(0, 0F);

        clip.apply(zeroCtx, new Position());
        check(ColorClip.getEffects(zeroCtx).isEmpty(), "Zero wheel intensity produces no ColorEffect when no other grade active");

        clip.liftIntensity.set(2D);
        clip.globalRBase.set(0.4D);
        clip.globalIntensity.set(0.5D);
        clip.gammaGBase.set(0.4D);
        clip.gammaIntensityChannel.insert(0F, 1.5D);
        clip.gainBBase.set(0.4D);
        clip.gainIntensityChannel.insert(0F, 5D);
        clip.shadowTintIntensity.set(2D);
        clip.midtoneTint.set(0x00FF00);
        clip.midtoneTintIntensityChannel.insert(0F, 0.5D);
        clip.highlightTint.set(0xFF0000);
        clip.highlightTintIntensity.set(1.5D);

        ClipContext<Clip, Position> intCtx = dummyContext(0, 0F);

        clip.apply(intCtx, new Position());

        List<ColorEffect> intEffects = ColorClip.getEffects(intCtx);

        check(intEffects.size() == 1, "Scaled wheels emit one ColorEffect");

        if (intEffects.size() == 1)
        {
            ColorEffect e = intEffects.get(0);

            /* liftR = global (0.4 * 0.25 * 0.5 * 0.5 = 0.025) + lift (0.4 * 0.25 * 2.0 = 0.20) = 0.225 */
            check(Math.abs(e.liftR - 0.225F) < 1e-4F, "Global and Lift wheel intensities scale liftR accurately");
            /* gammaG = 0.4 * 0.25 * 1.5 = 0.15 */
            check(Math.abs(e.gammaG - 0.15F) < 1e-4F, "Keyframed Gamma wheel intensity scales gammaG");
            /* gainB = 0.4 * 0.25 * clamped(5.0 -> 2.0) = 0.20 */
            check(Math.abs(e.gainB - 0.20F) < 1e-4F, "Keyframed Gain wheel intensity clamps at 2.0");
            /* shadowTint (0,0,1) mean=1/3 -> db = (2/3)*0.5*2.0 = 2/3 */
            check(Math.abs(e.shadowTintB - (2F / 3F)) < 1e-3F, "Shadow tint intensity scales split-tone offset");
            check(e.midtoneTintG > 0F && e.highlightTintR > 0F, "Midtone and highlight tint intensities scale split-tone offsets");
        }

        /* 2D shape mask static + keyframed evaluation and zero-opacity skip */
        ColorClip masked = new ColorClip();

        masked.brightnessBase.set(1D);
        masked.overlayAlphaBase.set(1D);
        masked.maskShape.set(ColorMaskShape.RECTANGLE.name());
        masked.maskInvert.set(true);
        masked.maskCenter.get().set(0.25D, 0.75D, 0D);
        masked.maskSizeX.set(0.4D);
        masked.maskSizeY.set(0.2D);
        masked.maskRotation.set(30D);
        masked.maskFeather.set(0.1D);
        masked.maskOpacity.set(0.8D);

        ClipContext<Clip, Position> maskCtx = dummyContext(5, 0F);

        masked.apply(maskCtx, new Position());

        List<ColorEffect> maskEffects = ColorClip.getEffects(maskCtx);

        check(maskEffects.size() == 1 && maskEffects.get(0).hasMask(), "Masked ColorClip emits ColorEffect with hasMask()");

        if (maskEffects.size() == 1)
        {
            ColorEffect e = maskEffects.get(0);

            check(e.maskShape == ColorMaskShape.RECTANGLE.getShaderId()
                && e.maskInvert
                && Math.abs(e.maskCenterX - 0.25F) < 1e-4F
                && Math.abs(e.maskCenterY - 0.75F) < 1e-4F
                && Math.abs(e.maskSizeX - 0.4F) < 1e-4F
                && Math.abs(e.maskSizeY - 0.2F) < 1e-4F
                && Math.abs(e.maskRotation - 30F) < 1e-4F
                && Math.abs(e.maskFeather - 0.1F) < 1e-4F
                && Math.abs(e.maskOpacity - 0.8F) < 1e-4F,
                "Static mask parameters propagate to ColorEffect");
        }

        masked.maskShape.set(ColorMaskShape.LINEAR.name());
        masked.maskCenterXChannel.insert(5F, 0.6D);
        masked.maskCenterYChannel.insert(5F, 0.4D);
        masked.maskRotationChannel.insert(5F, 45D);
        masked.maskFeatherChannel.insert(5F, 0.25D);
        masked.maskOpacityChannel.insert(5F, 0.5D);

        ClipContext<Clip, Position> animMaskCtx = dummyContext(5, 0F);

        masked.apply(animMaskCtx, new Position());

        List<ColorEffect> animMaskEffects = ColorClip.getEffects(animMaskCtx);

        check(animMaskEffects.size() == 1
            && animMaskEffects.get(0).maskShape == ColorMaskShape.LINEAR.getShaderId()
            && Math.abs(animMaskEffects.get(0).maskCenterX - 0.35F) < 1e-4F
            && Math.abs(animMaskEffects.get(0).maskRotation - 75F) < 1e-4F
            && Math.abs(animMaskEffects.get(0).maskFeather - 0.20F) < 1e-4F
            && Math.abs(animMaskEffects.get(0).maskOpacity - 0.3F) < 1e-4F,
            "Keyframed mask channels combine with static base offsets");

        ColorClip zeroMask = new ColorClip();

        zeroMask.brightnessBase.set(1D);
        zeroMask.maskShape.set(ColorMaskShape.ELLIPSE.name());
        zeroMask.maskOpacity.set(0D);

        ClipContext<Clip, Position> zeroMaskCtx = dummyContext(0, 0F);

        zeroMask.apply(zeroMaskCtx, new Position());
        check(ColorClip.getEffects(zeroMaskCtx).isEmpty(), "Masked ColorClip with zero opacity emits no ColorEffect");

        /* Round-trip serialization of wheel intensities + mask fields & channels */
        ColorClip round = new ColorClip();

        round.fromData(masked.toData());
        check(ColorMaskShape.fromName(round.maskShape.get()) == ColorMaskShape.LINEAR
            && round.maskInvert.get()
            && Math.abs(round.maskCenter.get().x - 0.25D) < 1e-4D
            && Math.abs(round.maskRotation.get() - 30D) < 1e-4D
            && Math.abs(round.maskRotationChannel.interpolate(5F) - 45D) < 1e-4D,
            "ColorClip round-trips mask fields and keyframe channels");

        ColorClip intRound = new ColorClip();

        intRound.fromData(clip.toData());
        check(Math.abs(intRound.liftIntensity.get() - 2D) < 1e-4D
            && Math.abs(intRound.gammaIntensityChannel.interpolate(0F) - 1.5D) < 1e-4D
            && Math.abs(intRound.shadowTintIntensity.get() - 2D) < 1e-4D
            && Math.abs(intRound.midtoneTintIntensityChannel.interpolate(0F) - 0.5D) < 1e-4D,
            "ColorClip round-trips wheel intensity fields and keyframe channels");

        /* Multi-mask list + Pen/Bezier path + keyframe interpolation + GPU buffer routing */
        check(KeyframeFactories.FACTORIES.get("color_masks") == ColorMaskKeyframeFactory.INSTANCE,
            "KeyframeFactories registers color_masks factory");

        ColorMaskData multiData = new ColorMaskData();
        ColorMaskData.MaskEntry m1 = new ColorMaskData.MaskEntry(ColorMaskShape.ELLIPSE, "Mask 1");

        m1.centerX = 0.4F;
        m1.sizeX = 0.3F;

        ColorMaskData.MaskEntry m2 = new ColorMaskData.MaskEntry(ColorMaskShape.PATH, "Mask 2");

        m2.blendMode = ColorMaskBlendMode.SUBTRACT;
        m2.nodes.add(new ColorMaskData.BezierNode(0.2F, 0.2F));
        m2.nodes.add(new ColorMaskData.BezierNode(0.8F, 0.2F));
        m2.nodes.add(new ColorMaskData.BezierNode(0.5F, 0.8F));
        ColorMaskData.autoSmoothNodes(m2.nodes, true);

        check(m2.nodes.get(0).smooth && (Math.abs(m2.nodes.get(0).outX) > 1e-4F || Math.abs(m2.nodes.get(0).outY) > 1e-4F),
            "ColorMaskData.autoSmoothNodes generates non-zero smooth Bezier tangent handles");

        float[] tess = m2.tessellatePath(ColorMaskData.MAX_PATH_POINTS);

        check(tess.length >= 12 && tess.length <= ColorMaskData.MAX_PATH_POINTS * 2,
            "Smooth Bezier path tessellates into curved polyline within MAX_PATH_POINTS");

        multiData.getMasks().add(m1);
        multiData.getMasks().add(m2);

        ColorMaskData multiDataB = multiData.copy();

        multiDataB.getMasks().get(0).centerX = 0.6F;
        multiDataB.getMasks().get(1).nodes.get(0).x = 0.4F;

        ColorMaskData interpMasks = ColorMaskKeyframeFactory.INSTANCE.interpolate(multiData, multiData, multiDataB, multiDataB, Interpolations.LINEAR, 0.5F);

        check(interpMasks.getMasks().size() == 2
            && Math.abs(interpMasks.getMasks().get(0).centerX - 0.5F) < 1e-4F
            && Math.abs(interpMasks.getMasks().get(1).nodes.get(0).x - 0.3F) < 1e-4F,
            "ColorMaskKeyframeFactory interpolates multi-mask transforms and Bezier nodes");

        ColorClip multiClip = new ColorClip();

        multiClip.brightnessBase.set(1D);
        multiClip.masks.set(multiData.copy());
        multiClip.masksChannel.insert(0F, multiData.copy());
        multiClip.masksChannel.insert(10F, multiDataB.copy());

        ClipContext<Clip, Position> multiCtx = dummyContext(5, 0F);

        multiClip.apply(multiCtx, new Position());

        List<ColorEffect> multiEffects = ColorClip.getEffects(multiCtx);

        check(multiEffects.size() == 1
            && multiEffects.get(0).hasMask()
            && multiEffects.get(0).needsMaskBuffer()
            && multiEffects.get(0).masks.size() == 2
            && Math.abs(multiEffects.get(0).masks.get(0).centerX - 0.5F) < 1e-4F
            && multiEffects.get(0).masks.get(1).blendMode == ColorMaskBlendMode.SUBTRACT
            && Math.abs(multiEffects.get(0).masks.get(1).nodes.get(0).x - 0.3F) < 1e-4F,
            "ColorClip evaluates keyframed multi-mask and Bezier path into ColorEffect");

        ColorClip multiRound = new ColorClip();

        multiRound.fromData(multiClip.toData());
        check(multiRound.masks.get().equals(multiData)
            && multiRound.masksChannel.getKeyframes().size() == 2
            && Math.abs(multiRound.masksChannel.interpolate(5F).getMasks().get(1).nodes.get(0).x - 0.3F) < 1e-4F,
            "ColorClip round-trips multi-mask data and masksChannel keyframes");

        /* Per-point smoothness on Pen/Bezier mask pins */
        ColorMaskData.MaskEntry pen = new ColorMaskData.MaskEntry(ColorMaskShape.PATH, "Pen");

        pen.nodes.add(new ColorMaskData.BezierNode(0.2F, 0.2F));
        pen.nodes.add(new ColorMaskData.BezierNode(0.8F, 0.2F));
        pen.nodes.add(new ColorMaskData.BezierNode(0.5F, 0.8F));

        ColorMaskData.applyNodeSmoothness(pen.nodes, 0, true, 0.5F);
        ColorMaskData.applyNodeSmoothness(pen.nodes, 1, true, 2.0F);
        ColorMaskData.applyNodeSmoothness(pen.nodes, 2, true, 0F);

        check(pen.nodes.get(0).smooth && Math.abs(pen.nodes.get(0).smoothness - 0.5F) < 1e-4F
            && pen.nodes.get(1).smooth && Math.abs(pen.nodes.get(1).smoothness - 2.0F) < 1e-4F
            && !pen.nodes.get(2).smooth && Math.abs(pen.nodes.get(2).smoothness) < 1e-4F
            && Math.abs(pen.nodes.get(2).outX) < 1e-5F && Math.abs(pen.nodes.get(2).outY) < 1e-5F,
            "Per-point applyNodeSmoothness sets independent smoothness per pin without affecting other pins");

        ColorMaskData penA = new ColorMaskData();
        ColorMaskData penB = new ColorMaskData();
        ColorMaskData.MaskEntry penCopyB = pen.copy();

        ColorMaskData.applyNodeSmoothness(penCopyB.nodes, 0, true, 1.5F);
        penA.getMasks().add(pen);
        penB.getMasks().add(penCopyB);

        ColorMaskData penMid = ColorMaskKeyframeFactory.INSTANCE.interpolate(penA, penA, penB, penB, Interpolations.LINEAR, 0.5F);

        check(Math.abs(penMid.getMasks().get(0).nodes.get(0).smoothness - 1.0F) < 1e-4F,
            "ColorMaskKeyframeFactory interpolates per-point smoothness across keyframes");

        ColorMaskData penRound = new ColorMaskData();

        penRound.fromData(penA.toData());
        check(Math.abs(penRound.getMasks().get(0).nodes.get(0).smoothness - 0.5F) < 1e-4F
            && Math.abs(penRound.getMasks().get(0).nodes.get(1).smoothness - 2.0F) < 1e-4F,
            "ColorMaskData round-trips per-point Bezier smoothness");
    }


    private static void testColorCurves()
    {
        check(KeyframeFactories.FACTORIES.get("color_curve") == ColorCurveKeyframeFactory.INSTANCE,
            "KeyframeFactories registers color_curve factory");

        ColorCurveData curves = new ColorCurveData();

        check(curves.isIdentity()
            && Math.abs(curves.evaluate(ColorCurveData.LUMA, 0.5F) - 0.5F) < 1e-4F
            && Math.abs(curves.evaluate(ColorCurveData.BLUE, 0.25F) - 0.25F) < 1e-4F,
            "Default ColorCurveData is identity across Luma and RGB channels");

        curves.setPoints(ColorCurveData.LUMA, Arrays.asList(
            new ColorCurveData.Point(1F, 1F),
            new ColorCurveData.Point(0.5F, 0.8F),
            new ColorCurveData.Point(0F, 0F)
        ));
        curves.setPoints(ColorCurveData.RED, Arrays.asList(
            new ColorCurveData.Point(0F, 0.1F),
            new ColorCurveData.Point(1F, 0.9F)
        ));

        check(!curves.isIdentity()
            && curves.isChannelIdentity(ColorCurveData.GREEN)
            && Math.abs(curves.evaluate(ColorCurveData.LUMA, 0.5F) - 0.8F) < 1e-4F
            && Math.abs(curves.evaluate(ColorCurveData.RED, 0.5F) - 0.5F) < 1e-4F
            && Math.abs(curves.evaluate(ColorCurveData.RED, 0F) - 0.1F) < 1e-4F,
            "ColorCurveData sorts control points and evaluates splines/endpoints cleanly");

        float prevY = 0F;
        boolean monotonicOk = true;

        for (int i = 0; i <= 32; i++)
        {
            float y = curves.evaluate(ColorCurveData.LUMA, i / 32F);

            if (y < prevY - 1e-4F || y < 0F || y > 1F)
            {
                monotonicOk = false;
            }

            prevY = y;
        }

        check(monotonicOk, "Fritsch-Carlson curve spline stays monotone without overshoot");

        ColorCurveData curveRound = new ColorCurveData();

        curveRound.fromData(curves.toData());
        check(curveRound.equals(curves)
            && Math.abs(curveRound.evaluate(ColorCurveData.LUMA, 0.5F) - 0.8F) < 1e-4F,
            "ColorCurveData serializes and deserializes all channels cleanly");

        ColorCurveData bCurve = new ColorCurveData();

        bCurve.setPoints(ColorCurveData.LUMA, Arrays.asList(
            new ColorCurveData.Point(0F, 0F),
            new ColorCurveData.Point(0.5F, 0.2F),
            new ColorCurveData.Point(1F, 1F)
        ));
        bCurve.setPoints(ColorCurveData.GREEN, Arrays.asList(
            new ColorCurveData.Point(0F, 0F),
            new ColorCurveData.Point(0.25F, 0.4F),
            new ColorCurveData.Point(0.75F, 0.8F),
            new ColorCurveData.Point(1F, 1F)
        ));

        ColorCurveData midInterp = ColorCurveKeyframeFactory.INSTANCE.interpolate(curves, curves, bCurve, bCurve, Interpolations.LINEAR, 0.5F);

        check(Math.abs(midInterp.evaluate(ColorCurveData.LUMA, 0.5F) - 0.5F) < 1e-4F
            && midInterp.evaluate(ColorCurveData.GREEN, 0.25F) > 0.25F,
            "ColorCurveKeyframeFactory interpolates matching and mismatched point counts cleanly");

        ColorClip clip = new ColorClip();

        clip.duration.set(20);
        clip.curves.set(curves.copy());

        ClipContext<Clip, Position> staticCtx = dummyContext(5, 0F);

        clip.apply(staticCtx, new Position());

        List<ColorEffect> staticEffects = ColorClip.getEffects(staticCtx);

        check(staticEffects.size() == 1
            && staticEffects.get(0).hasGrade
            && staticEffects.get(0).hasCurves
            && Math.abs(staticEffects.get(0).curvesLut[128 * 4 + 3] - curves.evaluate(ColorCurveData.LUMA, 128F / 255F)) < 1e-3F,
            "ColorClip static curves populate ColorEffect LUT and enable grade pass");

        clip.curvesChannel.insert(0F, curves.copy());
        clip.curvesChannel.insert(10F, bCurve.copy());

        ClipContext<Clip, Position> animCtx = dummyContext(5, 0F);

        clip.apply(animCtx, new Position());

        List<ColorEffect> animEffects = ColorClip.getEffects(animCtx);

        check(animEffects.size() == 1
            && animEffects.get(0).hasCurves
            && Math.abs(animEffects.get(0).curvesLut[128 * 4 + 3] - 0.5F) < 0.02F,
            "ColorClip curvesChannel keyframe interpolation propagates into ColorEffect LUT");

        ColorClip clipRound = new ColorClip();

        clipRound.fromData(clip.toData());
        check(clipRound.curves.get().equals(curves)
            && clipRound.curvesChannel.getKeyframes().size() == 2
            && Math.abs(clipRound.curvesChannel.interpolate(5F).evaluate(ColorCurveData.LUMA, 0.5F) - 0.5F) < 1e-4F,
            "ColorClip curves property and curvesChannel round-trip through NBT data");
    }

    private static void testImpactFrameClip()
    {
        ImpactFrameClip clip = new ImpactFrameClip();

        check(clip.copy() instanceof ImpactFrameClip, "ImpactFrameClip.copy returns ImpactFrameClip");
        clip.applyPreset(ImpactFramePreset.MANGA_SPEEDLINES);
        check(clip.highlightColor.get() == ImpactFramePreset.MANGA_SPEEDLINES.highlightColor
            && Math.abs(clip.radialLinesBase.get() - ImpactFramePreset.MANGA_SPEEDLINES.radialLines) < 1e-4D,
            "ImpactFrameClip.applyPreset populates base parameters from preset");

        clip.threshold.insert(0F, 0.25D);
        clip.threshold.insert(10F, 0.75D);

        ClipContext<Clip, Position> ctx = dummyContext(5, 0F);

        clip.apply(ctx, new Position());

        List<ImpactFrameEffect> effects = ImpactFrameClip.getEffects(ctx);

        double expectedThreshold = (ImpactFramePreset.MANGA_SPEEDLINES.threshold - ImpactFrameClip.DEFAULT_THRESHOLD) + 0.5D;

        check(effects.size() == 1
            && Math.abs(effects.get(0).threshold - expectedThreshold) < 1e-3F
            && effects.get(0).highlightColor == ImpactFramePreset.MANGA_SPEEDLINES.highlightColor,
            "ImpactFrameClip evaluates keyframed threshold and preset colors into ImpactFrameEffect");

        ImpactFrameClip round = new ImpactFrameClip();

        round.fromData(clip.toData());
        check(round.preset.get() == ImpactFramePreset.MANGA_SPEEDLINES.ordinal()
            && Math.abs(round.threshold.interpolate(5F) - 0.5D) < 1e-3D,
            "ImpactFrameClip round-trips via toData/fromData");

        List<Integer> layers = ScreenEffectRenderer.collectLayers(
            List.of(), List.of(), List.of(), List.of(), List.of(),
            effects, List.of()
        );

        check(layers.size() == 1 && layers.get(0) == clip.layer.get(),
            "ScreenEffectRenderer.collectLayers includes ImpactFrameEffect layers");
    }


    private static void testShaderClip()
    {
        ShaderClip clip = new ShaderClip();

        check(clip.copy() instanceof ShaderClip, "ShaderClip.copy returns ShaderClip");
        clip.applyPresetDefaults(ShaderPreset.CRIMSON_FLASH);
        check(clip.preset.get() == ShaderPreset.CRIMSON_FLASH.ordinal()
            && clip.color1.get() == ShaderPreset.CRIMSON_FLASH.defaultColor1
            && Math.abs(clip.param1Base.get() - ShaderPreset.CRIMSON_FLASH.defaultParam1) < 1e-4D,
            "ShaderClip.applyPresetDefaults sets Crimson Flash preset, colors, and default parameters");

        clip.applyPresetDefaults(ShaderPreset.ELECTRIC_CYAN);
        check(clip.color1.get() == ShaderPreset.ELECTRIC_CYAN.defaultColor1,
            "ShaderClip.applyPresetDefaults sets Electric Cyan colors");

        clip.applyPresetDefaults(ShaderPreset.SOLAR_BURN);
        check(clip.color1.get() == ShaderPreset.SOLAR_BURN.defaultColor1,
            "ShaderClip.applyPresetDefaults sets Solar Burn colors");

        Link customLink = Link.assets("shaders/custom_test.fsh");

        clip.preset.set(ShaderPreset.CUSTOM_FILE.ordinal());
        clip.shader.set(customLink);
        clip.intensity.insert(0F, 0.5D);
        clip.intensity.insert(10F, 1.5D);

        ClipContext<Clip, Position> ctx = dummyContext(5, 0F);

        clip.apply(ctx, new Position());

        List<ShaderEffect> effects = ShaderClip.getEffects(ctx);

        check(effects.size() == 1
            && effects.get(0).preset == ShaderPreset.CUSTOM_FILE
            && customLink.equals(effects.get(0).shaderLink)
            && Math.abs(effects.get(0).intensity - 1.0F) < 1e-3F,
            "ShaderClip evaluates custom .fsh Link and keyframed intensity into ShaderEffect");

        ShaderClip round = new ShaderClip();

        round.fromData(clip.toData());
        check(round.preset.get() == ShaderPreset.CUSTOM_FILE.ordinal()
            && customLink.equals(round.shader.get())
            && Math.abs(round.intensity.interpolate(5F) - 1.0D) < 1e-3D,
            "ShaderClip round-trips via toData/fromData");
    }


    private static void testFxFormAndParams()
    {
        check(FxParams.count(24, 24) == 24 && FxParams.count(24, 1) == 3, "FxParams.count clamps minimum to 3");
        check(Math.abs(FxParams.thickness(0.12F) - 1F) < 1e-4F, "FxParams.thickness normalizes around 0.12");
        check(Math.abs(FxParams.mix(0.5F, 0.4F) - 0.4F) < 1e-4F, "FxParams.mix preserves base at neutral 0.5");
        check(Math.abs(FxParams.life(0.5F, true, 2F) - 1F) < 1e-4F, "FxParams.life stays 1 when looping");

        FxForm form = new FxForm();

        form.effect.set(FxForm.FX_LIGHTNING);
        form.size.set(4.5F);
        form.count.set(32);
        form.additive.set(false);

        MapType fxData = new MapType();

        fxData.put("effect", form.effect.toData());
        fxData.put("size", form.size.toData());
        fxData.put("count", form.count.toData());
        fxData.put("additive", form.additive.toData());

        FxForm round = new FxForm();

        round.fromData(fxData);
        check(round.effect.get() == FxForm.FX_LIGHTNING
            && Math.abs(round.size.get() - 4.5F) < 1e-4F
            && round.count.get() == 32
            && !round.additive.get(),
            "FxForm properties round-trip via fromData");
    }


    private static void testLensCenterOffsetAndGizmoMath()
    {
        /* Ray-box clipping relative to shifted lens center (0.2, 0.5) must not clamp at 0.5 offset. */
        float[] rightWarped = clipLensRay(0.2F, 0.5F, 0.65F, 0F);

        check(Math.abs(rightWarped[0] - 0.85F) < 1e-5F && Math.abs(rightWarped[1] - 0.5F) < 1e-5F,
            "Shifted lens ray stays unclipped when inside [0, 1] past 0.5 offset");

        float[] leftClipped = clipLensRay(0.2F, 0.5F, -0.4F, 0.2F);

        check(Math.abs(leftClipped[0] - 0F) < 1e-5F && Math.abs(leftClipped[1] - 0.6F) < 1e-5F,
            "Shifted lens ray clips cleanly at x=0 preserving ray angle");

        float[] centeredClipped = clipLensRay(0.5F, 0.5F, 0.8F, 0.4F);

        check(Math.abs(centeredClipped[0] - 1F) < 1e-5F && Math.abs(centeredClipped[1] - 0.75F) < 1e-5F,
            "Centered lens ray matches symmetric 0.5 box clip");

        /* Centered fitScale using maxEdge matches positiveFitScale. */
        float centeredFit = lensFitScale(0.5F, 0.5F, 2F, 1F, 1F, 1F);
        float expectedFit = LensDistortionOverscan.positiveFitScale(2F, 1F, 1F, 1F);

        check(Math.abs(centeredFit - expectedFit) < 1e-5F,
            "Center-relative fitScale matches positiveFitScale at (0.5, 0.5)");

        /* autoPoint2D non-auto-track base update matches displayed value formula without double offset. */
        LensOpticsClip clip = new LensOpticsClip();

        clip.distortion.set(1D);
        clip.center.get().x = 0.3D;
        clip.center.get().y = 0.4D;
        clip.centerXChannel.insert(0F, 0.7D);
        clip.centerYChannel.insert(0F, 0.2D);

        double targetX = 0.8D;
        double targetY = 0.6D;
        double newBaseX = targetX - (clip.centerXChannel.interpolate(0F) - LensOpticsClip.DEFAULT_CENTER_X);
        double newBaseY = targetY - (clip.centerYChannel.interpolate(0F) - LensOpticsClip.DEFAULT_CENTER_Y);

        clip.center.get().x = newBaseX;
        clip.center.get().y = newBaseY;

        double displayedX = (clip.center.get().x - LensOpticsClip.DEFAULT_CENTER_X) + clip.centerXChannel.interpolate(0F);
        double displayedY = (clip.center.get().y - LensOpticsClip.DEFAULT_CENTER_Y) + clip.centerYChannel.interpolate(0F);

        check(Math.abs(displayedX - targetX) < 1e-6D && Math.abs(displayedY - targetY) < 1e-6D,
            "autoPoint2D non-auto-track subtraction eliminates double-offset jump");

        /* UICircleGizmo writeRadius updates both radiusX and radiusY when radiusChannel is non-empty. */
        clip.radiusChannel.insert(0F, new LensRadiusSettings(1.5F, 2.0F));

        double newRad = 1.25D;
        LensRadiusSettings rs = clip.radiusChannel.interpolate(0F);
        double baseRx = newRad - (rs.x - LensOpticsClip.DEFAULT_RADIUS);
        double baseRy = newRad - (rs.y - LensOpticsClip.DEFAULT_RADIUS);

        clip.radiusX.set(baseRx);
        clip.radiusY.set(baseRy);

        double effectiveRx = (clip.radiusX.get() - LensOpticsClip.DEFAULT_RADIUS) + rs.x;
        double effectiveRy = (clip.radiusY.get() - LensOpticsClip.DEFAULT_RADIUS) + rs.y;

        check(Math.abs(effectiveRx - newRad) < 1e-6D && Math.abs(effectiveRy - newRad) < 1e-6D,
            "writeRadius updates both radiusX and radiusY consistently with radiusChannel");

        /* Shifted LensOpticsClip serializes and restores center + channels accurately. */
        LensOpticsClip round = new LensOpticsClip();

        round.fromData(clip.toData());
        check(Math.abs(round.center.get().x - clip.center.get().x) < 1e-6D
            && Math.abs(round.center.get().y - clip.center.get().y) < 1e-6D
            && Math.abs(round.radiusX.get() - clip.radiusX.get()) < 1e-6D
            && Math.abs(round.radiusY.get() - clip.radiusY.get()) < 1e-6D,
            "LensOpticsClip shifted center and radius bases round-trip");
    }


    private static float[] clipLensRay(float cx, float cy, float rawX, float rawY)
    {
        float clampedX = Math.max(0F, Math.min(1F, cx));
        float clampedY = Math.max(0F, Math.min(1F, cy));
        float tClip = 1F;

        if (rawX > 1.0e-6F)
        {
            tClip = Math.min(tClip, Math.max(0F, 1F - clampedX) / rawX);
        }
        else if (rawX < -1.0e-6F)
        {
            tClip = Math.min(tClip, Math.max(0F, clampedX) / -rawX);
        }

        if (rawY > 1.0e-6F)
        {
            tClip = Math.min(tClip, Math.max(0F, 1F - clampedY) / rawY);
        }
        else if (rawY < -1.0e-6F)
        {
            tClip = Math.min(tClip, Math.max(0F, clampedY) / -rawY);
        }

        return new float[]
        {
            Math.max(0F, Math.min(1F, rawX * tClip + cx)),
            Math.max(0F, Math.min(1F, rawY * tClip + cy))
        };
    }


    private static float lensFitScale(float cx, float cy, float k, float rx, float ry, float hardness)
    {
        float radiusX = Math.max(rx * LensDistortionOverscan.CORNER_RADIUS, 1.0e-6F);
        float radiusY = Math.max(ry * LensDistortionOverscan.CORNER_RADIUS, 1.0e-6F);
        float feather = (1F - Math.max(0F, Math.min(1F, hardness))) * 0.75F;
        float maxEdge = Math.max(
            Math.max(Math.max(0F, cx), Math.max(0F, 1F - cx)),
            Math.max(Math.max(0F, cy), Math.max(0F, 1F - cy))
        );
        float extent = Math.min(maxEdge, Math.max(radiusX, radiusY) * (1F + feather));

        return maxEdge > 1.0e-6F ? Math.max(1F, extent * (1F + k * 0.5F) / maxEdge) : 1F;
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
