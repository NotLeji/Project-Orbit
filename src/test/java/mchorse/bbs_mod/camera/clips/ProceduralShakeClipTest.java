package mchorse.bbs_mod.camera.clips;

import java.util.List;
import mchorse.bbs_mod.camera.clips.modifiers.ProceduralShakeClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.Illusion;
import mchorse.bbs_mod.forms.renderers.FormIllusionRenderer;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.math.ProceduralNoise;
import org.joml.Vector3f;

public class ProceduralShakeClipTest
{
    private static int checks;
    private static int failures;

    public static void main(String[] args)
    {
        KeyframeFactories.setup();
        testNoise();
        testPresetsAndDeterminism();
        testPreventRunawayDrift();
        testSerializationRoundtrip();
        testIllusion();

        System.out.println("ProceduralShakeClipTest: " + checks + " checks, " + failures + " failures");

        if (failures > 0)
        {
            throw new AssertionError("ProceduralShakeClipTest regressions: " + failures);
        }
    }


    private static void testNoise()
    {
        /* Test noise boundary limits: output in [-1, 1] */
        for (int i = 0; i < 1000; i++)
        {
            double v = ProceduralNoise.noise(i * 0.13D, 42);

            check(v >= -1.0001D && v <= 1.0001D, "Noise out of [-1, 1] range: " + v);

            double f = ProceduralNoise.fbm(i * 0.13D, 42, 3, 0.5D);

            check(f >= -1.0001D && f <= 1.0001D, "fBm out of [-1, 1] range: " + f);
        }

        /* Test noise determinism */
        double v1 = ProceduralNoise.noise(12.345D, 99);
        double v2 = ProceduralNoise.noise(12.345D, 99);

        check(Math.abs(v1 - v2) < 1e-9D, "Noise must be deterministic");

        /* Test 2D noise */
        double v2d = ProceduralNoise.noise2D(3.14D, 2.71D, 7);

        check(v2d >= -1.0001D && v2d <= 1.0001D, "Noise2D out of [-1, 1] range: " + v2d);
    }


    private static void testPresetsAndDeterminism()
    {
        ProceduralShakeClip clip = new ProceduralShakeClip();

        clip.applyPreset(ProceduralShakeClip.PRESET_EXPLOSION);
        check(clip.frequency.get() == 3.0F, "Explosion frequency should be 3.0F");
        check(clip.intensity.get() == 2.0F, "Explosion intensity should be 2.0F");
        check(clip.posX.get() == 0.25F, "Explosion posX should be 0.25F");

        clip.applyPreset(ProceduralShakeClip.PRESET_GENTLE);
        check(clip.frequency.get() == 0.8F, "Gentle frequency should be 0.8F");
        check(clip.intensity.get() == 0.4F, "Gentle intensity should be 0.4F");

        clip.applyPreset(ProceduralShakeClip.PRESET_EARTHQUAKE);
        check(clip.frequency.get() == 0.5F, "Earthquake frequency should be 0.5F");
        check(clip.intensity.get() == 2.5F, "Earthquake intensity should be 2.5F");

        clip.applyPreset(ProceduralShakeClip.PRESET_ENGINE);
        check(clip.frequency.get() == 8.0F, "Engine frequency should be 8.0F");
        check(clip.intensity.get() == 0.3F, "Engine intensity should be 0.3F");

        clip.duration.set(30);
        CameraClipContext context = new CameraClipContext();

        context.setup(5, 5, 0.5F, 0);
        context.count = 1;

        Position pos1 = new Position();

        clip.apply(context, pos1);

        Position pos2 = new Position();

        clip.apply(context, pos2);

        check(Math.abs(pos1.angle.yaw - pos2.angle.yaw) < 1e-6F, "Shake yaw must be deterministic");
        check(Math.abs(pos1.angle.pitch - pos2.angle.pitch) < 1e-6F, "Shake pitch must be deterministic");
    }


