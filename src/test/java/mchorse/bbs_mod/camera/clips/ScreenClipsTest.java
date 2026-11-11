package mchorse.bbs_mod.camera.clips;

import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.screen.ColorEffect;
import mchorse.bbs_mod.camera.clips.screen.GrainEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneEffect;
import mchorse.bbs_mod.camera.clips.screen.LayeredEffect;
import mchorse.bbs_mod.camera.clips.screen.LetterboxEffect;
import mchorse.bbs_mod.camera.clips.screen.TintClip;
import mchorse.bbs_mod.camera.clips.screen.TintEffect;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.screen.ScreenEffectRenderer;
import mchorse.bbs_mod.ui.film.FrameOverlays;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.ArrayList;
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
