package mchorse.bbs_mod.fonts;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.OS;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Discovers and resolves font files installed in OS system and user font directories
 * across Windows, macOS, Linux (including Flatpak hosts), and Android (Pojav / Zalith).
 *
 * <p>Fonts are indexed under portable {@code sysfont:<filename>} links rather than absolute
 * paths so film files never leak local usernames or OS directory layouts and resolve
 * case-insensitively across platforms.</p>
 */
public class SystemFontLibrary
{
    private static final int MAX_DEPTH = 8;

    private static final SystemFontLibrary INSTANCE = new SystemFontLibrary();

    private final List<File> customDirectories;
    private final Map<String, File> exactIndex = new LinkedHashMap<>();
    private final Map<String, File> lowerIndex = new HashMap<>();

    private List<Link> links = Collections.emptyList();
    private boolean loaded;

    public static SystemFontLibrary getInstance()
    {
        return INSTANCE;
    }

    public static boolean isSupportedFontFile(String path)
    {
        if (path == null)
        {
            return false;
        }

        String lower = path.toLowerCase(Locale.ROOT);

        return lower.endsWith(".ttf")
            || lower.endsWith(".otf")
            || lower.endsWith(".ttc")
            || lower.endsWith(".otc");
    }

    public static List<File> getDefaultDirectories()
    {
        return getFontDirectories(OS.CURRENT, System.getenv(), System.getProperty("user.home", ""));
    }

    /**
     * Returns candidate font directories ordered by precedence (user fonts before system fonts).
     * Non-existent or unreadable directories are skipped during scanning.
     */
    public static List<File> getFontDirectories(OS os, Map<String, String> env, String userHome)
    {
        List<File> dirs = new ArrayList<>();
        String home = userHome == null ? "" : userHome;

        if (os == OS.WINDOWS)
        {
            String localAppData = envValue(env, "LOCALAPPDATA");

            if (!localAppData.isEmpty())
            {
                dirs.add(new File(localAppData, "Microsoft/Windows/Fonts"));
            }
            else if (!home.isEmpty())
            {
                dirs.add(new File(home, "AppData/Local/Microsoft/Windows/Fonts"));
            }

            String winDir = envValue(env, "WINDIR");

            if (!winDir.isEmpty())
            {
                dirs.add(new File(winDir, "Fonts"));
            }
            else
            {
                dirs.add(new File("C:/Windows/Fonts"));
            }
        }
        else if (os == OS.MACOS)
        {
            if (!home.isEmpty())
            {
                dirs.add(new File(home, "Library/Fonts"));
            }

            dirs.add(new File("/Library/Fonts"));
            dirs.add(new File("/System/Library/Fonts"));
            dirs.add(new File("/Network/Library/Fonts"));
        }
        else
        {
            /* Linux, Flatpak sandboxes, and Android launchers (PojavLauncher / Zalith) which report Linux. */
            String xdgDataHome = envValue(env, "XDG_DATA_HOME");

            if (!xdgDataHome.isEmpty())
            {
                dirs.add(new File(xdgDataHome, "fonts"));
            }
            else if (!home.isEmpty())
            {
                dirs.add(new File(home, ".local/share/fonts"));
            }

            if (!home.isEmpty())
            {
                dirs.add(new File(home, ".fonts"));
                dirs.add(new File(home, "Fonts"));
            }

            dirs.add(new File("/run/host/user-fonts"));
            dirs.add(new File("/storage/emulated/0/Fonts"));
            dirs.add(new File("/sdcard/Fonts"));

            dirs.add(new File("/usr/local/share/fonts"));
            dirs.add(new File("/usr/share/fonts"));
            dirs.add(new File("/run/host/fonts"));

            String androidRoot = envValue(env, "ANDROID_ROOT");

            if (!androidRoot.isEmpty())
            {
                dirs.add(new File(androidRoot, "fonts"));
            }
            else
            {
                dirs.add(new File("/system/fonts"));
            }

            dirs.add(new File("/system/product/fonts"));
            dirs.add(new File("/product/fonts"));
            dirs.add(new File("/system_ext/fonts"));
            dirs.add(new File("/data/fonts/files"));
        }

        return dirs;
    }

    private static String envValue(Map<String, String> env, String key)
    {
        if (env == null)
        {
            return "";
        }

        String value = env.get(key);

        return value == null ? "" : value.trim();
    }

