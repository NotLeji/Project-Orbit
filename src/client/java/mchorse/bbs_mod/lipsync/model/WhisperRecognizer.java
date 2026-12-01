package mchorse.bbs_mod.lipsync.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.LipSyncException;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * Unified faster-whisper speech recognition worker invoked over Python subprocesses.
 */
public class WhisperRecognizer
{
    public static final int SAMPLE_RATE = 16000;
    public static final String PIP_INSTALL_COMMAND = "pip install faster-whisper";

    private static final String SCRIPT_RESOURCE = "scripts/transcribe_whisper.py";
    private static final String SCRIPT_CLASSPATH_FALLBACK = "/assets/bbs/assets/lipsync/scripts/transcribe_whisper.py";
    private static final String PROGRESS_PREFIX = "PROGRESS:";
    private static final long STATUS_CACHE_MS = 10000L;

    private static final String[] MODEL_NAMES =
    {
        "tiny",
        "base",
        "small",
        "medium",
        "large-v3-turbo"
    };

    private static final int[] MODEL_SIZES_MB = {75, 145, 465, 1500, 1600};
    private static final Object STATUS_LOCK = new Object();

    private static volatile Status cachedStatus;
    private static volatile long lastCheckTime;


    public static String modelName(int sizeIndex)
    {
        if (sizeIndex < 0 || sizeIndex >= MODEL_NAMES.length)
        {
            return MODEL_NAMES[LipSyncSettings.MODEL_BASE];
        }

        return MODEL_NAMES[sizeIndex];
    }


    public static int modelSizeMb(int sizeIndex)
    {
        if (sizeIndex < 0 || sizeIndex >= MODEL_SIZES_MB.length)
        {
            return MODEL_SIZES_MB[LipSyncSettings.MODEL_BASE];
        }

        return MODEL_SIZES_MB[sizeIndex];
    }


    public static File modelsFolder()
    {
        return new File(Bundled.folder(), "models");
    }


    public static String findPython()
    {
        String configured = LipSyncSettings.pythonPath();

        if (configured != null && !configured.trim().isEmpty())
        {
            return configured.trim();
        }

        String[] candidates = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")
            ? new String[] {"python", "py", "python3"}
            : new String[] {"python3", "python"};

        for (String candidate : candidates)
        {
            if (isPythonExecutable(candidate))
            {
                return candidate;
            }
        }

        return null;
    }


    private static boolean isPythonExecutable(String command)
    {
        try
        {
            Process process = new ProcessBuilder(command, "--version").start();

            if (!process.waitFor(2, TimeUnit.SECONDS))
            {
                process.destroyForcibly();

                return false;
            }

            return process.exitValue() == 0;
        }
        catch (Exception e)
        {
            return false;
        }
    }


    public static Status checkStatus()
    {
        synchronized (STATUS_LOCK)
        {
            long now = System.currentTimeMillis();
            Status cached = cachedStatus;

            if (cached != null && (now - lastCheckTime) < STATUS_CACHE_MS)
            {
                return cached;
            }

            Status fresh = probeStatus();

            cachedStatus = fresh;
            lastCheckTime = now;

            return fresh;
        }
    }


    public static boolean isAvailable()
    {
        return checkStatus().available();
    }


    public static void resetCache()
    {
        cachedStatus = null;
        lastCheckTime = 0L;
    }


    private static Status probeStatus()
    {
        String configured = LipSyncSettings.pythonPath();
        boolean hasConfigured = configured != null && !configured.trim().isEmpty();
        String python = hasConfigured ? configured.trim() : findPython();

        if (python == null || (hasConfigured && !isPythonExecutable(python)))
        {
            return new Status(false, false, python == null ? "" : python, "Python executable not found");
        }

        try
        {
            File script = ensureScript();
            Process process = new ProcessBuilder(python, script.getAbsolutePath(), "--check").start();
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);

            if (!finished)
            {
                process.destroyForcibly();

                return new Status(false, true, python, "Timed out checking faster-whisper");
            }

            if (process.exitValue() == 0)
            {
                return new Status(true, true, python, "OK");
            }

            String err = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8).trim();

