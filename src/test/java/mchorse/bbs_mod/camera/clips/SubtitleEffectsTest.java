package mchorse.bbs_mod.camera.clips;

import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleEffectMath;
import mchorse.bbs_mod.camera.clips.misc.SubtitleMotionType;
import mchorse.bbs_mod.camera.clips.misc.SubtitleStyleType;
import mchorse.bbs_mod.camera.clips.misc.SubtitleTrackMode;
import mchorse.bbs_mod.camera.clips.misc.SubtitleTransitionType;
import mchorse.bbs_mod.camera.clips.misc.VideoClip;
import mchorse.bbs_mod.camera.clips.screen.DofFocusClip;
import mchorse.bbs_mod.camera.clips.screen.DofFocusState;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.forms.CensorForm;
import mchorse.bbs_mod.lipsync.model.Word;
import mchorse.bbs_mod.ui.film.clips.SubtitleSpeechGrouper;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * Headless verification suite for {@link SubtitleClip} transitions, per-character motion,
 * shader styles, 3D motion-tracking projection, depth linearization, and serialization.
 */
public class SubtitleEffectsTest
{
    private static int checks;
    private static int failures;


    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        testTransitions();
        testTypewriterFormatting();
        testCharMotion();
        testWorldToScreenProjection();
        testDepthLinearization();
        testClipSerializationAndApply();
        testSpeechGrouper();
        testImageVideoTrackingAndCensorForm();
        testDofFocusClip();

        System.out.println("SubtitleEffectsTest: " + checks + " checks, " + failures + " failures");