    private static String canonicalKey(File file)
    {
        try
        {
            return file.toPath().toRealPath().toString();
        }
        catch (IOException | SecurityException e)
        {
            return file.getAbsolutePath();
        }
    }

    private SystemFontLibrary()
    {
        this.customDirectories = null;
    }

    public SystemFontLibrary(List<File> directories)
    {
        this.customDirectories = new ArrayList<>(directories);
    }

    public synchronized List<Link> getFontLinks()
    {
        this.ensureLoaded();

        return this.links;
    }

    /**
     * Resolves a {@code sysfont:} link to its discovered font file on disk, or null if absent.
     * Lookups only consult the scanned index, preventing arbitrary path traversal.
     */
    public synchronized File resolve(Link link)
    {
        if (!Link.isSystemFont(link) || link.path == null || link.path.isEmpty())
        {
            return null;
        }

        this.ensureLoaded();

        File file = this.exactIndex.get(link.path);

        if (file == null)
        {
            file = this.lowerIndex.get(link.path.toLowerCase(Locale.ROOT));
        }

        return file != null && file.isFile() ? file : null;
    }

    public synchronized void refresh()
    {
        this.exactIndex.clear();
        this.lowerIndex.clear();

        List<File> roots = this.customDirectories != null ? this.customDirectories : getDefaultDirectories();
        Set<String> visitedDirs = new HashSet<>();
        Set<String> seenFiles = new HashSet<>();
        List<Link> discovered = new ArrayList<>();

        for (File root : roots)
        {
            Set<String> registeredInRoot = new HashSet<>();

            this.scanDirectory(root, 0, visitedDirs, seenFiles, registeredInRoot, discovered);
        }

        discovered.sort(Comparator.comparing(Link::toString, String.CASE_INSENSITIVE_ORDER));

        this.links = Collections.unmodifiableList(discovered);
        this.loaded = true;
    }

    private void ensureLoaded()
    {
        if (!this.loaded)
        {
            this.refresh();
        }
    }

    private void scanDirectory(File dir, int depth, Set<String> visitedDirs, Set<String> seenFiles, Set<String> registeredInRoot, List<Link> discovered)
    {
        if (dir == null || depth > MAX_DEPTH || !dir.isDirectory() || !dir.canRead())
        {
            return;
        }

        String realDir = canonicalKey(dir);

        if (!visitedDirs.add(realDir))
        {
            return;
        }

        File[] children;

        try
        {
            children = dir.listFiles();
        }
        catch (SecurityException e)
        {
            return;
        }

        if (children == null)
        {
            return;
        }

        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));

        for (File child : children)
        {
            if (child.isDirectory())
            {
                this.scanDirectory(child, depth + 1, visitedDirs, seenFiles, registeredInRoot, discovered);
            }
            else if (child.isFile() && isSupportedFontFile(child.getName()))
            {
                this.registerFont(child, seenFiles, registeredInRoot, discovered);
            }
        }
    }

    private void registerFont(File file, Set<String> seenFiles, Set<String> registeredInRoot, List<Link> discovered)
    {
        if (!seenFiles.add(canonicalKey(file)))
        {
            return;
        }

        String fileName = file.getName();
        String lower = fileName.toLowerCase(Locale.ROOT);

        if (!this.lowerIndex.containsKey(lower))
        {
            this.addEntry(fileName, lower, file, discovered);
            registeredInRoot.add(lower);
        }
        else if (registeredInRoot.contains(lower))
        {
            /* Two distinct files inside the same root share a filename: disambiguate with parent folder. */
            File parent = file.getParentFile();
            String prefix = parent != null && !parent.getName().isEmpty() ? parent.getName() + "/" : "";
            String candidate = prefix + fileName;
            String candidateLower = candidate.toLowerCase(Locale.ROOT);
            int suffix = 2;

            while (this.lowerIndex.containsKey(candidateLower))
            {
                candidate = prefix + suffix + "_" + fileName;
                candidateLower = candidate.toLowerCase(Locale.ROOT);
                suffix += 1;
            }

            this.addEntry(candidate, candidateLower, file, discovered);
        }
    }

    private void addEntry(String path, String lowerPath, File file, List<Link> discovered)
    {
        this.exactIndex.put(path, file);
        this.lowerIndex.put(lowerPath, file);
        discovered.add(Link.systemFont(path));
    }
}
