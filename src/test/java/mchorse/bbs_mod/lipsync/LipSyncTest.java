package mchorse.bbs_mod.lipsync;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.client.editor.TrackCategories;
import mchorse.bbs_mod.api.client.editor.TrackCategory;
import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.tracks.TrackCatalog;
import mchorse.bbs_mod.film.replays.tracks.TrackDescriptor;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.lipsync.audio.AudioExtractor;
import mchorse.bbs_mod.lipsync.bake.KeyframeBaker;
import mchorse.bbs_mod.lipsync.bake.LipSyncEvaluator;
import mchorse.bbs_mod.lipsync.bake.MouthProfile;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.bake.PoseLibrary;
import mchorse.bbs_mod.lipsync.mcp.BbsLipSyncMcpTools;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.model.ModelStore;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.lipsync.model.Word;
import mchorse.bbs_mod.lipsync.phonemes.LetterMap;
import mchorse.bbs_mod.lipsync.phonemes.TextSpeech;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.lipsync.phonemes.VisemeTimeline;
import mchorse.bbs_mod.lipsync.settings.ValueModelManager;
import mchorse.bbs_mod.lipsync.settings.ValueSpeechLanguage;
import mchorse.bbs_mod.lipsync.settings.ValueTimingPreset;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.ExternalAssetsSourcePack;
import mchorse.bbs_mod.resources.packs.InternalAssetsSourcePack;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import sun.misc.Unsafe;

/**
 * Headless verification suite for BBS Orbit native lip sync core, audio, and baking.
 */
public class LipSyncTest
{
    public static void main(String[] args) throws Exception
    {
        testLetterMapAndDigits();
        testLanguagesJsonAndScriptFallback();
        testWhisperParsingAndProgress();
        testWavGeneration();
        testVisemeTimelineAndTextSpeech();
        testBundledScriptResource();
        testAudioExtractorResampling();
        testKeyframeBakerCurvesAndPreservation();
        testLipSyncTargetGuardsAndBodyParts();
        testDedicatedLipSyncTrackAndEvaluator();
        testLipSyncSettingsAndTextPlan();
        testModelStoreManifestAndLocalReadiness();
        testMouthProfileSidecarAndMcpPayloads();
        testLipSyncJobRetentionAndStartGuard();
        testLocalizationBundles();

        System.out.println("LipSyncTest passed.");
    }


    private static void testLetterMapAndDigits() throws Exception
    {
        LetterMap idMap = LetterMap.fromJson("id", LipSyncTest::readLetterResource);

        int[] digits = idMap.letters("123");
        StringBuilder sb = new StringBuilder();

        for (int cp : digits)
        {
            sb.appendCodePoint(cp);
        }

        assertEquals("satuduatiga", sb.toString(), "Indonesian digit expansion");
        assertEquals(Viseme.A, idMap.viseme('a'), "Indonesian a");
        assertEquals(Viseme.EE, idMap.viseme('e'), "Indonesian e");
        assertEquals(Viseme.U, idMap.viseme('w'), "Indonesian w");
        assertEquals(Viseme.B, idMap.viseme('m'), "Indonesian m");

        LetterMap ruMap = LetterMap.fromJson("ru", LipSyncTest::readLetterResource);

        assertEquals(Viseme.O, ruMap.viseme('о'), "Russian o");
        assertEquals(Viseme.F, ruMap.viseme('в'), "Russian v");
    }


    private static void testLanguagesJsonAndScriptFallback() throws Exception
    {
        String json = readAssetText("languages.json");
        List<Language> languages = Languages.fromJson(json);

        assertTrue(!languages.isEmpty(), "languages.json must not be empty");
        assertEquals("auto", languages.get(0).code(), "first language must be auto");
        assertTrue(languages.get(0).isAuto(), "auto entry must report isAuto");

        assertEquals("tiny", WhisperRecognizer.modelName(0), "model 0");
        assertEquals("base", WhisperRecognizer.modelName(1), "model 1");
        assertEquals("small", WhisperRecognizer.modelName(2), "model 2");
        assertEquals("medium", WhisperRecognizer.modelName(3), "model 3");
        assertEquals("large-v3-turbo", WhisperRecognizer.modelName(4), "model 4");

        LetterMap cyrillicFallback = Languages.resolveLetterMap(
            "auto",
            "bg",
            List.of(new Word("здравей", 0F, 0.5F)),
            languages,
            (id) ->
            {
                try
                {
                    return LetterMap.fromJson(id, LipSyncTest::readLetterResource);
                }
                catch (Exception e)
                {
                    return null;
                }
            }
        );

        assertEquals(Viseme.A, cyrillicFallback.viseme('а'), "Unknown Slavic language should fall back to cyrillic table");

        LetterMap latinFallback = Languages.resolveLetterMap(
            "auto",
            "ms",
            List.of(new Word("selamat", 0F, 0.5F)),
            languages,
            (id) ->
            {
                try
                {
                    return LetterMap.fromJson(id, LipSyncTest::readLetterResource);
                }
                catch (Exception e)
                {
                    return null;
                }
            }
        );

        assertEquals(Viseme.B, latinFallback.viseme('m'), "Unknown Latin language should fall back to latin table");
    }


