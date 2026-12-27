package mchorse.bbs_mod.lipsync.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.LipSyncException;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.utils.BBSLog;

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

    private static final Object STATUS_LOCK = new Object();

    private static volatile Status cachedStatus;
    private static volatile long lastCheckTime;
    private static volatile InstallState installState = InstallState.IDLE;
    private static volatile String installMessage = "";
    private static volatile String installError = "";
    private static volatile boolean installCancel;
    private static volatile Process installProcess;


    public static String modelName(int sizeIndex)
    {
        return ModelStore.spec(sizeIndex).name();
    }


    public static int modelSizeMb(int sizeIndex)
    {
        return ModelStore.spec(sizeIndex).megabytes();
    }


    public static File modelsFolder()
    {
        return ModelStore.folder();
    }


    public static File venvDir()
    {
        return new File(Bundled.folder(), "venv");
    }


    public static File venvPython()
    {
        boolean windows = isWindows();

        return new File(venvDir(), windows ? "Scripts/python.exe" : "bin/python");
    }


    private static boolean isWindows()
    {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }


    public static String findUv()
    {
        String home = System.getProperty("user.home", "");
        List<String> candidates = new ArrayList<>();

        candidates.add("uv");

        if (!home.isEmpty())
        {
            if (isWindows())
            {
                candidates.add(new File(home, ".local/bin/uv.exe").getAbsolutePath());
                candidates.add(new File(home, ".cargo/bin/uv.exe").getAbsolutePath());
            }
            else
            {
                candidates.add(new File(home, ".local/bin/uv").getAbsolutePath());
                candidates.add(new File(home, ".cargo/bin/uv").getAbsolutePath());
                candidates.add("/usr/local/bin/uv");
                candidates.add("/usr/bin/uv");
            }
        }

        for (String candidate : candidates)
        {
            if (isCommandExecutable(candidate, "--version"))
            {
                return candidate;
            }
        }

        return null;
    }


    public static String findPython()
    {
        String configured = LipSyncSettings.pythonPath();

        if (configured != null && !configured.trim().isEmpty())
        {
            return configured.trim();
        }

        File managed = venvPython();

        if (managed.isFile() && isPythonExecutable(managed.getAbsolutePath()))
        {
            return managed.getAbsolutePath();
        }

        return findSystemPython();
    }


    public static String findSystemPython()
    {
        String[] candidates = isWindows()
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
        return isCommandExecutable(command, "--version");
    }


    private static boolean isCommandExecutable(String command, String arg)
    {
        try
        {
            Process process = new ProcessBuilder(command, arg).start();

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


    public static InstallState installState()
    {
        return installState;
    }


    public static String installMessage()
    {
        return installMessage;
    }


    public static String installError()
    {
        return installError;
    }


    public static void clearInstallError()
    {
        if (installState == InstallState.ERROR)
        {
            installState = InstallState.IDLE;
            installError = "";
        }
    }


    public static void cancelInstall()
    {
        installCancel = true;

        Process process = installProcess;

        if (process != null)
        {
            process.destroyForcibly();
        }
    }


    /**
     * Installs {@code faster-whisper} into an isolated virtual environment at {@code config/bbs/lipsync/venv}.
     * Uses {@code uv} with Python 3.12 when available (avoids PEP 668 and Python 3.14 wheel gaps),
     * falling back to standard {@code python -m venv} + {@code pip}.
     */
    public static synchronized boolean installRuntime()
    {
        if (installState == InstallState.INSTALLING)
        {
            return false;
        }

        installState = InstallState.INSTALLING;
        installError = "";
        installMessage = "Preparing Python environment...";
        installCancel = false;

        Thread thread = new Thread(WhisperRecognizer::runInstallRuntime, "BBS lipsync runtime install");

        thread.setDaemon(true);
        thread.start();

        return true;
    }


    private static void runInstallRuntime()
    {
        try
        {
            File venv = venvDir();
            File managedPython = venvPython();
            String uv = findUv();

            venv.getParentFile().mkdirs();

            boolean installed = uv != null
                ? installWithUv(venv, managedPython, uv)
                : installWithSystemPython(venv, managedPython);

            if (!installed)
            {
                return;
            }

            installMessage = "Verifying faster-whisper...";
            resetCache();

            Status verified = checkStatus();

            if (!verified.available())
            {
                failInstall(verified.message());

                return;
            }

            installState = InstallState.IDLE;
            installMessage = "";
            installError = "";

            if (ModelStore.state() == ModelStore.State.IDLE
                && ModelStore.isDownloaded(ModelStore.spec(LipSyncSettings.modelSize())))
            {
                ModelStore.fireReady();
            }
        }
        catch (Exception e)
        {
            failInstall(String.valueOf(e.getMessage()));
        }
        finally
        {
            installProcess = null;
        }
    }


    private static boolean installWithUv(File venv, File managedPython, String uv) throws IOException, InterruptedException
    {
        installMessage = "Creating Python 3.12 environment (uv)...";

        int venvExit = runInstallStep(List.of(uv, "venv", "--python", "3.12", "--clear", venv.getAbsolutePath()));

        if (installCancel)
        {
            finishInstallCancelled();

            return false;
        }

        if (venvExit != 0)
        {
            venvExit = runInstallStep(List.of(uv, "venv", "--clear", venv.getAbsolutePath()));
        }

        if (installCancel)
        {
            finishInstallCancelled();

            return false;
        }

        if (venvExit != 0 || !managedPython.isFile())
        {
            failInstall("Could not create virtual environment with uv.");

            return false;
        }

        installMessage = "Installing faster-whisper (uv)...";

        int pipExit = runInstallStep(List.of(uv, "pip", "install", "--python", managedPython.getAbsolutePath(), "faster-whisper"));

        if (installCancel)
        {
            finishInstallCancelled();

            return false;
        }

        if (pipExit != 0)
        {
            String reason = installError.isEmpty() ? "uv pip install faster-whisper failed (exit " + pipExit + ")" : installError;

            BBSLog.warn("LIPSYNC", "WHISPER_INSTALL_FAIL", "step", "uv_pip", "exit", pipExit, "reason", reason);
            failInstall(reason);

            return false;
        }

        return true;
    }


    private static boolean installWithSystemPython(File venv, File managedPython) throws IOException, InterruptedException
    {
        String sysPython = findSystemPython();

        if (sysPython == null)
        {
            String reason = "Python 3.9-3.13 or uv not found on PATH.";

            BBSLog.warn("LIPSYNC", "WHISPER_INSTALL_FAIL", "step", "find_python", "exit", -1, "reason", reason);
            failInstall(reason);

            return false;
        }

        installMessage = "Creating Python virtual environment...";

        int venvExit = runInstallStep(List.of(sysPython, "-m", "venv", venv.getAbsolutePath()));

        if (installCancel)
        {
            finishInstallCancelled();

            return false;
        }

        if (venvExit != 0 || !managedPython.isFile())
        {
            String reason = installError.isEmpty() ? "python -m venv failed (exit " + venvExit + ")" : installError;

            BBSLog.warn("LIPSYNC", "WHISPER_INSTALL_FAIL", "step", "venv", "exit", venvExit, "reason", reason);
            failInstall(reason);

            return false;
        }

        installMessage = "Installing faster-whisper (pip)...";

        int pipExit = runInstallStep(List.of(managedPython.getAbsolutePath(), "-m", "pip", "install", "--upgrade", "faster-whisper"));

        if (installCancel)
        {
            finishInstallCancelled();

            return false;
        }

        if (pipExit != 0)
        {
            String reason = installError.isEmpty() ? "pip install faster-whisper failed (exit " + pipExit + ")" : installError;

            BBSLog.warn("LIPSYNC", "WHISPER_INSTALL_FAIL", "step", "pip", "exit", pipExit, "reason", reason);
            failInstall(reason);

            return false;
        }

        return true;
    }


    private static int runInstallStep(List<String> command) throws IOException, InterruptedException
    {
        ProcessBuilder pb = new ProcessBuilder(command);

        pb.redirectErrorStream(true);

        Process process = pb.start();

        installProcess = process;

        StringBuilder lastError = new StringBuilder();
        Thread reader = new Thread(() ->
        {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)))
            {
                String line;

                while ((line = in.readLine()) != null)
                {
                    String trimmed = line.trim();

                    if (!trimmed.isEmpty())
                    {
                        installMessage = trimmed;
                        lastError.setLength(0);
                        lastError.append(trimmed);
                    }
                }
            }
            catch (IOException ignored)
            {
            }
        }, "BBS-Whisper-Install-Log");

        reader.setDaemon(true);
        reader.start();

        while (process.isAlive())
        {
            if (installCancel)
            {
                process.destroyForcibly();

                return -1;
            }

            process.waitFor(100, TimeUnit.MILLISECONDS);
        }

        reader.join(2000L);

        int exit = process.exitValue();

        if (exit != 0 && lastError.length() > 0)
        {
            installError = lastError.toString();
        }

        return exit;
    }


    private static void finishInstallCancelled()
    {
        installState = InstallState.IDLE;
        installMessage = "";
        installError = "";
    }


    private static void failInstall(String reason)
    {
        installError = reason == null ? "Install failed" : reason;
        installMessage = "";
        installState = InstallState.ERROR;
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


    public static Status cachedStatus()
    {
        return cachedStatus;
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
            boolean finished = process.waitFor(15, TimeUnit.SECONDS);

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
        String normalizedModel = normalizeModelName(modelName);
        File localModelDir = ModelStore.dir(normalizedModel);
        boolean useLocalDir = ModelStore.isModelDirReady(localModelDir);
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
            command.add(useLocalDir ? localModelDir.getAbsolutePath() : normalizedModel);

            if (useLocalDir)
            {
                command.add("--local_files_only");
            }
            else
            {
                command.add("--download_root");
                command.add(modelsDir.getAbsolutePath());
            }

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
        return ModelStore.normalizeModelName(name);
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


    public enum InstallState
    {
        IDLE, INSTALLING, ERROR
    }


    public record Result(String language, List<Word> words)
    {}


    public record Status(boolean available, boolean pythonFound, String python, String message)
    {}
}