        if (failures > 0)
        {
            throw new AssertionError("SubtitleEffectsTest regressions: " + failures);
        }
    }


    private static void testTransitions()
    {
        SubtitleEffectMath.TransitionState fadeStart = SubtitleEffectMath.evaluateTransitions(
            SubtitleTransitionType.FADE, 10F, SubtitleTransitionType.FADE, 10F, 80F, 0F, 60
        );

        check(fadeStart.alpha == 0F, "Fade in at tick 0 should have alpha 0");

        SubtitleEffectMath.TransitionState fadeMid = SubtitleEffectMath.evaluateTransitions(
            SubtitleTransitionType.FADE, 10F, SubtitleTransitionType.FADE, 10F, 80F, 30F, 60
        );

        check(Math.abs(fadeMid.alpha - 1F) < 1E-5F, "Fade at middle of clip should have alpha 1");

        SubtitleEffectMath.TransitionState fadeEnd = SubtitleEffectMath.evaluateTransitions(
            SubtitleTransitionType.FADE, 10F, SubtitleTransitionType.FADE, 10F, 80F, 60F, 60
        );

        check(fadeEnd.alpha == 0F, "Fade out at clip end should have alpha 0");

        SubtitleEffectMath.TransitionState slideLeft = SubtitleEffectMath.evaluateTransitions(
            SubtitleTransitionType.SLIDE_LEFT, 10F, SubtitleTransitionType.NONE, 0F, 100F, 0F, 60
        );

        check(Math.abs(slideLeft.offsetX + 100F) < 1E-4F, "Slide left at tick 0 should offset -distance");

        SubtitleEffectMath.TransitionState zoomIn = SubtitleEffectMath.evaluateTransitions(
            SubtitleTransitionType.ZOOM_IN, 10F, SubtitleTransitionType.NONE, 0F, 80F, 0F, 60
        );

        check(zoomIn.scaleX < 0.5F && zoomIn.scaleY < 0.5F, "Zoom in at tick 0 should start small");

        SubtitleEffectMath.TransitionState blurFocus = SubtitleEffectMath.evaluateTransitions(
            SubtitleTransitionType.BLUR_FOCUS, 10F, SubtitleTransitionType.NONE, 0F, 80F, 0F, 60
        );

        check(blurFocus.blur >= SubtitleEffectMath.MAX_BLUR_RADIUS - 0.01F, "Blur/focus at tick 0 should start blurred");

        SubtitleEffectMath.TransitionState bounceMid = SubtitleEffectMath.evaluateTransitions(
            SubtitleTransitionType.BOUNCE, 10F, SubtitleTransitionType.NONE, 0F, 80F, 6F, 60
        );

        check(bounceMid.scaleX > 1F, "Bounce transition should overshoot scale > 1 before settling");
    }


    private static void testTypewriterFormatting()
    {
        String formatted = "\u00A7cHello \u00A7bWorld";

        check(SubtitleEffectMath.countVisibleCharacters(formatted) == 11, "Visible count ignores formatting codes");
        check(SubtitleEffectMath.applyTypewriter(formatted, 0F).isEmpty(), "Typewriter at 0 returns empty");
        check(SubtitleEffectMath.applyTypewriter(formatted, 1F).equals(formatted), "Typewriter at 1 returns full string");

        String half = SubtitleEffectMath.applyTypewriter(formatted, 0.5F);

        check(half.startsWith("\u00A7c"), "Typewriter preserves leading formatting code");
        check(SubtitleEffectMath.countVisibleCharacters(half) == 5, "Typewriter at 0.5 reveals 5 of 11 visible chars");
    }


    private static void testCharMotion()
    {
        Vector2f a = new Vector2f();
        Vector2f b = new Vector2f();

        SubtitleEffectMath.evaluateCharMotion(SubtitleMotionType.WAVE, 0, 1.0F, 5F, 1F, 0.8F, a);
        SubtitleEffectMath.evaluateCharMotion(SubtitleMotionType.WAVE, 2, 1.0F, 5F, 1F, 0.8F, b);
        check(Math.abs(a.y - b.y) > 0.01F, "Wave motion varies across character indices");

        SubtitleEffectMath.evaluateCharMotion(SubtitleMotionType.SHAKE, 1, 2.5F, 4F, 1F, 0.5F, a);
        SubtitleEffectMath.evaluateCharMotion(SubtitleMotionType.SHAKE, 1, 2.5F, 4F, 1F, 0.5F, b);
        check(Math.abs(a.x - b.x) < 1E-5F && Math.abs(a.y - b.y) < 1E-5F, "Shake motion is deterministic");

        SubtitleEffectMath.evaluateCharMotion(SubtitleMotionType.BOUNCE, 0, 0.4F, 6F, 1F, 0.5F, a);
        check(a.y <= 0F, "Bounce motion hops upward (negative Y in screen space)");
    }


    private static void testWorldToScreenProjection()
    {
        Vector3d cameraPos = new Vector3d(0D, 0D, 0D);
        Matrix4f view = new Matrix4f().identity();
        Matrix4f proj = new Matrix4f().setPerspective((float) Math.toRadians(90D), 16F / 9F, 0.05F, 1000F);
        Vector3f out = new Vector3f();

        boolean inFront = SubtitleEffectMath.projectWorldToScreen(new Vector3d(0D, 0D, -10D), cameraPos, view, proj, 1920F, 1080F, out);

        check(inFront, "Point straight ahead projects on screen");
        check(Math.abs(out.x - 960F) < 1E-2F && Math.abs(out.y - 540F) < 1E-2F, "Center point projects to screen center");
        check(Math.abs(out.z - 10F) < 1E-2F, "Projected view depth matches world distance");

        boolean behind = SubtitleEffectMath.projectWorldToScreen(new Vector3d(0D, 0D, 5D), cameraPos, view, proj, 1920F, 1080F, out);

        check(!behind, "Point behind camera is rejected");
    }


    private static void testDepthLinearization()
    {
        float near = 0.05F;
        float far = 1000F;
        Matrix4f proj = new Matrix4f().setPerspective((float) Math.toRadians(70D), 16F / 9F, near, far);

        float linearNear = SubtitleEffectMath.linearizeDepth(0F, proj.m22(), proj.m32());
        float linearFar = SubtitleEffectMath.linearizeDepth(1F, proj.m22(), proj.m32());

        check(Math.abs(linearNear - near) < 1E-3F, "Depth 0 linearizes to near plane");
        check(Math.abs(linearFar - far) < 0.5F, "Depth 1 linearizes to far plane");
    }


    private static void testClipSerializationAndApply()
    {
        SubtitleClip clip = new SubtitleClip();

        clip.title.set("Orbit FX");
        clip.duration.set(60);
        clip.transitionIn.set(SubtitleTransitionType.TYPEWRITER.ordinal());
        clip.transitionOut.set(SubtitleTransitionType.BLUR_FOCUS.ordinal());
        clip.transitionInDuration.set(15F);
        clip.transitionOutDuration.set(12F);
        clip.transitionDistance.set(120F);
        clip.motionType.set(SubtitleMotionType.WAVE.ordinal());
        clip.motionAmplitude.set(6F);
        clip.motionSpeed.set(1.5F);
        clip.motionFrequency.set(0.75F);
        clip.styleType.set(SubtitleStyleType.NEON.ordinal());
        clip.styleIntensity.set(1.8F);
        clip.styleSpeed.set(2.0F);
        clip.blurAmount.set(2.5F);
        clip.behindObject.set(true);
        clip.behindDepth.set(14F);
        clip.behindUseTrackDepth.set(true);
        clip.behindDepthBias.set(0.4F);
        clip.behindSoftness.set(0.2F);
        clip.trackEnabled.set(true);
        clip.trackMode.set(SubtitleTrackMode.WORLD_POINT.ordinal());
        clip.trackTarget.set("actor_1");
        clip.trackGroup.set("head");
        clip.trackOffset.set(new Point(1D, 2.5D, -3D));
        clip.trackScaleByDistance.set(true);
        clip.trackReferenceDistance.set(12F);

        BaseType data = clip.toData();
        SubtitleClip restored = new SubtitleClip();

        restored.fromData(data);

        check(restored.transitionIn.get() == SubtitleTransitionType.TYPEWRITER.ordinal(), "transitionIn roundtrips");
        check(restored.transitionOut.get() == SubtitleTransitionType.BLUR_FOCUS.ordinal(), "transitionOut roundtrips");
        check(restored.motionType.get() == SubtitleMotionType.WAVE.ordinal(), "motionType roundtrips");
        check(restored.styleType.get() == SubtitleStyleType.NEON.ordinal(), "styleType roundtrips");
        check(restored.behindObject.get(), "behindObject roundtrips");
        check(restored.trackEnabled.get(), "trackEnabled roundtrips");
        check(restored.trackMode.get() == SubtitleTrackMode.WORLD_POINT.ordinal(), "trackMode roundtrips");
        check("actor_1".equals(restored.trackTarget.get()), "trackTarget roundtrips");
        check("head".equals(restored.trackGroup.get()), "trackGroup roundtrips");
        check(Math.abs(restored.trackOffset.get().y - 2.5D) < 1E-5D, "trackOffset roundtrips");

        CameraClipContext context = new CameraClipContext();

        context.setup(10, 10, 0.5F, 0);
        restored.apply(context, new Position());

        List<Subtitle> subtitles = SubtitleClip.getSubtitles(context);

        check(subtitles.size() == 1, "applyClip emits subtitle");

        Subtitle sub = subtitles.get(0);

        check(sub.transitionIn == SubtitleTransitionType.TYPEWRITER, "Subtitle receives transitionIn");
        check(sub.motionType == SubtitleMotionType.WAVE, "Subtitle receives motionType");
        check(sub.styleType == SubtitleStyleType.NEON, "Subtitle receives styleType");
        check(sub.behindObject && sub.behindUseTrackDepth, "Subtitle receives depth occlusion settings");
        check(sub.trackEnabled && sub.trackMode == SubtitleTrackMode.WORLD_POINT, "Subtitle receives tracking settings");
    }


    private static void testSpeechGrouper()
    {
        List<Word> words = Arrays.asList(
            new Word("Hello", 0.0F, 0.4F),
            new Word("world!", 0.45F, 0.9F),
            new Word("Welcome", 1.0F, 1.4F),
            new Word("to", 1.45F, 1.6F),
            new Word("Orbit", 2.5F, 3.0F)
        );

        List<SubtitleSpeechGrouper.Cue> grouped = SubtitleSpeechGrouper.group(words, 20, 5, 0.6F);

        check(grouped.size() == 3, "Grouper splits on sentence punctuation and pause gap");
        check("Hello world!".equals(grouped.get(0).text()), "First cue joins sentence words");
        check(grouped.get(0).tick() == 20, "First cue starts at audioStartTick");
        check("Welcome to".equals(grouped.get(1).text()), "Second cue splits before long pause");
        check("Orbit".equals(grouped.get(2).text()), "Third cue starts after pause");

        List<SubtitleSpeechGrouper.Cue> wordByWord = SubtitleSpeechGrouper.group(words, 0, 1, 0.6F);

        check(wordByWord.size() == 5, "Word-by-word mode emits one cue per word");

        SubtitleClip template = new SubtitleClip();

        template.styleType.set(SubtitleStyleType.NEON.ordinal());
        template.motionType.set(SubtitleMotionType.BOUNCE.ordinal());

        SubtitleClip generated = SubtitleSpeechGrouper.createSubtitleClip(grouped.get(0), 4, template);

        check("Hello world!".equals(generated.title.get()), "Generated clip has cue text");
        check(generated.layer.get() == 4, "Generated clip uses target layer");
        check(generated.styleType.get() == SubtitleStyleType.NEON.ordinal(), "Generated clip inherits template style");
        check(generated.motionType.get() == SubtitleMotionType.BOUNCE.ordinal(), "Generated clip inherits template motion");
    }


    private static void testImageVideoTrackingAndCensorForm()
    {
        ImageClip imageClip = new ImageClip();

        imageClip.trackEnabled.set(true);
        imageClip.trackMode.set(SubtitleTrackMode.WORLD_POINT.ordinal());
        imageClip.trackTarget.set("actor_2");
        imageClip.trackGroup.set("head");
        imageClip.trackOffset.set(new Point(2D, 3D, 4D));
        imageClip.trackScaleByDistance.set(true);
        imageClip.trackReferenceDistance.set(10F);
        imageClip.behindObject.set(true);
        imageClip.behindDepth.set(6F);

        ImageClip restoredImage = new ImageClip();

        restoredImage.fromData(imageClip.toData());
        check(restoredImage.trackEnabled.get(), "ImageClip trackEnabled roundtrips");
        check("head".equals(restoredImage.trackGroup.get()), "ImageClip trackGroup roundtrips");
        check(restoredImage.behindObject.get() && Math.abs(restoredImage.behindDepth.get() - 6F) < 1E-4F, "ImageClip behindObject roundtrips");

        CameraClipContext ctx = new CameraClipContext();

        ctx.setup(0, 0, 0F, 0);
        restoredImage.apply(ctx, new Position());

        List<ImageOverlay> overlays = ImageClip.getImages(ctx);

        check(overlays.size() == 1 && overlays.get(0).trackEnabled && overlays.get(0).behindObject, "ImageOverlay receives tracking and depth occlusion state");

        VideoClip videoClip = new VideoClip();

        videoClip.trackEnabled.set(true);
        videoClip.trackTarget.set("actor_3");
        videoClip.trackScaleByDistance.set(true);
        videoClip.behindObject.set(true);
        videoClip.behindDepth.set(8F);

        VideoClip restoredVideo = new VideoClip();

        restoredVideo.fromData(videoClip.toData());
        check(restoredVideo.trackEnabled.get() && "actor_3".equals(restoredVideo.trackTarget.get()), "VideoClip tracking roundtrips");
        check(restoredVideo.behindObject.get() && Math.abs(restoredVideo.behindDepth.get() - 8F) < 1E-4F, "VideoClip behindObject roundtrips");

        CensorForm censor = new CensorForm();

        censor.mode.set(CensorForm.MODE_BLUR);
        censor.shape.set(CensorForm.SHAPE_CIRCLE);
        censor.billboard.set(false);
        censor.strength.set(24F);
        censor.width.set(1.5F);
        censor.height.set(0.75F);

        check(censor.get("mode") == censor.mode, "CensorForm registers mode value");
        check(censor.get("shape") == censor.shape, "CensorForm registers shape value");
        check(censor.get("billboard") == censor.billboard, "CensorForm registers billboard value");
        check(censor.get("strength") == censor.strength, "CensorForm registers strength value");
        check(censor.get("width") == censor.width && censor.get("height") == censor.height, "CensorForm registers size values");
        check(censor.get("texture") == censor.texture, "CensorForm registers custom texture value");
        check(censor.mode.get() == CensorForm.MODE_BLUR, "CensorForm mode updates");
        check(censor.shape.get() == CensorForm.SHAPE_CIRCLE, "CensorForm shape updates");
        check(!censor.billboard.get(), "CensorForm billboard updates");
        check(Math.abs(censor.strength.get() - 24F) < 1E-4F, "CensorForm strength updates");
    }


    private static void testDofFocusClip()
    {
        DofFocusState.reset();
        check(!DofFocusState.isActive(), "DofFocusState starts inactive");
        check(Math.abs(DofFocusState.getFocusX() - 0.5F) < 1E-5F, "Default focus X is 0.5");

        DofFocusClip clip = new DofFocusClip();

        clip.point.set(new Point(0.25D, 0.75D, 0D));
        clip.smoothing.set(0.3D);

        DofFocusClip restored = new DofFocusClip();

        restored.fromData(clip.toData());
        check(Math.abs(restored.point.get().x - 0.25D) < 1E-5D, "DofFocusClip point X roundtrips");
        check(Math.abs(restored.point.get().y - 0.75D) < 1E-5D, "DofFocusClip point Y roundtrips");
        check(Math.abs(restored.smoothing.get() - 0.3D) < 1E-5D, "DofFocusClip smoothing roundtrips");

        CameraClipContext ctx = new CameraClipContext();

        ctx.setup(0, 0, 0F, 0);
        restored.apply(ctx, new Position());

        check(DofFocusState.isActive(), "DofFocusClip activates DofFocusState");
        check(Math.abs(DofFocusState.getFocusX() - 0.25F) < 1E-4F, "DofFocusState receives focus X");
        check(Math.abs(DofFocusState.getFocusY() - 0.75F) < 1E-4F, "DofFocusState receives focus Y");
        check(Math.abs(DofFocusState.getFocusUvY() - 0.25F) < 1E-4F, "DofFocusState flips Y for GL UV");
        check(Math.abs(DofFocusState.getSmoothing() - 0.3F) < 1E-4F, "DofFocusState receives smoothing");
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