    private static void testWhisperParsingAndProgress()
    {
        String sample = "{\"language\": \"id\", \"result\": [{\"word\": \"halo\", \"start\": 0.12, \"end\": 0.45}, {\"word\": \"teman\", \"start\": 0.50, \"end\": 0.85}]}";
        WhisperRecognizer.Result result = WhisperRecognizer.parse(sample);

        assertEquals("id", result.language(), "detected language");
        assertEquals(2, result.words().size(), "word count");
        assertEquals("halo", result.words().get(0).text(), "word 0");
        assertTrue(Math.abs(result.words().get(0).start() - 0.12F) < 0.001F, "word 0 start");

        WhisperRecognizer.Result empty = WhisperRecognizer.parse("{\"result\": [{\"word\": \"\", \"start\": 0.1, \"end\": 0.5}, {\"word\": \"bad\", \"start\": 0.5, \"end\": 0.1}]}");

        assertEquals(0, empty.words().size(), "empty and reversed words skipped");
        assertEquals(42, WhisperRecognizer.parseProgress("PROGRESS:42"), "valid progress");
        assertEquals(100, WhisperRecognizer.parseProgress("PROGRESS:150"), "clamped progress");
        assertEquals(-1, WhisperRecognizer.parseProgress("INFO: loading"), "non-progress line");
    }


    private static void testWavGeneration() throws Exception
    {
        File temp = File.createTempFile("lipsync_wav_", ".wav");

        temp.deleteOnExit();

        try
        {
            float[] samples = new float[WhisperRecognizer.SAMPLE_RATE];

            for (int i = 0; i < samples.length; i++)
            {
                samples[i] = (float) Math.sin(2D * Math.PI * 440D * i / WhisperRecognizer.SAMPLE_RATE);
            }

            WhisperRecognizer.writeWav(temp, samples, WhisperRecognizer.SAMPLE_RATE);

            assertEquals(32044L, temp.length(), "1s 16kHz mono PCM WAV byte length");

            try (InputStream in = new FileInputStream(temp))
            {
                byte[] header = new byte[12];

                assertEquals(12, in.read(header), "WAV header length");
                assertEquals("RIFF", new String(header, 0, 4, StandardCharsets.US_ASCII), "RIFF");
                assertEquals("WAVE", new String(header, 8, 4, StandardCharsets.US_ASCII), "WAVE");
            }
        }
        finally
        {
            temp.delete();
        }
    }


    private static void testVisemeTimelineAndTextSpeech() throws Exception
    {
        LetterMap map = LetterMap.fromJson("id", LipSyncTest::readLetterResource);
        List<Word> words = TextSpeech.words("halo rek", map, 1F);

        assertEquals(2, words.size(), "text speech word count");

        List<VisemeTimeline.Segment> segments = VisemeTimeline.segments(words, map, 1F, 10F, 4F);

        assertTrue(VisemeTimeline.hasSpeech(segments), "segments have speech");

        int ticks = (int) Math.ceil(segments.get(segments.size() - 1).end() * VisemeTimeline.TPS) + 1;
        List<VisemeTimeline.Key> keys = VisemeTimeline.keys(segments, 0, ticks, 1F);

        assertTrue(!keys.isEmpty(), "viseme keys generated");
    }


    private static void testBundledScriptResource() throws Exception
    {
        String content = readAssetText("scripts/transcribe_whisper.py");

        assertTrue(content != null && !content.isEmpty(), "transcribe_whisper.py must exist on classpath");
        assertTrue(content.contains("--download"), "script supports --download");
        assertTrue(content.contains("--download_root"), "script supports --download_root");
        assertTrue(content.contains("--local_files_only"), "script supports --local_files_only");
        assertTrue(content.contains("load_pcm16_wav"), "script decodes PCM16 WAV via stdlib wave + numpy instead of PyAV");
        assertTrue(content.contains("resolve_device_and_compute"), "script auto-selects CPU int8 when CUDA is absent");
        assertTrue(content.contains("PROGRESS:"), "script emits PROGRESS");
    }


    private static void testAudioExtractorResampling() throws Exception
    {
        int sampleRate = 48000;
        int frames = sampleRate;
        byte[] pcm = new byte[frames * 4];

        for (int f = 0; f < frames; f++)
        {
            short val = (short) (Math.sin(2D * Math.PI * 440D * f / sampleRate) * 16000D);
            int idx = f * 4;

            pcm[idx] = (byte) (val & 0xff);
            pcm[idx + 1] = (byte) ((val >> 8) & 0xff);
            pcm[idx + 2] = pcm[idx];
            pcm[idx + 3] = pcm[idx + 1];
        }

        Wave wave = new Wave(1, 2, sampleRate, 16, pcm);
        float[] extracted = AudioExtractor.resample(wave, 0, 10);

        assertEquals(8000, extracted.length, "10 ticks (0.5s) at 16kHz must produce 8000 samples");

        float peak = 0F;

        for (float s : extracted)
        {
            peak = Math.max(peak, Math.abs(s));
        }

        assertTrue(peak > 0.1F && peak <= 1F, "Downsampled audio must preserve signal amplitude");
    }


