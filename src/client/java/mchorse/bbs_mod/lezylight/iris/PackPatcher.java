package mchorse.bbs_mod.lezylight.iris;

import org.lwjgl.opengl.GL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");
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
    private static Boolean ssboSupported;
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

        if (source == null || !enabled())
        {
            return source;
        }

        String key = normalise(path);
        String result = source;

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
                    LOG.warn("[lezylight] pack patch anchor NOT FOUND in {}: \"{}\"", key, insertion.anchor);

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
                LOG.info("[lezylight] patched {} (anchor \"{}\")", key,
                    insertion.anchor.length() > 40 ? insertion.anchor.substring(0, 40) + "..." : insertion.anchor);
            }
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
            LOG.warn("[lezylight] patch dump failed: {}", t.toString());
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
                LOG.info("[lezylight] pack change detected (zip fs {}), patch state reset", zipId);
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
            LOG.info("[lezylight] iris source hook active - first read: fs [{}] path [{}]",
                path.getFileSystem(), path);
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
            fs = "";
        }

        String targetLower = patch.target.toLowerCase(Locale.ROOT);
        String rawPath = path.toString();

        if (fs.toLowerCase(Locale.ROOT).contains(targetLower)
            || rawPath.toLowerCase(Locale.ROOT).contains(targetLower))
        {
            return true;
        }

        String name = IrisCompat.packName();

        return !name.isEmpty() && name.toLowerCase(Locale.ROOT).contains(targetLower);
    }


    private static boolean enabled()
    {
        if (ssboOverrideForTest != null)
        {
            return ssboOverrideForTest;
        }

        if (ssboSupported == null)
        {
            try
            {
                ssboSupported = GL.getCapabilities().GL_ARB_shader_storage_buffer_object
                    || GL.getCapabilities().OpenGL43;
            }
            catch (Throwable ignored)
            {
                ssboSupported = false;
            }

            if (!ssboSupported)
            {
                LOG.warn("[lezylight] driver has no shader storage buffers - pack lighting disabled");
            }
        }

        return ssboSupported;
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
                    LOG.warn("[lezylight] bundled patch missing: {}", name);

                    continue;
                }

                Patch patch = parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));

                if (sharedBody != null)
                {
                    patch.virtualFiles.put("/lib/lezylight_lights.glsl", sharedBody);
                }

                PATCHES.add(patch);
                LOG.info("[lezylight] loaded pack patch {} (target \"{}\")", name, patch.target);
            }
            catch (Throwable t)
            {
                LOG.error("[lezylight] failed to load pack patch " + name, t);
            }
        }
    }


    private static String buildSharedBody()
    {
        String prelude = readResource("/assets/bbs/shaders/lezylight/patches/lezylight_lights.glsl");
        String model = readResource("/assets/bbs/shaders/include/lezylight_model.glsl");

        if (prelude == null || model == null)
        {
            LOG.error("[lezylight] shared light source missing (adapter {}, model {})",
                prelude == null ? "MISSING" : "ok", model == null ? "MISSING" : "ok");

            return null;
        }

        int at = prelude.indexOf(MODEL_MARKER);

        if (at < 0)
        {
            LOG.error("[lezylight] {} marker missing from lezylight_lights.glsl", MODEL_MARKER);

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
            LOG.error("[lezylight] failed to read resource " + path, t);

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
