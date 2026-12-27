package mchorse.bbs_mod.lezylight.iris;

import mchorse.bbs_mod.utils.BBSLog;
import org.lwjgl.opengl.GL;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * In-memory Iris shaderpack source patcher serving {@code /lib/lezylight_lights.glsl} and anchored hooks.
 */
public final class PackPatcher
{
    private static final String MODEL_MARKER = "//@LEZY_MODEL@";
    private static final String[] PATCH_FILES = {
        "complementary.lezypatch",
        "iterationrp.lezypatch",
        "eclipse.lezypatch",
        "photon.lezypatch",
        "mellow.lezypatch"
    };

    private static final List<Patch> PATCHES = new ArrayList<>();
    private static boolean loaded;
    private static boolean ssboWarned;
    private static Boolean ssboOverrideForTest;
    private static boolean loggedFirstHook;
    private static String lastPackId = "";
    private static boolean packPatched;
    private static int missingAnchorCountForTest;


    /**
     * Returns whether the currently loaded Iris shaderpack received at least one LezyLight patch.
     */
    public static boolean isCurrentPackPatched()
    {
        return packPatched;
    }


    /**
     * Overrides the SSBO capability check for headless unit verification; pass {@code null} to restore.
     */
    public static void setSsboOverrideForTest(Boolean override)
    {
        ssboOverrideForTest = override;
    }


    /**
     * Returns the count of parsed {@code .lezypatch} definitions after ensuring patches are loaded.
     */
    public static int getLoadedTargetCount()
    {
        ensureLoaded();

        return PATCHES.size();
    }


    /**
     * Returns the number of missing-anchor warnings encountered since the last test reset.
     */
    public static int getMissingAnchorCountForTest()
    {
        return missingAnchorCountForTest;
    }


    /**
     * Resets pack tracking and missing-anchor counters for isolated headless tests.
     */
    public static void resetStateForTest()
    {
        lastPackId = "";
        packPatched = false;
        missingAnchorCountForTest = 0;
    }


    /**
     * Returns virtual GLSL content for injected paths (such as {@code /lib/lezylight_lights.glsl}), or {@code null}.
     */
    public static String serveVirtual(Path path)
    {
        ensureLoaded();
        logFirstHook(path);
        trackPack(path);

        if (!enabled())
        {
            return null;
        }

        String key = normalise(path);

        for (Patch patch : PATCHES)
        {
            if (!appliesTo(patch, path))
            {
                continue;
            }

            for (Map.Entry<String, String> virtual : patch.virtualFiles.entrySet())
            {
                if (key.endsWith(virtual.getKey()))
                {
                    return virtual.getValue();
                }
            }
        }

        return null;
    }


    /**
     * Applies any matching anchored insertions for {@code path} onto {@code source}.
     */
    public static String transform(Path path, String source)
    {
        ensureLoaded();
        trackPack(path);

        if (source == null || !enabled() || source.contains("irlite_lights.glsl"))
        {
            return source;
        }

        String key = normalise(path);
        String result = source;
        int patchedCount = 0;
        int skippedCount = 0;

        for (Patch patch : PATCHES)
        {
            if (!appliesTo(patch, path))
            {
                continue;
            }

            for (Insertion insertion : patch.insertions)
            {
                if (!key.endsWith(insertion.fileSuffix))
                {
                    continue;
                }

                int at = result.indexOf(insertion.anchor);

                if (at < 0)
                {
                    missingAnchorCountForTest++;
                    skippedCount++;
                    BBSLog.warn("LEZYLIGHT", "PACK_PATCH",
                        "packName", IrisCompat.packName(),
                        "file", key,
                        "status", "anchor_missing",
                        "anchor", insertion.anchor);

                    continue;
                }

                int lineEnd = result.indexOf('\n', at);

                if (lineEnd < 0)
                {
                    lineEnd = result.length();
                }

                String tail = lineEnd < result.length() ? result.substring(lineEnd + 1) : "";

                result = result.substring(0, lineEnd + 1) + insertion.body + tail;
                packPatched = true;
                patchedCount++;
            }
        }

        if (patchedCount > 0 || skippedCount > 0)
        {
            BBSLog.info("LEZYLIGHT", "PACK_PATCH",
                "packName", IrisCompat.packName(),
                "file", key,
                "patchedCount", patchedCount,
                "skipped", skippedCount);
        }

        if (packPatched && System.getProperty("lezylight.patch.dump") != null)
        {
            dumpPatchedSource(key, result);
        }

        return result;
    }