    private static void testKeyframeBakerCurvesAndPreservation()
    {
        LipSyncSettings.keyframeCurve = new ValueInt("curve", LipSyncSettings.CURVE_CONSTANT);

        FormProperties properties = new FormProperties("properties");
        KeyframeChannel<Double> channel = new KeyframeChannel<>("test", KeyframeFactories.DOUBLE);

        properties.add(channel);

        MouthRig<Double> rig = new MouthRig<>()
        {
            @Override
            public boolean isUsable()
            {
                return true;
            }


            @Override
            public Double value(Viseme viseme)
            {
                return (double) viseme.ordinal();
            }


            @Override
            public boolean isSmooth()
            {
                return true;
            }


            @Override
            public String source()
            {
                return "test";
            }
        };

        int userIdx = channel.insert(12F, 99D);

        channel.get(userIdx).getStyle().setColor(Color.rgb(0x112233));

        List<VisemeTimeline.Key> keys = List.of(
            new VisemeTimeline.Key(Viseme.A, 10F, false),
            new VisemeTimeline.Key(Viseme.A, 15F, true),
            new VisemeTimeline.Key(Viseme.IDLE, 18F, false)
        );

        int written = KeyframeBaker.bake(properties, channel, rig, keys, 10, 20);

        assertEquals(3, written, "Should bake 3 viseme keyframes");
        assertEquals(4, channel.getKeyframes().size(), "User keyframe must be preserved alongside 3 baked keys");
        assertEquals(Interpolations.CONST, channel.get(0).getInterpolation().getInterp(), "Constant curve mode");
        assertEquals(KeyframeShape.DIAMOND, channel.get(2).getStyle().getShape(), "Hold frame uses diamond shape");

        LipSyncSettings.keyframeCurve.set(LipSyncSettings.CURVE_SMOOTH);
        int rebaked = KeyframeBaker.bake(properties, channel, rig, List.of(new VisemeTimeline.Key(Viseme.O, 10F, false)), 10, 20);

        assertEquals(1, rebaked, "Re-bake replaces only viseme-colored keyframes");
        assertEquals(2, channel.getKeyframes().size(), "User keyframe still preserved after re-bake");
        assertEquals(Interpolations.SINE_INOUT, channel.get(0).getInterpolation().getInterp(), "Smooth curve mode");

        LipSyncSettings.keyframeCurve.set(LipSyncSettings.CURVE_LINEAR);
        channel.removeAll();
        KeyframeBaker.insert(channel, rig, new VisemeTimeline.Key(Viseme.U, 5F, false), 5F);

        assertEquals(Interpolations.LINEAR, channel.get(0).getInterpolation().getInterp(), "Linear curve mode");
        LipSyncSettings.keyframeCurve = null;
    }


