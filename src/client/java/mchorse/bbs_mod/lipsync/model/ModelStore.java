package mchorse.bbs_mod.lipsync.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Where {@code faster-whisper} CTranslate2 models live on disk and how they get there.
 * Each model is stored under {@code config/bbs/lipsync/models/<model>/}; a download queries
 * the official HuggingFace repository manifest, streams the required model files with live
 * byte/speed progress into a staging folder, verifies completeness, and moves it atomically.
 * One download runs at a time.
 */
public class ModelStore
{
    private static final String USER_AGENT = "bbs-orbit-lipsync";
    private static final String HF_BASE = "https://huggingface.co";
    private static final String HF_API_BASE = "https://huggingface.co/api/models";

    private static final Spec[] SPECS =
    {
        new Spec("tiny", "Systran/faster-whisper-tiny", 75),
        new Spec("base", "Systran/faster-whisper-base", 145),
        new Spec("small", "Systran/faster-whisper-small", 465),
        new Spec("medium", "Systran/faster-whisper-medium", 1500),
        new Spec("large-v3-turbo", "mobiuslabsgmbh/faster-whisper-large-v3-turbo", 1600)
    };

    private static volatile State state = State.IDLE;
    private static volatile Error error;
    private static volatile Spec target;
    private static volatile long received;
    private static volatile long total = -1L;
    private static volatile long speed;
    private static volatile boolean cancel;

    /**
     * The one action waiting for a model to become ready; a newer request replaces an older one.
     */
    private static volatile Runnable onReady;


    public static Spec[] specs()
    {
        return SPECS.clone();
    }


    public static Spec spec(int sizeIndex)
    {
        if (sizeIndex < 0 || sizeIndex >= SPECS.length)
        {
            return SPECS[LipSyncSettings.MODEL_BASE];
        }

        return SPECS[sizeIndex];
    }


    public static Spec spec(String modelName)
    {
        String normalized = normalizeModelName(modelName);

        for (Spec spec : SPECS)
        {
            if (spec.name().equals(normalized))
            {
                return spec;
            }
        }

        return SPECS[LipSyncSettings.MODEL_BASE];
    }


    public static String normalizeModelName(String name)
    {
        if (name == null || name.isBlank())
        {
            return SPECS[LipSyncSettings.MODEL_BASE].name();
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

        if (lower.contains("large") || lower.equals("turbo"))
        {
            return "large-v3-turbo";
        }

        return name.trim();
    }


    public static File folder()
    {
        return new File(Bundled.folder(), "models");
    }


    public static File dir(Spec spec)
    {
        return dir(spec == null ? null : spec.name());
    }


    public static File dir(String modelName)
    {
        return new File(folder(), normalizeModelName(modelName));
    }


    public static boolean isDownloaded(Spec spec)
    {
        return spec != null && isModelDirReady(dir(spec));
    }


    public static boolean isDownloaded(String modelName)
    {
        return modelName != null && !modelName.isBlank() && isModelDirReady(dir(modelName));
    }


    /**
     * Checks whether a local CTranslate2 Whisper model directory contains its required files.
     */
    public static boolean isModelDirReady(File directory)
    {
        if (directory == null || !directory.isDirectory())
        {
            return false;
        }

        File modelBin = new File(directory, "model.bin");
        File configJson = new File(directory, "config.json");
        File vocabTxt = new File(directory, "vocabulary.txt");
        File vocabJson = new File(directory, "vocabulary.json");
        boolean hasVocab = (vocabTxt.isFile() && vocabTxt.length() > 0L) || (vocabJson.isFile() && vocabJson.length() > 0L);

        return modelBin.isFile() && modelBin.length() > 0L
            && configJson.isFile() && configJson.length() > 0L
            && hasVocab;
    }


    /**
     * Returns whether a repository path matches {@code faster-whisper}'s required CTranslate2 file set.
     */
    public static boolean isModelFile(String path)
    {
        if (path == null || path.isBlank() || path.contains("/") || path.contains("\\") || path.contains(".."))
        {
            return false;
        }

        return "config.json".equals(path)
            || "preprocessor_config.json".equals(path)
            || "model.bin".equals(path)
            || "tokenizer.json".equals(path)
            || path.startsWith("vocabulary.");
    }


    /**
     * Parses a HuggingFace {@code /api/models/<repo>/tree/main} JSON response into downloadable model files.
     */
    public static List<RemoteFile> parseTreeManifest(String json)
    {
        if (json == null || json.isBlank())
        {
            return Collections.emptyList();
        }

        JsonElement parsed = JsonParser.parseString(json);

        if (!parsed.isJsonArray())
        {
            return Collections.emptyList();
        }

        JsonArray array = parsed.getAsJsonArray();
        List<RemoteFile> files = new ArrayList<>();

        for (JsonElement element : array)
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            JsonObject obj = element.getAsJsonObject();
            String type = obj.has("type") && !obj.get("type").isJsonNull() ? obj.get("type").getAsString() : "";
            String path = obj.has("path") && !obj.get("path").isJsonNull() ? obj.get("path").getAsString() : "";

            if (!"file".equals(type) || !isModelFile(path))
            {
                continue;
            }

            long size = extractFileSize(obj);

            files.add(new RemoteFile(path, size));
        }

        return Collections.unmodifiableList(files);
    }


