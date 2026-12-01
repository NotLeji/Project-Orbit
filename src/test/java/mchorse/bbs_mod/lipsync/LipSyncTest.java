package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.lipsync.model.Word;
import mchorse.bbs_mod.lipsync.phonemes.LetterMap;
import mchorse.bbs_mod.lipsync.phonemes.TextSpeech;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.lipsync.phonemes.VisemeTimeline;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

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
        assertTrue(content.contains("PROGRESS:"), "script emits PROGRESS");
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