    private static void dumpPatchedSource(String key, String result)
    {
        try
        {
            String tag = IrisCompat.packName().replaceAll("[^A-Za-z0-9._-]", "_");
            String fileTag = key.replaceAll("[^A-Za-z0-9._-]", "_");
            Path out = Paths.get("run", "lezylight_dump_" + tag + "__" + fileTag + ".glsl");

            Files.createDirectories(out.getParent());
            Files.write(out, result.getBytes(StandardCharsets.UTF_8));
        }
        catch (Throwable t)
        {
            BBSLog.warn("LEZYLIGHT", "PACK_PATCH",
                "packName", IrisCompat.packName(),
                "status", "dump_fail",
                "err", t);
        }
    }


    private static void trackPack(Path path)
    {
        if (path.getFileSystem() != FileSystems.getDefault())
        {
            String zipId = String.valueOf(path.getFileSystem());

            if (!zipId.equals(lastPackId))
            {
                lastPackId = zipId;
                packPatched = false;
                BBSLog.info("LEZYLIGHT", "PACK_PATCH",
                    "packName", IrisCompat.packName(),
                    "status", "pack_changed",
                    "fs", zipId);
            }

            return;
        }

        String key = normalise(path);
        int at = key.indexOf("shaders");
        String id = path.getFileSystem() + "|" + (at > 0 ? key.substring(0, at) : key);

        if (!id.equals(lastPackId))
        {
            lastPackId = id;
            packPatched = false;
        }
    }


    private static void logFirstHook(Path path)
    {
        if (!loggedFirstHook)
        {
            loggedFirstHook = true;
            BBSLog.info("LEZYLIGHT", "PACK_PATCH",
                "packName", IrisCompat.packName(),
                "status", "hook_active",
                "fs", path.getFileSystem(),
                "path", path);
        }
    }


    private static boolean appliesTo(Patch patch, Path path)
    {
        String fs;

        try
        {
            fs = String.valueOf(path.getFileSystem());
        }
        catch (Throwable ignored)
        {
            BBSLog.warnOnce("lezylight:fs_err:" + IrisCompat.packName(), "LEZYLIGHT", "PACK_PATCH",
                "packName", IrisCompat.packName(),
                "status", "fs_err",
                "err", ignored);
            fs = "";
        }

        String fsLower = fs.toLowerCase(Locale.ROOT);
        String rawLower = path.toString().toLowerCase(Locale.ROOT);
        String nameLower = IrisCompat.packName().toLowerCase(Locale.ROOT);

        /* Skip shaderpacks already patched for the separate IRLite mod to avoid
         * double-injecting SSBO light loops that stall OpenGL 3.2 / iGPU drivers.
         * Check only the current path/filesystem (not IrisCompat.packName(), which
         * still holds the previous pack while Iris is loading a newly selected one). */
        if (fsLower.contains("irlight") || rawLower.contains("irlight"))
        {
            return false;
        }

        String targetLower = patch.target.toLowerCase(Locale.ROOT);

        if (fsLower.contains(targetLower) || rawLower.contains(targetLower))
        {
            return true;
        }

        return !nameLower.isEmpty() && nameLower.contains(targetLower);
    }


    private static boolean enabled()
    {
        if (ssboOverrideForTest != null)
        {
            return ssboOverrideForTest;
        }

        boolean supported = PackLightUploader.isSupported();

        if (!supported && !ssboWarned)
        {
            ssboWarned = true;
            BBSLog.warn("LEZYLIGHT", "PACK_PATCH",
                "packName", IrisCompat.packName(),
                "status", "ssbo_disabled",
                "skipped", PATCH_FILES.length);
        }

        return supported;
    }


    private static String normalise(Path path)
    {
        return path.toString().replace('\\', '/');
    }