    private static void testPreventRunawayDrift()
    {
        ProceduralShakeClip clip = new ProceduralShakeClip();

        clip.duration.set(30);

        CameraClipContext emptyContext = new CameraClipContext();

        emptyContext.setup(5, 5, 0.5F, 0);
        emptyContext.count = 0;

        Position pos = new Position();
        float initialYaw = pos.angle.yaw;
        float initialPitch = pos.angle.pitch;

        clip.apply(emptyContext, pos);

        check(Math.abs(initialYaw - pos.angle.yaw) < 1e-6F, "Shake must not mutate orientation without a base camera clip");
        check(Math.abs(initialPitch - pos.angle.pitch) < 1e-6F, "Shake must not mutate orientation without a base camera clip");
    }


    private static void testSerializationRoundtrip()
    {
        ProceduralShakeClip source = new ProceduralShakeClip();

        source.applyPreset(ProceduralShakeClip.PRESET_EARTHQUAKE);
        source.frequency.set(1.23F);
        source.seed.set(777);

        MapType data = (MapType) source.toData();

        ProceduralShakeClip target = new ProceduralShakeClip();

        target.fromData(data);

        check(Math.abs(target.frequency.get() - 1.23F) < 1e-5F, "Frequency roundtrip mismatch");
        check(target.seed.get() == 777, "Seed roundtrip mismatch");
        check(target.preset.get() == ProceduralShakeClip.PRESET_EARTHQUAKE, "Preset roundtrip mismatch");
        check(target.active.get() == source.active.get(), "Active flags roundtrip mismatch");
    }


    private static void testIllusion()
    {
        /* Test Illusion serialization roundtrip */
        Illusion illusion = new Illusion();

        illusion.count = 5;
        illusion.spread = 2.5F;
        illusion.directions = Illusion.FRONT | Illusion.BACK;
        illusion.offset = 0.5F;
        illusion.opacity = 0.8F;
        illusion.opacityUniform = true;
        illusion.uniform = true;
        illusion.spacing = 1.2F;
        illusion.delay = 3F;
        illusion.distort = 0.4F;
        illusion.glow = 0.5F;
        illusion.transform.translate.set(1F, 2F, 3F);

        MapType data = new MapType();

        illusion.toData(data);

        Illusion restored = new Illusion();

        restored.fromData(data);

        check(restored.equals(illusion), "Restored illusion must equal source");
        check(restored.count == 5, "Count must match");
        check(restored.spread == 2.5F, "Spread must match");
        check(restored.transform.translate.x == 1F, "Transform translate.x must match");

        /* Test FormIllusionRenderer distance math */
        Illusion distTest = new Illusion();

        distTest.uniform = true;
        distTest.spread = 2F;
        distTest.spacing = 1.5F;
        check(Math.abs(FormIllusionRenderer.getIllusionDistance(distTest, 1, 4) - 1.5F) < 1e-4F, "Spacing when set (rank 1)");
        check(Math.abs(FormIllusionRenderer.getIllusionDistance(distTest, 3, 4) - 4.5F) < 1e-4F, "Spacing when set (rank 3)");

        distTest.spacing = 0F;
        check(Math.abs(FormIllusionRenderer.getIllusionDistance(distTest, 1, 4) - 0.5F) < 1e-4F, "Uniform fallback (rank 1)");
        check(Math.abs(FormIllusionRenderer.getIllusionDistance(distTest, 4, 4) - 2.0F) < 1e-4F, "Uniform fallback (rank 4)");

        distTest.uniform = false;
        distTest.spread = 2F;
        check(Math.abs(FormIllusionRenderer.getIllusionDistance(distTest, 1, 4) - 2.0F) < 1e-4F, "Decay mode (rank 1)");
        check(Math.abs(FormIllusionRenderer.getIllusionDistance(distTest, 4, 4) - 5.0F) < 1e-4F, "Decay mode (rank 4)");

        /* Test directions */
        List<Vector3f> dirs = FormIllusionRenderer.getIllusionDirections(Illusion.FRONT | Illusion.BACK);

        check(dirs.size() == 2, "Two directions in mask");

        List<Vector3f> fallback = FormIllusionRenderer.getIllusionDirections(0);

        check(fallback.size() == 4, "Fallback has 4 directions");
    }


    private static void check(boolean condition, String message)
    {
        checks++;

        if (!condition)
        {
            failures++;
            System.err.println("FAIL: " + message);
        }
    }
}