    private static long extractFileSize(JsonObject obj)
    {
        if (obj.has("lfs") && obj.get("lfs").isJsonObject())
        {
            JsonObject lfs = obj.getAsJsonObject("lfs");

            if (lfs.has("size") && lfs.get("size").isJsonPrimitive())
            {
                long lfsSize = lfs.get("size").getAsLong();

                if (lfsSize > 0L)
                {
                    return lfsSize;
                }
            }
        }

        if (obj.has("size") && obj.get("size").isJsonPrimitive())
        {
            return obj.get("size").getAsLong();
        }

        return -1L;
    }


    public static State state()
    {
        return state;
    }


    public static Error error()
    {
        return error;
    }


    /**
     * The model currently being downloaded, or the last attempted download target.
     */
    public static Spec target()
    {
        return target;
    }


    public static long received()
    {
        return received;
    }


    /**
     * Combined size of the download in bytes, or {@code -1} while unknown.
     */
    public static long total()
    {
        return total;
    }


    /**
     * Bytes per second averaged over the last second of the download.
     */
    public static long speed()
    {
        return speed;
    }


    /**
     * Runs once on the client thread when a download finishes and runtime is ready; replaces any earlier callback.
     */
    public static void onceReady(Runnable runnable)
    {
        onReady = runnable;
    }


    /**
     * Fires and clears the waiting callback on the client thread.
     */
    public static void fireReady()
    {
        Runnable callback = onReady;

        onReady = null;

        if (callback != null)
        {
            MinecraftClient.getInstance().execute(callback);
        }
    }


    public static void clearReady()
    {
        onReady = null;
    }


    public static synchronized boolean download(Spec spec)
    {
        if (spec == null || state == State.DOWNLOADING || state == State.VERIFYING)
        {
            return false;
        }

        state = State.DOWNLOADING;
        error = null;
        target = spec;
        cancel = false;
        received = 0L;
        total = -1L;
        speed = 0L;

        Thread thread = new Thread(() -> run(spec), "BBS lipsync model download");

        thread.setDaemon(true);
        thread.start();

        return true;
    }


    public static void cancelDownload()
    {
        cancel = true;
    }


    /**
     * Resets a previous error state back to {@link State#IDLE}.
     */
    public static void clearError()
    {
        if (state == State.ERROR)
        {
            state = State.IDLE;
            error = null;
        }
    }


    public static synchronized boolean delete(Spec spec)
    {
        if (spec == null)
        {
            return false;
        }

        if ((state == State.DOWNLOADING || state == State.VERIFYING) && spec.equals(target))
        {
            return false;
        }

        File targetDir = dir(spec);

        if (!targetDir.exists())
        {
            return false;
        }

        deleteTree(targetDir);

        return !targetDir.exists();
    }


    private static void run(Spec spec)
    {
        File temp = new File(folder(), spec.name() + ".tmp");

        try
        {
            folder().mkdirs();
            deleteTree(temp);

            if (!temp.mkdirs() && !temp.isDirectory())
            {
                throw new Failure(Error.DISK, new IOException("Could not create " + temp));
            }

            HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .connectTimeout(Duration.ofSeconds(20))
                .build();

            List<RemoteFile> files = fetchManifest(client, spec);

            if (cancel)
            {
                state = State.IDLE;

                return;
            }

            total = computeTotalBytes(files);
            SpeedTracker tracker = new SpeedTracker();

            for (RemoteFile file : files)
            {
                if (cancel)
                {
                    state = State.IDLE;

                    return;
                }

                fetchFile(client, spec.fileUrl(file.path()), new File(temp, file.path()), file.size(), tracker);
            }

            if (cancel)
            {
                state = State.IDLE;

                return;
            }

            state = State.VERIFYING;
            install(temp, dir(spec));
            state = State.IDLE;
            speed = 0L;

            if (WhisperRecognizer.installState() == WhisperRecognizer.InstallState.IDLE && WhisperRecognizer.isAvailable())
            {
                fireReady();
            }
        }
        catch (Failure e)
        {
            e.printStackTrace();
            fail(e.error);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            fail(Error.NETWORK);
        }
        finally
        {
            deleteTree(temp);
        }
    }