    private static void ensureLoaded()
    {
        if (loaded)
        {
            return;
        }

        loaded = true;

        String sharedBody = buildSharedBody();

        for (String name : PATCH_FILES)
        {
            try (InputStream in = PackPatcher.class.getResourceAsStream("/assets/bbs/shaders/lezylight/patches/" + name))
            {
                if (in == null)
                {
                    BBSLog.warn("LEZYLIGHT", "PACK_PATCH",
                        "packName", IrisCompat.packName(),
                        "status", "bundled_missing",
                        "file", name);

                    continue;
                }

                Patch patch = parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));

                if (sharedBody != null)
                {
                    patch.virtualFiles.put("/lib/lezylight_lights.glsl", sharedBody);
                }

                PATCHES.add(patch);
                BBSLog.info("LEZYLIGHT", "PACK_PATCH",
                    "status", "loaded",
                    "file", name,
                    "target", patch.target);
            }
            catch (Throwable t)
            {
                BBSLog.error("LEZYLIGHT", "PACK_PATCH", t,
                    "status", "load_fail",
                    "file", name);
            }
        }
    }


    private static String buildSharedBody()
    {
        String prelude = readResource("/assets/bbs/shaders/lezylight/patches/lezylight_lights.glsl");
        String model = readResource("/assets/bbs/shaders/include/lezylight_model.glsl");

        if (prelude == null || model == null)
        {
            BBSLog.error("LEZYLIGHT", "PACK_PATCH",
                "status", "shared_source_missing",
                "adapter", prelude == null ? "MISSING" : "ok",
                "model", model == null ? "MISSING" : "ok");

            return null;
        }

        int at = prelude.indexOf(MODEL_MARKER);

        if (at < 0)
        {
            BBSLog.error("LEZYLIGHT", "PACK_PATCH",
                "status", "marker_missing",
                "marker", MODEL_MARKER);

            return null;
        }

        int lineEnd = prelude.indexOf('\n', at);
        String tail = lineEnd < 0 ? "" : prelude.substring(lineEnd + 1);
        String sep = model.endsWith("\n") ? "" : "\n";
        String sharedBody = prelude.substring(0, at) + model + sep + tail;

        if (System.getProperty("lezylight.outline.debug") != null)
        {
            sharedBody = "#define LEZY_OUTLINE_DEBUG 1\n" + sharedBody;
        }

        if (System.getProperty("lezylight.shadow.gatedebug") != null)
        {
            sharedBody = "#define LEZY_ACTOR_GATE_DEBUG 1\n" + sharedBody;
        }

        return sharedBody;
    }


    private static String readResource(String path)
    {
        try (InputStream in = PackPatcher.class.getResourceAsStream(path))
        {
            if (in == null)
            {
                return null;
            }

            StringBuilder out = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;

            while ((line = reader.readLine()) != null)
            {
                out.append(line).append('\n');
            }

            return out.toString();
        }
        catch (Throwable t)
        {
            BBSLog.error("LEZYLIGHT", "PACK_PATCH", t,
                "status", "resource_read_fail",
                "path", path);

            return null;
        }
    }


    private static Patch parse(BufferedReader reader) throws Exception
    {
        Patch patch = new Patch();
        String currentFile = null;
        String line;

        while ((line = reader.readLine()) != null)
        {
            if (line.startsWith("#") || line.isBlank())
            {
                continue;
            }

            if (line.startsWith("@target "))
            {
                patch.target = line.substring(8).trim();
            }
            else if (line.startsWith("@virtual "))
            {
                patch.virtualFiles.put(line.substring(9).trim(), readBlock(reader));
            }
            else if (line.startsWith("@patch "))
            {
                currentFile = line.substring(7).trim();
            }
            else if (line.startsWith("@after "))
            {
                Insertion insertion = new Insertion();

                insertion.fileSuffix = currentFile;
                insertion.anchor = line.substring(7);
                insertion.body = readBlock(reader);
                patch.insertions.add(insertion);
            }
        }

        return patch;
    }


    private static String readBlock(BufferedReader reader) throws Exception
    {
        StringBuilder body = new StringBuilder();
        String line;

        while ((line = reader.readLine()) != null && !line.equals("<<<"))
        {}

        while ((line = reader.readLine()) != null && !line.equals(">>>"))
        {
            body.append(line).append('\n');
        }

        return body.toString();
    }


    private PackPatcher()
    {}


    private static class Insertion
    {
        String fileSuffix;
        String anchor;
        String body;
    }


    private static class Patch
    {
        final Map<String, String> virtualFiles = new HashMap<>();
        final List<Insertion> insertions = new ArrayList<>();

        String target = "";
    }
}