            return new Status(false, true, python, err.isEmpty() ? "faster-whisper not installed" : err);
        }
        catch (Exception e)
        {
            return new Status(false, true, python, String.valueOf(e.getMessage()));
        }
    }


    /**
     * Extracts {@code transcribe_whisper.py} to {@code config/bbs/lipsync/scripts/}.
     */
    public static synchronized File ensureScript() throws IOException
    {
        File scriptsDir = new File(Bundled.folder(), "scripts");
        File scriptFile = new File(scriptsDir, "transcribe_whisper.py");
        String content = null;

        scriptsDir.mkdirs();

        try
        {
            content = Bundled.read(SCRIPT_RESOURCE);
        }
        catch (Throwable ignored)
        {
        }

        if (content == null || content.isEmpty())
        {
            try (InputStream stream = WhisperRecognizer.class.getResourceAsStream(SCRIPT_CLASSPATH_FALLBACK))
            {
                if (stream != null)
                {
                    content = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }

        if (content != null && !content.isEmpty())
        {
            boolean same = scriptFile.isFile() && content.equals(Files.readString(scriptFile.toPath(), StandardCharsets.UTF_8));

            if (!same)
            {
                Files.writeString(scriptFile.toPath(), content, StandardCharsets.UTF_8);
            }
        }
        else if (!scriptFile.exists())
        {
            throw new IOException("Missing script resource: " + SCRIPT_RESOURCE);
        }

        return scriptFile;
    }


    /**
     * Pre-downloads the specified CTranslate2 Whisper model into {@code config/bbs/lipsync/models}.
     */
    public static boolean downloadModel(String modelName, IntConsumer progress, BooleanSupplier cancelled) throws Exception
    {
        if (cancelled != null && cancelled.getAsBoolean())
        {
            return false;
        }

        File script = ensureScript();
        String python = requirePython();
        File modelsDir = modelsFolder();

        modelsDir.mkdirs();

        List<String> command = List.of(
            python,
            script.getAbsolutePath(),
            "--download",
            "--model", normalizeModelName(modelName),
            "--download_root", modelsDir.getAbsolutePath()
        );

        String stdout = runPythonProcess(command, progress, cancelled);

        return stdout != null;
    }


    /**
     * Transcribes 16 kHz mono samples via faster-whisper and returns detected language plus words.
     */
    public static Result recognize(
        float[] samples,
        String language,
        String modelName,
        IntConsumer progress,
        BooleanSupplier cancelled
    ) throws Exception
    {
        if (cancelled != null && cancelled.getAsBoolean())
        {
            return null;
        }

        File script = ensureScript();
        String python = requirePython();
        File modelsDir = modelsFolder();
        File tempWav = File.createTempFile("bbs_whisper_", ".wav");

        modelsDir.mkdirs();
        tempWav.deleteOnExit();

        try
        {
            if (progress != null)
            {
                progress.accept(2);
            }

            writeWav(tempWav, samples, SAMPLE_RATE);

            if (cancelled != null && cancelled.getAsBoolean())
            {
                return null;
            }

            List<String> command = new ArrayList<>();

            command.add(python);
            command.add(script.getAbsolutePath());
            command.add("--audio");
            command.add(tempWav.getAbsolutePath());
            command.add("--model");
            command.add(normalizeModelName(modelName));
            command.add("--download_root");
            command.add(modelsDir.getAbsolutePath());

            if (language != null && !language.isBlank() && !Language.AUTO_CODE.equalsIgnoreCase(language.trim()))
            {
                command.add("--language");
                command.add(language.trim());
            }

            String stdout = runPythonProcess(command, progress, cancelled);

            if (stdout == null)
            {
                return null;
            }

            Result parsed = parse(stdout);

            if (progress != null)
            {
                progress.accept(100);
            }

            return parsed;
        }
        finally
        {
            tempWav.delete();
        }
    }


    private static String requirePython() throws LipSyncException
    {
        String python = findPython();

        if (python == null || python.isBlank())
        {
            throw new LipSyncException(LipSyncKeys.ERROR_WHISPER_MISSING.format("Python not found"), null);
        }

        return python;
    }


    private static String runPythonProcess(List<String> command, IntConsumer progress, BooleanSupplier cancelled) throws Exception
    {
        Process process = new ProcessBuilder(command).start();
        StringBuilder stdout = new StringBuilder();
        StringBuilder stderr = new StringBuilder();

        Thread outThread = new Thread(() -> readStream(process.getInputStream(), stdout, null), "BBS-Whisper-Out");
        Thread errThread = new Thread(() -> readStream(process.getErrorStream(), stderr, progress), "BBS-Whisper-Err");

        outThread.setDaemon(true);
        errThread.setDaemon(true);
        outThread.start();
        errThread.start();

        while (process.isAlive())
        {
            if (cancelled != null && cancelled.getAsBoolean())
            {
                process.destroyForcibly();

                return null;
            }

            process.waitFor(100, TimeUnit.MILLISECONDS);
        }

        outThread.join(2000L);
        errThread.join(2000L);

        int exitCode = process.exitValue();

        if (exitCode != 0)
        {
            String err = stderr.toString().trim();

            if (err.contains("faster-whisper not installed"))
            {
                throw new LipSyncException(LipSyncKeys.ERROR_WHISPER_MISSING.format(err.isEmpty() ? "ModuleNotFoundError" : err), null);
            }

            throw new LipSyncException(LipSyncKeys.ERROR_GENERIC.format("Whisper exit code " + exitCode + ": " + err), null);
        }

        return stdout.toString();
    }


    private static void readStream(InputStream stream, StringBuilder buffer, IntConsumer progress)
    {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8)))
        {
            String line;

            while ((line = reader.readLine()) != null)
            {
                int pct = progress == null ? -1 : parseProgress(line);

                if (pct >= 0)
                {
                    progress.accept(pct);
                }
                else
                {
                    buffer.append(line).append('\n');
                }
            }
        }
        catch (IOException ignored)
        {
        }
    }


    /**
     * Parses {@code PROGRESS:<0..100>} lines emitted on stderr, or returns {@code -1}.
     */
    public static int parseProgress(String line)
    {
        if (line == null)
        {
            return -1;
        }

        String trimmed = line.trim();

        if (!trimmed.startsWith(PROGRESS_PREFIX))
        {
            return -1;
        }

        try
        {
            int parsed = Integer.parseInt(trimmed.substring(PROGRESS_PREFIX.length()).trim());

            return Math.max(0, Math.min(100, parsed));
        }
        catch (NumberFormatException e)
        {
            return -1;
        }
    }


    /**
     * Parses Whisper worker JSON output {@code {"language": ..., "result": [{"word", "start", "end"}]}}.
     */
    public static Result parse(String json)
    {
        List<Word> words = new ArrayList<>();
        String language = "";

        if (json == null || json.isBlank())
        {
            return new Result(language, words);
        }

        JsonElement root = JsonParser.parseString(json);

        if (!root.isJsonObject())
        {
            return new Result(language, words);
        }

        JsonObject obj = root.getAsJsonObject();

        if (obj.has("language") && !obj.get("language").isJsonNull())
        {
            language = obj.get("language").getAsString().trim().toLowerCase(Locale.ROOT);
        }

        if (!obj.has("result") || !obj.get("result").isJsonArray())
        {
            return new Result(language, words);
        }

        JsonArray result = obj.getAsJsonArray("result");

        for (JsonElement element : result)
        {
            JsonObject wordObj = element.getAsJsonObject();
            String text = wordObj.has("word") ? wordObj.get("word").getAsString().trim() : "";
            float start = wordObj.get("start").getAsFloat();
            float end = wordObj.get("end").getAsFloat();

            if (!text.isEmpty() && end > start)
            {
                words.add(new Word(text, start, end));
            }
        }

        return new Result(language, Collections.unmodifiableList(words));
    }


    public static String normalizeModelName(String name)
    {
        if (name == null || name.isBlank())
        {
            return MODEL_NAMES[LipSyncSettings.MODEL_BASE];
        }

        String lower = name.trim().toLowerCase(Locale.ROOT);

        if (lower.contains("tiny"))
        {
            return "tiny";
        }

        if (lower.contains("base"))
        {
            return "base";
        }

        if (lower.contains("small"))
        {
            return "small";
        }

        if (lower.contains("medium"))
        {
            return "medium";
        }

        if (lower.contains("large"))
        {
            return "large-v3-turbo";
        }

        return name.trim();
    }


    /**
     * Writes 16-bit PCM mono WAV samples at the requested sample rate.
     */
    public static void writeWav(File file, float[] samples, int sampleRate) throws IOException
    {
        int numSamples = samples.length;
        int dataSize = numSamples * 2;
        int totalSize = 36 + dataSize;

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file))))
        {
            out.writeBytes("RIFF");
            out.writeInt(Integer.reverseBytes(totalSize));
            out.writeBytes("WAVE");

            out.writeBytes("fmt ");
            out.writeInt(Integer.reverseBytes(16));
            out.writeShort(Short.reverseBytes((short) 1));
            out.writeShort(Short.reverseBytes((short) 1));
            out.writeInt(Integer.reverseBytes(sampleRate));
            out.writeInt(Integer.reverseBytes(sampleRate * 2));
            out.writeShort(Short.reverseBytes((short) 2));
            out.writeShort(Short.reverseBytes((short) 16));

            out.writeBytes("data");
            out.writeInt(Integer.reverseBytes(dataSize));

            for (float sample : samples)
            {
                float clamped = Math.max(-1F, Math.min(1F, sample));
                short val = (short) (clamped * 32767F);

                out.writeShort(Short.reverseBytes(val));
            }
        }
    }


    public record Result(String language, List<Word> words)
    {}


    public record Status(boolean available, boolean pythonFound, String python, String message)
    {}
}
