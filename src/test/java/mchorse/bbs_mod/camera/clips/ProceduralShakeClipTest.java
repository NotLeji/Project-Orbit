package mchorse.bbs_mod.camera.clips;

import java.util.List;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.clips.modifiers.ProceduralShakeClip;
import mchorse.bbs_mod.camera.clips.modifiers.ShakeClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.forms.forms.utils.Illusion;
import mchorse.bbs_mod.forms.renderers.FormIllusionRenderer;
import mchorse.bbs_mod.forms.forms.Form;
import net.minecraft.client.util.math.MatrixStack;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.factories.IllusionKeyframeFactory;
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
        testShakeClipPreventRunawayDrift();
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
        double sum = 0D;
        double sumSq = 0D;
        int n = 1000;

        for (int i = 0; i < n; i++)
        {
            double v = ProceduralNoise.noise(i * 0.13D, 42);

            check(v >= -1.0001D && v <= 1.0001D, "Noise out of [-1, 1] range: " + v);

            sum += v;
            sumSq += v * v;

            double f = ProceduralNoise.fbm(i * 0.13D, 42, 3, 0.5D);

            check(f >= -1.0001D && f <= 1.0001D, "fBm out of [-1, 1] range: " + f);
        }

        /* Test noise statistical variance */
        double mean = sum / n;
        double variance = (sumSq / n) - (mean * mean);

        check(Math.abs(mean) < 0.2D, "Noise mean centered near 0: " + mean);
        check(variance > 0.05D, "Noise has non-zero sample variance: " + variance);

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


    private static void testShakeClipPreventRunawayDrift()
    {
        /* 1. Unbacked ShakeClip (sine and noise) paused in middle must not mutate position. */
        for (boolean noiseMode : new boolean[] {false, true})
        {
            ShakeClip shake = new ShakeClip();

            shake.duration.set(30);
            shake.shake.set(2F);
            shake.shakeAmount.set(5F);
            shake.noise.set(noiseMode);

            CameraClipContext emptyContext = new CameraClipContext();

            emptyContext.setup(5, 5, 0.5F, 0);

            Position pos = new Position();

            pos.angle.yaw = 12F;
            pos.angle.pitch = -4F;
            shake.apply(emptyContext, pos);

            check(Math.abs(pos.angle.yaw - 12F) < 1e-6F, "ShakeClip (noise=" + noiseMode + ") must not drift yaw without base clip");
            check(Math.abs(pos.angle.pitch + 4F) < 1e-6F, "ShakeClip (noise=" + noiseMode + ") must not drift pitch without base clip");
        }

        /* 2. Exclusive end boundary via applyLast() with no following clip must not mutate position. */
        Clips endClips = new Clips("camera", null);
        ShakeClip endShake = new ShakeClip();

        endShake.tick.set(0);
        endShake.duration.set(30);
        endShake.layer.set(1);
        endShake.shake.set(2F);
        endShake.shakeAmount.set(5F);
        endClips.addClip(endShake);

        CameraClipContext endContext = new CameraClipContext();

        endContext.clips = endClips;

        Position endPos = new Position();

        endPos.angle.yaw = 20F;
        endPos.angle.pitch = 10F;
        endShake.applyLast(endContext, endPos);

        check(Math.abs(endPos.angle.yaw - 20F) < 1e-6F, "ShakeClip.applyLast must not drift yaw with no following clip");
        check(Math.abs(endPos.angle.pitch - 10F) < 1e-6F, "ShakeClip.applyLast must not drift pitch with no following clip");

        /* 3. Disabled IdleClip or global AudioClip underneath must not satisfy base-clip check. */
        Clips nonBaseClips = new Clips("camera", null);
        IdleClip disabledIdle = new IdleClip();

        disabledIdle.tick.set(0);
        disabledIdle.duration.set(30);
        disabledIdle.layer.set(0);
        disabledIdle.enabled.set(false);
        nonBaseClips.addClip(disabledIdle);

        AudioClip audioClip = new AudioClip();

        audioClip.tick.set(0);
        audioClip.duration.set(30);
        audioClip.layer.set(0);
        nonBaseClips.addClip(audioClip);

        ShakeClip aboveNonBase = new ShakeClip();

        aboveNonBase.tick.set(0);
        aboveNonBase.duration.set(30);
        aboveNonBase.layer.set(1);
        aboveNonBase.shake.set(2F);
        aboveNonBase.shakeAmount.set(5F);
        nonBaseClips.addClip(aboveNonBase);

        CameraClipContext nonBaseContext = new CameraClipContext();

        nonBaseContext.clips = nonBaseClips;
        nonBaseContext.setup(5, 0.5F);

        Position nonBasePos = new Position();

        nonBasePos.angle.yaw = 33F;
        nonBasePos.angle.pitch = -7F;

        for (Clip clip : nonBaseClips.getClips(5))
        {
            nonBaseContext.apply(clip, nonBasePos);
        }

        check(Math.abs(nonBasePos.angle.yaw - 33F) < 1e-6F, "ShakeClip must not drift yaw over disabled IdleClip or AudioClip");
        check(Math.abs(nonBasePos.angle.pitch + 7F) < 1e-6F, "ShakeClip must not drift pitch over disabled IdleClip or AudioClip");

        /* 4. Enabled IdleClip underneath must apply shake normally and stay deterministic when paused. */
        Clips backedClips = new Clips("camera", null);
        IdleClip idle = new IdleClip();

        idle.tick.set(0);
        idle.duration.set(30);
        idle.layer.set(0);
        idle.position.get().angle.yaw = 45F;
        idle.position.get().angle.pitch = 15F;
        backedClips.addClip(idle);

        ShakeClip backedShake = new ShakeClip();

        backedShake.tick.set(0);
        backedShake.duration.set(30);
        backedShake.layer.set(1);
        backedShake.shake.set(2F);
        backedShake.shakeAmount.set(5F);
        backedClips.addClip(backedShake);

        CameraClipContext backedContext = new CameraClipContext();

        backedContext.clips = backedClips;

        Position frame1 = new Position();

        backedContext.setup(5, 0.25F);

        for (Clip clip : backedClips.getClips(5))
        {
            backedContext.apply(clip, frame1);
        }

        Position frame2 = new Position();

        frame2.copy(frame1);
        backedContext.setup(5, 0.25F);

        for (Clip clip : backedClips.getClips(5))
        {
            backedContext.apply(clip, frame2);
        }

        boolean changedFromBase = Math.abs(frame1.angle.yaw - 45F) > 1e-4F || Math.abs(frame1.angle.pitch - 15F) > 1e-4F;

        check(changedFromBase, "ShakeClip must still shake when backed by enabled IdleClip");
        check(Math.abs(frame1.angle.yaw - frame2.angle.yaw) < 1e-6F, "Backed ShakeClip yaw must not drift across paused frames");
        check(Math.abs(frame1.angle.pitch - frame2.angle.pitch) < 1e-6F, "Backed ShakeClip pitch must not drift across paused frames");
    }


    private static void testSerializationRoundtrip()
    {
        ProceduralShakeClip source = new ProceduralShakeClip();

        source.applyPreset(ProceduralShakeClip.PRESET_EARTHQUAKE);
        source.frequency.set(1.23F);
        source.seed.set(777);

        MapType data = (MapType) source.toData();

        /* Binary byte array roundtrip */
        byte[] bytes = DataStorageUtils.writeToBytes(data);
        BaseType readBack = DataStorageUtils.readFromBytes(bytes);

        check(readBack.isMap(), "Serialized bytes must read back as MapType");

        ProceduralShakeClip target = new ProceduralShakeClip();

        target.fromData(readBack.asMap());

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

        /* Binary byte consistency check */
        byte[] bytes = DataStorageUtils.writeToBytes(data);
        BaseType binaryData = DataStorageUtils.readFromBytes(bytes);

        check(binaryData.isMap(), "Binary illusion data must be MapType");

        Illusion restored = new Illusion();

        restored.fromData(binaryData.asMap());

        check(restored.equals(illusion), "Binary restored illusion must equal source");
        check(restored.count == 5, "Count must match");
        check(restored.spread == 2.5F, "Spread must match");
        check(restored.transform.translate.x == 1F, "Transform translate.x must match");

        /* Test IllusionKeyframeFactory interpolation */
        Illusion a = new Illusion();

        a.count = 2;
        a.spread = 1F;
        a.opacity = 0.2F;

        Illusion b = new Illusion();

        b.count = 6;
        b.spread = 5F;
        b.opacity = 0.8F;

        Illusion mid = IllusionKeyframeFactory.INSTANCE.interpolate(a, a, b, b, Interpolations.LINEAR, 0.5F);

        check(mid.count == 4, "Interpolated count is 4");
        check(Math.abs(mid.spread - 3.0F) < 1e-4F, "Interpolated spread is 3.0F");
        check(Math.abs(mid.opacity - 0.5F) < 1e-4F, "Interpolated opacity is 0.5F");

        /* Test interpolation when boolean flags differ */
        Illusion flagA = new Illusion();

        flagA.enabled = false;
        flagA.count = 0;
        flagA.spread = 1F;
        flagA.uniform = false;

        Illusion flagB = new Illusion();

        flagB.enabled = true;
        flagB.count = 4;
        flagB.spread = 5F;
        flagB.uniform = true;

        Illusion flagMid = IllusionKeyframeFactory.INSTANCE.interpolate(flagA, flagA, flagB, flagB, Interpolations.LINEAR, 0.5F);

        check(flagMid.count == 2, "Interpolates count even when flags differ");
        check(Math.abs(flagMid.spread - 3.0F) < 1e-4F, "Interpolates spread even when flags differ");
        check(flagMid.enabled, "Enabled becomes true when count > 0");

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

        /* Test FoldState */
        FoldState<String> folds = new FoldState<>(false);

        folds.set("category/pose", true);
        folds.set("category/form", true);
        check(folds.isExpanded("category/pose"), "Pose is expanded");
        check(!folds.isExpanded("category/vfx"), "VFX is collapsed");

        FoldState<String> copy = new FoldState<>();

        copy.copy(folds);
        check(copy.isExpanded("category/pose"), "Copy preserves expanded");
        check(!copy.isExpanded("category/vfx"), "Copy preserves collapsed");

        /* Test getCameraDistance */
        FormRenderingContext ctx = new FormRenderingContext();

        ctx.camera.position.set(0, 0, 10);
        check(Math.abs(FormIllusionRenderer.getCameraDistance(ctx) - 10D) < 1e-4D, "Camera distance is 10");

        ctx.stack = new MatrixStack();
        ctx.stack.translate(0F, 3F, 4F);
        check(Math.abs(FormIllusionRenderer.getCameraDistance(ctx) - 5D) < 1e-4D, "Matrix camera distance is 5");

        Form form = new Form() {};
        check(form.illusion.isVisible(), "Form illusion is visible for TrackCatalog");
        check(form.illusionTransform.isVisible(), "Form illusionTransform is visible for TrackCatalog");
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