    private static List<RemoteFile> fetchManifest(HttpClient client, Spec spec) throws Failure
    {
        HttpRequest request = HttpRequest.newBuilder(URI.create(spec.treeApiUrl()))
            .header("User-Agent", USER_AGENT)
            .timeout(Duration.ofSeconds(30))
            .build();
        HttpResponse<String> response;

        try
        {
            response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
        catch (Exception e)
        {
            throw new Failure(Error.NETWORK, e);
        }

        if (response.statusCode() != 200)
        {
            throw new Failure(Error.NETWORK, new IOException("HTTP " + response.statusCode() + " fetching manifest"));
        }

        List<RemoteFile> files;

        try
        {
            files = parseTreeManifest(response.body());
        }
        catch (Exception e)
        {
            throw new Failure(Error.CORRUPT, e);
        }

        boolean hasModelBin = false;
        boolean hasConfig = false;

        for (RemoteFile file : files)
        {
            if ("model.bin".equals(file.path()))
            {
                hasModelBin = true;
            }

            if ("config.json".equals(file.path()))
            {
                hasConfig = true;
            }
        }

        if (!hasModelBin || !hasConfig)
        {
            throw new Failure(Error.CORRUPT, new IOException("Incomplete HuggingFace manifest for " + spec.repoId()));
        }

        return files;
    }


    private static long computeTotalBytes(List<RemoteFile> files)
    {
        long sum = 0L;

        for (RemoteFile file : files)
        {
            if (file.size() <= 0L)
            {
                return -1L;
            }

            sum += file.size();
        }

        return sum > 0L ? sum : -1L;
    }


    private static void fetchFile(
        HttpClient client,
        String url,
        File destination,
        long expectedSize,
        SpeedTracker tracker
    ) throws Failure
    {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", USER_AGENT)
            .timeout(Duration.ofHours(6))
            .build();
        HttpResponse<InputStream> response;

        try
        {
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        }
        catch (Exception e)
        {
            throw new Failure(Error.NETWORK, e);
        }

        if (response.statusCode() != 200)
        {
            throw new Failure(Error.NETWORK, new IOException("HTTP " + response.statusCode() + " for " + destination.getName()));
        }

        long headerSize = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
        long targetBytes = headerSize > 0L ? headerSize : expectedSize;
        long fileBytes = 0L;

        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(destination.toPath()))
        {
            byte[] buffer = new byte[1 << 16];

            while (true)
            {
                int read;

                try
                {
                    read = in.read(buffer);
                }
                catch (IOException e)
                {
                    throw new Failure(Error.NETWORK, e);
                }

                if (read <= 0)
                {
                    break;
                }

                if (cancel)
                {
                    return;
                }

                try
                {
                    out.write(buffer, 0, read);
                }
                catch (IOException e)
                {
                    throw new Failure(Error.DISK, e);
                }

                fileBytes += read;
                received += read;
                tracker.record(read);
            }
        }
        catch (Failure e)
        {
            throw e;
        }
        catch (IOException e)
        {
            throw new Failure(Error.DISK, e);
        }

        if (targetBytes > 0L && fileBytes != targetBytes)
        {
            throw new Failure(Error.NETWORK, new IOException("Truncated download for " + destination.getName() + ": " + fileBytes + " of " + targetBytes));
        }
    }


    private static void install(File temp, File destination) throws Failure
    {
        if (!isModelDirReady(temp))
        {
            throw new Failure(Error.CORRUPT, new IOException("Downloaded model is missing required CTranslate2 files"));
        }

        deleteTree(destination);

        try
        {
            Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException e)
        {
            try
            {
                Files.move(temp.toPath(), destination.toPath());
            }
            catch (IOException e2)
            {
                throw new Failure(Error.DISK, e2);
            }
        }
    }


    private static void deleteTree(File folder)
    {
        if (folder == null || !folder.exists())
        {
            return;
        }

        try (Stream<Path> walk = Files.walk(folder.toPath()))
        {
            walk.sorted(Comparator.reverseOrder()).forEach((path) -> path.toFile().delete());
        }
        catch (IOException e)
        {
            e.printStackTrace();
        }
    }


    private static void fail(Error reason)
    {
        error = reason;
        state = State.ERROR;
        speed = 0L;
    }


    public enum State
    {
        IDLE, DOWNLOADING, VERIFYING, ERROR
    }


    public enum Error
    {
        NETWORK, DISK, CORRUPT
    }


    public record Spec(String name, String repoId, int megabytes)
    {
        public String repoUrl()
        {
            return HF_BASE + "/" + this.repoId;
        }


        public String treeApiUrl()
        {
            return HF_API_BASE + "/" + this.repoId + "/tree/main";
        }


        public String fileUrl(String path)
        {
            return HF_BASE + "/" + this.repoId + "/resolve/main/" + path;
        }
    }


    public record RemoteFile(String path, long size)
    {}


    private static class SpeedTracker
    {
        private long windowStart = System.currentTimeMillis();
        private long windowBytes;


        void record(int bytes)
        {
            this.windowBytes += bytes;

            long now = System.currentTimeMillis();

            if (now - this.windowStart >= 1000L)
            {
                speed = this.windowBytes * 1000L / (now - this.windowStart);
                this.windowStart = now;
                this.windowBytes = 0L;
            }
        }
    }


    private static class Failure extends Exception
    {
        final Error error;


        Failure(Error error, Throwable cause)
        {
            super(error.name(), cause);

            this.error = error;
        }
    }
}