    private static void testLipSyncTargetGuardsAndBodyParts() throws Exception
    {
        AssetProvider provider = new AssetProvider();

        provider.register(new InternalAssetsSourcePack(Link.ASSETS, "assets/bbs/assets", BBSModClient.class));
        Bundled.setProvider(provider);

        try
        {
            assertEquals(null, LipSyncTarget.of(null), "Null sheet returns null");

            UIKeyframeSheet nullChannelSheet = new UIKeyframeSheet("empty", null, 0, null, null);

            assertEquals(null, LipSyncTarget.of(nullChannelSheet), "Null channel sheet returns null");

            PoseLibrary mouthPoses = PoseLibrary.of("player/mouth");

            assertTrue(mouthPoses.isUsable(), "Bundled player/mouth rig must have usable viseme poses");
            assertTrue(mouthPoses.value(Viseme.A) != null, "player/mouth must resolve viseme A pose");

            ModelForm model = new ModelForm();

            model.model.set("player/mouth");

            KeyframeChannel<Pose> poseChannel = new KeyframeChannel<>("pose", KeyframeFactories.POSE);
            UIKeyframeSheet poseSheet = new UIKeyframeSheet("pose", null, 0, poseChannel, model.pose);
            LipSyncTarget poseTarget = LipSyncTarget.of(List.of(poseSheet), poseSheet);

            assertTrue(poseTarget != null && !poseTarget.textures(), "Model pose sheet resolves to non-texture target");
            assertEquals(poseChannel, poseTarget.channel(), "Model pose target keeps pose channel");

            BillboardForm billboard = new BillboardForm();
            KeyframeChannel<Link> texChannel = new KeyframeChannel<>("texture", KeyframeFactories.LINK);
            UIKeyframeSheet texSheet = new UIKeyframeSheet("texture", null, 0, texChannel, billboard.texture);
            LipSyncTarget texTarget = LipSyncTarget.of(List.of(texSheet), texSheet);

            assertTrue(texTarget != null && texTarget.textures(), "Billboard texture sheet resolves to texture target");
            assertEquals(texChannel, texTarget.channel(), "Billboard texture target keeps texture channel");

            KeyframeChannel<Double> otherChannel = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);
            UIKeyframeSheet otherSheet = new UIKeyframeSheet("x", null, 0, otherChannel, null);

            assertEquals(null, LipSyncTarget.of(otherSheet), "Non-pose/non-texture track returns null");

            FormProperties props = new FormProperties("properties");
            ModelForm parentForm = new ModelForm();
            BodyPart part = allocateBodyPart(model);

            parentForm.parts.addBodyPart(part);

            String partId = part.getId();
            LipSyncTarget nestedAuto = LipSyncTarget.resolve(parentForm, props, null);
            LipSyncTarget nestedDirect = LipSyncTarget.resolve(parentForm, props, partId);

            assertTrue(nestedAuto != null && nestedAuto.form() == model, "Blank formPath resolves nested BodyPart mouth");
            assertTrue(nestedDirect != null && nestedDirect.form() == model, "Exact BodyPart formPath resolves nested mouth");
            assertEquals(partId + "/lipsync", nestedAuto.channel().getId(), "Headless resolve targets dedicated lipsync track");
            assertEquals(null, LipSyncTarget.resolve(parentForm, props, "missing_part"), "Missing formPath must return null");
            assertEquals(null, LipSyncTarget.resolve(parentForm, props, partId + "/missing"), "Missing nested segment must return null");
            assertEquals(null, LipSyncTarget.resolve(parentForm, props, "/" + partId), "Leading slash invalid formPath must return null");
        }
        finally
        {
            Bundled.setProvider(null);
        }
    }


    private static void testDedicatedLipSyncTrackAndEvaluator() throws Exception
    {
        AssetProvider provider = new AssetProvider();

        provider.register(new InternalAssetsSourcePack(Link.ASSETS, "assets/bbs/assets", BBSModClient.class));
        Bundled.setProvider(provider);
        LipSyncEvaluator.invalidateCache();

        try
        {
            assertEquals(TrackCategory.POSE, TrackCategories.categoryOf(TrackId.property("", FormProperties.LIPSYNC_PROPERTY), true), "lipsync track lands in POSE category");

            ModelForm mouth = new ModelForm();
            FormProperties props = new FormProperties("properties");

            assertTrue(mouth.get(FormProperties.LIPSYNC_PROPERTY) == mouth.lipsync, "ModelForm registers visible lipsync property");
            assertTrue(mouth.lipsync.isVisible(), "lipsync property is visible for timeline catalog");

            List<TrackDescriptor> raw = List.of(
                new TrackDescriptor(TrackId.property("", "transform"), null, mouth, null, null, 0, mouth.transform),
                new TrackDescriptor(TrackId.property("", "color"), null, mouth, null, null, 0, mouth.color),
                new TrackDescriptor(TrackId.property("", FormProperties.POSE_PROPERTY), null, mouth, null, null, 0, mouth.pose),
                new TrackDescriptor(TrackId.property("", FormProperties.LIPSYNC_PROPERTY), null, mouth, null, null, 0, mouth.lipsync)
            );
            List<TrackDescriptor> ordered = TrackCatalog.ordered(raw);

            mouth.model.set("player/mouth");
            int poseIdx = -1;
            int transformIdx = -1;
            int lipsyncIdx = -1;

            for (int i = 0; i < ordered.size(); i++)
            {
                String subject = ordered.get(i).id().subject();

                if ("pose".equals(subject))
                {
                    poseIdx = i;
                }
                else if ("transform".equals(subject))
                {
                    transformIdx = i;
                }
                else if (FormProperties.LIPSYNC_PROPERTY.equals(subject))
                {
                    lipsyncIdx = i;
                }
            }

            assertTrue(poseIdx >= 0 && transformIdx > poseIdx, "Pose precedes Transform in TrackCatalog");
            assertEquals(transformIdx + 1, lipsyncIdx, "Lip Sync track sits immediately under Pose and Transform");

            KeyframeChannel<String> lipSyncChannel = props.getOrCreate(mouth, TrackId.property("", FormProperties.LIPSYNC_PROPERTY));
            KeyframeChannel<Pose> poseChannel = props.getOrCreate(mouth, TrackId.property("", FormProperties.POSE_PROPERTY));
            UIKeyframeSheet poseSheet = new UIKeyframeSheet("pose", null, 0, poseChannel, mouth.pose);
            UIKeyframeSheet lipSyncSheet = new UIKeyframeSheet("lipsync", null, 0, lipSyncChannel, mouth.lipsync);

            LipSyncTarget directTarget = LipSyncTarget.of(List.of(poseSheet, lipSyncSheet), lipSyncSheet);
            LipSyncTarget fromPoseTarget = LipSyncTarget.of(List.of(poseSheet, lipSyncSheet), poseSheet);

            assertEquals(lipSyncChannel, directTarget.channel(), "Direct lipsync sheet uses lipsync channel");
            assertEquals(lipSyncChannel, fromPoseTarget.channel(), "Pose sheet routes to sibling lipsync channel when present");

            LipSyncSettings.keyframeCurve = new ValueInt("curve", LipSyncSettings.CURVE_LINEAR);

            MouthRig<Pose> mouthRig = PoseLibrary.of("player/mouth");
            List<VisemeTimeline.Key> keys = List.of(
                new VisemeTimeline.Key(Viseme.IDLE, 0F, true),
                new VisemeTimeline.Key(Viseme.A, 10F, false)
            );
            int written = KeyframeBaker.bake((BaseValue) null, lipSyncChannel, (MouthRig) mouthRig, keys, 0, 20);

            assertEquals(2, written, "KeyframeBaker writes 2 viseme ID keyframes onto string lipsync track");
            assertEquals("idle", lipSyncChannel.get(0).getValue(), "First baked keyframe stores idle viseme id");
            assertEquals("a", lipSyncChannel.get(1).getValue(), "Second baked keyframe stores a viseme id");
            assertTrue(poseChannel.isEmpty(), "Main pose track remains untouched after lipsync bake");

            props.applyProperties(mouth, 5F, 1F);
            assertEquals("idle", mouth.lipsync.get(), "Runtime value at tick 5 is idle");
            assertEquals("a", mouth.lipsyncNext, "Next viseme at tick 5 is a");
            assertTrue(Math.abs(mouth.lipsyncBlend - 0.5F) < 0.01F, "Linear blend factor at midpoint is 0.5");
            assertTrue(LipSyncEvaluator.resolvePose(mouth) != null, "LipSyncEvaluator resolves blended pose at midpoint");

            props.resetProperties(mouth);
            assertEquals("", mouth.lipsync.get(), "Reset clears runtime lipsync value");
            assertEquals(null, LipSyncEvaluator.resolvePose(mouth), "Empty lipsync value bypasses pose override");

            ModelForm parentActor = new ModelForm();
            BodyPart mouthPart = allocateBodyPart(mouth);

            parentActor.parts.addBodyPart(mouthPart);
            parentActor.lipsync.set("a");
            assertTrue(LipSyncEvaluator.resolvePose(mouth) != null, "Nested mouth inherits parent actor lipsync viseme");
            parentActor.lipsync.set("");
        }
        finally
        {
            LipSyncSettings.keyframeCurve = null;
            LipSyncEvaluator.invalidateCache();
            Bundled.setProvider(null);
        }
    }


    private static void testLipSyncSettingsAndTextPlan() throws Exception
    {
        ensureMockL10n();

        AssetProvider provider = new AssetProvider();
        File tempSettings = File.createTempFile("lipsync_settings_", ".json");
        File tempLipsyncDir = Files.createTempDirectory("lipsync_dir_").toFile();

        tempSettings.deleteOnExit();
        tempLipsyncDir.deleteOnExit();
        provider.register(new InternalAssetsSourcePack(Link.ASSETS, "assets/bbs/assets", BBSModClient.class));
        Bundled.setProvider(provider);
        Bundled.setFolder(tempLipsyncDir);

        try
        {
            SettingsBuilder builder = new SettingsBuilder(Icons.VOICE, "lipsync", tempSettings);

            LipSyncSettings.register(builder);

            assertTrue(LipSyncSettings.language instanceof ValueSpeechLanguage, "language must be ValueSpeechLanguage");
            assertEquals("auto", LipSyncSettings.language(), "default language must be auto");
            assertEquals(LipSyncSettings.MODEL_BASE, LipSyncSettings.modelSize(), "default model size must be base");
            assertEquals(LipSyncSettings.CURVE_CONSTANT, LipSyncSettings.keyframeCurve(), "default curve must be constant");
            assertTrue(LipSyncSettings.manageModels instanceof ValueModelManager, "manage_models must be ValueModelManager");
            assertTrue(LipSyncSettings.timingPreset instanceof ValueTimingPreset, "preset must be ValueTimingPreset");
            assertTrue(!LipSyncSettings.textSpeed.isVisible(), "text_speed must stay invisible");

            ValueTimingPreset.Preset.FAST.apply();
            assertEquals(ValueTimingPreset.Preset.FAST, ValueTimingPreset.current(), "FAST preset should match sliders");
            LipSyncSettings.minPause.set(22F);
            assertEquals(null, ValueTimingPreset.current(), "Custom slider value should return null preset");
            ValueTimingPreset.Preset.NORMAL.apply();

            TextLipSync.Plan plan = TextLipSync.plan("Halo teman!", 1F, new TextLipSync.Tables());

            assertTrue(plan.hasSpeech(), "TextLipSync.plan should skip auto empty letters and generate speech");
            assertTrue(plan.ticks() > 0, "TextLipSync.plan should compute positive tick duration");

            File extractedScript = WhisperRecognizer.ensureScript();

            assertTrue(extractedScript.isFile(), "WhisperRecognizer.ensureScript must extract script file");
        }
        finally
        {
            Bundled.setProvider(null);
            Bundled.setFolder(null);
            tempSettings.delete();
        }
    }


    private static void ensureMockL10n() throws Exception
    {
        if (BBSModClient.getL10n() != null)
        {
            return;
        }

        Field f = Unsafe.class.getDeclaredField("theUnsafe");

        f.setAccessible(true);

        Unsafe unsafe = (Unsafe) f.get(null);
        L10n mockL10n = (L10n) unsafe.allocateInstance(L10n.class);
        Field stringsField = L10n.class.getDeclaredField("strings");

        stringsField.setAccessible(true);
        stringsField.set(mockL10n, new HashMap<>());

        Field l10nField = BBSModClient.class.getDeclaredField("l10n");

        l10nField.setAccessible(true);
        l10nField.set(null, mockL10n);
    }


    private static void testMouthProfileSidecarAndMcpPayloads() throws Exception
    {
        File tempAssets = Files.createTempDirectory("lipsync_profile_").toFile();
        File tempLipsyncDir = Files.createTempDirectory("lipsync_mcp_").toFile();
        AssetProvider provider = new AssetProvider();

        tempAssets.deleteOnExit();
        tempLipsyncDir.deleteOnExit();
        provider.register(new InternalAssetsSourcePack(Link.ASSETS, "assets/bbs/assets", BBSModClient.class));
        provider.register(new ExternalAssetsSourcePack(Link.ASSETS, tempAssets).providesFiles());
        Bundled.setProvider(provider);
        Bundled.setFolder(tempLipsyncDir);

        try
        {
            MouthProfile.setPose("demo_mouth", Viseme.A, "smile_a");

            Map<Viseme, String> poses = MouthProfile.poses("demo_mouth");

            assertEquals("smile_a", poses.get(Viseme.A), "MouthProfile pose override roundtrip");

            MouthProfile.setPose("demo_mouth", Viseme.A, "");
            assertTrue(MouthProfile.poses("demo_mouth").isEmpty(), "Clearing pose override leaves empty poses");

            Link closed = Link.assets("textures/mouth/idle.png");
            Link open = Link.assets("textures/mouth/a.png");

            MouthProfile.setTexture(closed, Viseme.A, open);

            Map<Viseme, Link> textures = MouthProfile.textures(closed);

            assertEquals(open, textures.get(Viseme.A), "MouthProfile texture override roundtrip");

            MouthProfile.setTexture(closed, Viseme.A, null);
            assertTrue(MouthProfile.textures(closed).isEmpty(), "Clearing texture override leaves empty textures");

            WhisperRecognizer.resetCache();

            JsonObject status = BbsLipSyncMcpTools.getStatusPayload();

            assertTrue(status.has("available"), "MCP status payload has available");
            assertTrue(status.has("pythonFound"), "MCP status payload has pythonFound");
            assertTrue(status.has("venvReady"), "MCP status payload has venvReady");
            assertTrue(status.has("runtimeInstallState"), "MCP status payload has runtimeInstallState");
            assertTrue(status.has("modelsFolder"), "MCP status payload has modelsFolder");
            assertTrue(status.has("modelDownloaded"), "MCP status payload has modelDownloaded");
            assertTrue(status.has("modelDownloadState"), "MCP status payload has modelDownloadState");
            assertEquals("auto", status.get("language").getAsString(), "MCP status reports language");
            assertEquals("base", status.get("modelSize").getAsString(), "MCP status reports modelSize");

            JsonObject catalogue = BbsLipSyncMcpTools.listLanguagesAndModels();
            JsonArray langs = catalogue.getAsJsonArray("languages");
            JsonArray models = catalogue.getAsJsonArray("models");

            assertTrue(langs.size() >= 25, "MCP languages list populated");
            assertEquals("auto", langs.get(0).getAsJsonObject().get("code").getAsString(), "First MCP language is auto");
            assertEquals(5, models.size(), "MCP lists all 5 Whisper model sizes");
            assertEquals("large-v3-turbo", models.get(4).getAsJsonObject().get("name").getAsString(), "Model 4 matches large-v3-turbo");
            assertEquals("mobiuslabsgmbh/faster-whisper-large-v3-turbo", models.get(4).getAsJsonObject().get("repo").getAsString(), "Model 4 reports HF repo");
            assertTrue(models.get(4).getAsJsonObject().has("downloaded"), "Model entry reports downloaded flag");

            boolean rejectedInvalidModel = false;

            try
            {
                BbsLipSyncMcpTools.parseModelSize(new JsonPrimitive("invalid-model"));
            }
            catch (IllegalArgumentException expected)
            {
                rejectedInvalidModel = true;
            }

            assertTrue(rejectedInvalidModel, "Invalid Whisper modelSize throws IllegalArgumentException");

            LipSyncSettings.pythonPath.set("/nonexistent/bbs_lipsync_python");

            WhisperRecognizer.Status missingPy = WhisperRecognizer.checkStatus();

            assertTrue(!missingPy.available() && !missingPy.pythonFound(), "Setting pythonPath invalidates Whisper cache and reports missing Python");
        }
        finally
        {
            LipSyncSettings.pythonPath.set("");
            WhisperRecognizer.resetCache();
            Bundled.setProvider(null);
            Bundled.setFolder(null);
        }
    }


    private static void testLipSyncJobRetentionAndStartGuard() throws Exception
    {
        File tempLipsyncDir = Files.createTempDirectory("lipsync_job_").toFile();
        AssetProvider provider = new AssetProvider();

        tempLipsyncDir.deleteOnExit();
        provider.register(new InternalAssetsSourcePack(Link.ASSETS, "assets/bbs/assets", BBSModClient.class));
        Bundled.setProvider(provider);
        Bundled.setFolder(tempLipsyncDir);

        KeyframeChannel<Pose> channel = new KeyframeChannel<>("pose", KeyframeFactories.POSE);
        LipSyncJob first = new LipSyncJob(null, channel, null, "auto", "base", null, 0, 0, 20, null, null);
        LipSyncJob second = new LipSyncJob(null, channel, null, "auto", "base", null, 0, 0, 20, null, null);

        Field currentField = LipSyncJob.class.getDeclaredField("current");
        Field latestField = LipSyncJob.class.getDeclaredField("latest");
        Field stageField = LipSyncJob.class.getDeclaredField("stage");
        Field finishedAtField = LipSyncJob.class.getDeclaredField("finishedAt");
        Field writtenField = LipSyncJob.class.getDeclaredField("written");

        currentField.setAccessible(true);
        latestField.setAccessible(true);
        stageField.setAccessible(true);
        finishedAtField.setAccessible(true);
        writtenField.setAccessible(true);

        try
        {
            currentField.set(null, first);
            latestField.set(null, first);
            stageField.set(first, LipSyncJob.Stage.RECOGNIZING);

            assertTrue(LipSyncJob.isBusy(), "Running job marks LipSyncJob busy");
            assertTrue(!second.start(), "Concurrent start() must fail while another job is running");

            stageField.set(first, LipSyncJob.Stage.DONE);
            writtenField.setInt(first, 14);
            finishedAtField.setLong(first, System.currentTimeMillis() - 10000L);

            assertEquals(null, LipSyncJob.current(), "Timeline current() expires after linger window");
            assertEquals(first, LipSyncJob.latest(), "MCP latest() retains finished job past linger window");

            JsonObject status = BbsLipSyncMcpTools.getStatusPayload();

            assertTrue(status.has("job"), "MCP status retains finished job after timeline linger");
            assertEquals("done", status.getAsJsonObject("job").get("stage").getAsString(), "Retained job stage");
            assertEquals(14, status.getAsJsonObject("job").get("written").getAsInt(), "Retained job written count");
        }
        finally
        {
            currentField.set(null, null);
            latestField.set(null, null);
            Bundled.setProvider(null);
            Bundled.setFolder(null);
        }
    }


    private static BodyPart allocateBodyPart(ModelForm child) throws Exception
    {
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");

        unsafeField.setAccessible(true);

        Unsafe unsafe = (Unsafe) unsafeField.get(null);
        BodyPart part = (BodyPart) unsafe.allocateInstance(BodyPart.class);
        Field visibleField = BaseValue.class.getDeclaredField("visible");
        Field childrenField = ValueGroup.class.getDeclaredField("children");
        Field formField = BodyPart.class.getDeclaredField("form");

        visibleField.setAccessible(true);
        childrenField.setAccessible(true);
        formField.setAccessible(true);
        visibleField.setBoolean(part, true);
        childrenField.set(part, new LinkedHashMap<>());
        formField.set(part, child);
        child.setParent(part);

        return part;
    }


    private static void testModelStoreManifestAndLocalReadiness() throws Exception
    {
        String sampleTree = "["
            + "{\"type\":\"file\",\"path\":\"README.md\",\"size\":1024},"
            + "{\"type\":\"file\",\"path\":\"config.json\",\"size\":2048},"
            + "{\"type\":\"file\",\"path\":\"model.bin\",\"size\":134,\"lfs\":{\"size\":145000000}},"
            + "{\"type\":\"file\",\"path\":\"tokenizer.json\",\"size\":2400000},"
            + "{\"type\":\"file\",\"path\":\"vocabulary.json\",\"size\":512000},"
            + "{\"type\":\"file\",\"path\":\"preprocessor_config.json\",\"size\":340},"
            + "{\"type\":\"file\",\"path\":\"../evil.bin\",\"size\":99},"
            + "{\"type\":\"directory\",\"path\":\"subdir\"}"
            + "]";

        List<ModelStore.RemoteFile> files = ModelStore.parseTreeManifest(sampleTree);

        assertEquals(5, files.size(), "Manifest filters strictly to faster-whisper model files");
        assertEquals(145000000L, files.get(1).size(), "LFS size overrides git pointer size");
        assertTrue(!ModelStore.isModelFile("../evil.bin"), "Path traversal must be rejected");
        assertTrue(!ModelStore.isModelFile("sub/model.bin"), "Nested path must be rejected");
        assertEquals("large-v3-turbo", ModelStore.normalizeModelName("turbo"), "turbo normalizes to large-v3-turbo");
        assertEquals("Systran/faster-whisper-base", ModelStore.spec(LipSyncSettings.MODEL_BASE).repoId(), "base spec repo");

        File tempDir = Files.createTempDirectory("lipsync_model_store_").toFile();

        tempDir.deleteOnExit();
        Bundled.setFolder(tempDir);

        try
        {
            ModelStore.Spec base = ModelStore.spec(LipSyncSettings.MODEL_BASE);
            File modelDir = ModelStore.dir(base);

            assertTrue(!ModelStore.isDownloaded(base), "Missing model directory is not downloaded");
            assertTrue(modelDir.mkdirs(), "Create test model directory");

            Files.writeString(new File(modelDir, "config.json").toPath(), "{}", StandardCharsets.UTF_8);
            Files.write(new File(modelDir, "model.bin").toPath(), new byte[] {1, 2, 3, 4});
            assertTrue(!ModelStore.isDownloaded(base), "Model missing vocabulary file is not ready");

            Files.writeString(new File(modelDir, "vocabulary.txt").toPath(), "a\nb\n", StandardCharsets.UTF_8);
            assertTrue(ModelStore.isDownloaded(base), "Model with model.bin + config.json + vocabulary.txt is ready");
            assertTrue(ModelStore.delete(base), "delete() removes downloaded model folder");
            assertTrue(!ModelStore.isDownloaded(base), "Deleted model is no longer downloaded");
        }
        finally
        {
            Bundled.setFolder(null);
        }

        LetterMap jaMap = LetterMap.fromJson("ja", LipSyncTest::readLetterResource);

        assertEquals(Viseme.A, jaMap.viseme('あ'), "Japanese hiragana あ -> A");
        assertEquals(Viseme.O, jaMap.viseme('こ'), "Japanese hiragana こ -> O");
        assertEquals(Viseme.B, jaMap.viseme('ん'), "Japanese hiragana ん -> B");
        assertEquals(Viseme.U, jaMap.viseme('ク'), "Japanese katakana ク -> U");
    }


    private static void testLocalizationBundles() throws Exception
    {
        for (String locale : List.of("en_us", "id_id", "ru_ru"))
        {
            String raw = readResourceText("/assets/bbs/assets/strings/" + locale + ".json");

            assertTrue(raw != null && !raw.isEmpty(), "Missing locale file " + locale);

            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();

            assertTrue(obj.has("lipsync.config.title"), locale + " missing lipsync.config.title");
            assertTrue(obj.has("lipsync.config.speech.manage_models"), locale + " missing manage_models key");
            assertTrue(obj.has("lipsync.ui.track"), locale + " missing lipsync.ui.track");
            assertTrue(obj.has("lipsync.ui.panel.shapes"), locale + " missing lipsync.ui.panel.shapes");
            assertTrue(obj.has("lipsync.ui.model.title"), locale + " missing lipsync.ui.model.title");
            assertTrue(obj.has("lipsync.ui.model.install"), locale + " missing lipsync.ui.model.install");
            assertTrue(obj.has("lipsync.ui.model.whisper_missing_runtime"), locale + " missing lipsync.ui.model.whisper_missing_runtime");
            assertTrue(obj.has("lipsync.ui.no_model.open_settings"), locale + " missing lipsync.ui.no_model.open_settings");
            assertTrue(!obj.has("lipsync.ui.no_runtime.title"), locale + " should not keep orphaned no_runtime keys");
            assertTrue(!obj.has("lipsync.ui.no_model.title"), locale + " should not keep orphaned no_model keys");
            assertTrue(obj.has("lipsync.ui.size.gb"), locale + " missing lipsync.ui.size.gb");
            assertTrue(!obj.has("lipsync.ui.setup.title"), locale + " should not keep obsolete setup keys");
            assertTrue(!obj.has("bbs_lip_sync.config.title"), locale + " should not have legacy addon prefix");
        }
    }


    private static String readResourceText(String classpath)
    {
        try (InputStream stream = LipSyncTest.class.getResourceAsStream(classpath))
        {
            if (stream != null)
            {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        catch (Exception ignored)
        {
        }

        return null;
    }


    private static String readLetterResource(String id)
    {
        return readAssetText("letters/" + id + ".json");
    }


    private static String readAssetText(String relativePath)
    {
        try (InputStream stream = LipSyncTest.class.getResourceAsStream("/assets/bbs/assets/lipsync/" + relativePath))
        {
            if (stream != null)
            {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        catch (Exception ignored)
        {
        }

        try
        {
            return Files.readString(new File("src/client/resources/assets/bbs/assets/lipsync/" + relativePath).toPath(), StandardCharsets.UTF_8);
        }
        catch (Exception e)
        {
            return null;
        }
    }


    private static void assertEquals(Object expected, Object actual, String message)
    {
        if (expected == null ? actual != null : !expected.equals(actual))
        {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }


    private static void assertTrue(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
