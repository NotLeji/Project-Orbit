package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Discovers, caches, and resolves font files installed in standard OS and user
 * font libraries across Windows, macOS, Linux, and Android (Pojav / Zalith).
 */
public class SystemFonts
{
    public static final String SOURCE = "system";

    private static final int SCAN_DEPTH = 6;

    /** General-purpose system fonts used as a glyph fallback when a selected font lacks characters. */
    private static final String[] FALLBACK_FONT_NAMES = {
        "NotoSans-Regular.ttf",
        "DejaVuSans.ttf",
        "LiberationSans-Regular.ttf",
        "Roboto-Regular.ttf",
        "segoeui.ttf",
        "arial.ttf",
        "Helvetica.ttc",
        "SFNS.ttf"
    };

    private static Map<String, Path> cachedFonts;

    public static boolean isFont(String path)
    {
        if (path == null)
        {
            return false;
        }

        String lower = path.toLowerCase(Locale.ROOT);

        return lower.endsWith(".ttf") || lower.endsWith(".otf") || lower.endsWith(".ttc") || lower.endsWith(".otc");
    }

    public static boolean isSystemFont(Link link)
    {
        return link != null && SOURCE.equals(link.source);
    }

    /** Clean display name for font pickers without source prefix, folder path, or file extension. */
    public static String getDisplayName(Link link)
    {
        if (link == null || link.path == null || link.path.isEmpty())
        {
            return "";
        }

        String name = link.path;
        int slash = name.lastIndexOf('/');

        if (slash >= 0)
        {
            name = name.substring(slash + 1);
        }

        int dot = name.lastIndexOf('.');

        if (dot > 0 && isFont(name))
        {
            name = name.substring(0, dot);
        }

        return name.replace('_', ' ').trim();
    }

    /** Returns cached system/user font links (scans once per session unless {@link #refresh()} is called). */
    public static List<Link> getSystemFontLinks()
    {
        List<Link> links = new ArrayList<>();

        for (String name : getSystemFonts(false).keySet())
        {
            links.add(new Link(SOURCE, name));
        }

        return links;
    }

    /** Forces a fresh scan of OS and user font directories. */
    public static void refresh()
    {
        getSystemFonts(true);
    }

    public static File resolveFontFile(Link link)
    {
        if (link == null)
        {
            return null;
        }

        if (isSystemFont(link))
        {
            Path path = getSystemFonts(false).get(link.path);

            return path == null ? null : path.toFile();
        }

        return BBSMod.getProvider().getFile(link);
    }

    public static File findFallbackFontFile(File primaryFile)
    {
        return findFallbackFontFile(primaryFile, getSystemFonts(false));
    }

    public static File findFallbackFontFile(File primaryFile, Map<String, Path> systemFontMap)
    {
        if (systemFontMap == null || systemFontMap.isEmpty())
        {
            return null;
        }

        for (String name : FALLBACK_FONT_NAMES)
        {
            Path candidate = systemFontMap.get(name);

            if (candidate != null)
            {
                File file = candidate.toFile();

                if (file.isFile() && (primaryFile == null || !file.equals(primaryFile)))
                {
                    return file;
                }
            }
        }

        return null;
    }

    /**
     * Returns standard user and system font directories in priority order (user first)
     * for Windows, macOS, Linux, and Android (Pojav / Zalith).
     */
    public static List<Path> getSystemFontDirectories(String osName, String userHome, Map<String, String> env)
    {
        List<Path> dirs = new ArrayList<>();
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        String home = userHome == null ? "" : userHome;

        if (os.contains("win"))
        {
            String localAppData = env == null ? null : env.get("LOCALAPPDATA");
            String winDir = env == null ? null : env.get("WINDIR");

            if (localAppData != null && !localAppData.isEmpty())
            {
                dirs.add(Paths.get(localAppData, "Microsoft", "Windows", "Fonts"));
            }
            else if (!home.isEmpty())
            {
                dirs.add(Paths.get(home, "AppData", "Local", "Microsoft", "Windows", "Fonts"));
            }

            dirs.add(Paths.get(winDir != null && !winDir.isEmpty() ? winDir : "C:\\Windows", "Fonts"));
        }
        else if (os.contains("mac") || os.contains("darwin"))
        {
            if (!home.isEmpty())
            {
                dirs.add(Paths.get(home, "Library", "Fonts"));
            }

            dirs.add(Paths.get("/Library/Fonts"));
            dirs.add(Paths.get("/System/Library/Fonts"));
        }
        else
        {
            String xdgDataHome = env == null ? null : env.get("XDG_DATA_HOME");

            if (xdgDataHome != null && !xdgDataHome.isEmpty())
            {
                dirs.add(Paths.get(xdgDataHome, "fonts"));
            }
            else if (!home.isEmpty())
            {
                dirs.add(Paths.get(home, ".local", "share", "fonts"));
            }

            if (!home.isEmpty())
            {
                dirs.add(Paths.get(home, ".fonts"));
                dirs.add(Paths.get(home, "fonts"));
            }

            /* Standard Linux and Android (Pojav / Zalith) system font paths */
            dirs.add(Paths.get("/usr/local/share/fonts"));
            dirs.add(Paths.get("/usr/share/fonts"));
            dirs.add(Paths.get("/system/fonts"));
            dirs.add(Paths.get("/system/font"));
            dirs.add(Paths.get("/product/fonts"));
            dirs.add(Paths.get("/vendor/fonts"));
        }

        return dirs;
    }

    /**
     * Recursively indexes font files from the given directories. Earlier directories win
     * on filename collision so user-installed fonts override system ones.
     */
    public static Map<String, Path> scanFontDirectories(List<Path> directories)
    {
        Map<String, Path> found = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        for (Path dir : directories)
        {
            if (dir == null || !Files.isDirectory(dir))
            {
                continue;
            }

            try
            {
                Files.walkFileTree(dir, EnumSet.of(FileVisitOption.FOLLOW_LINKS), SCAN_DEPTH, new SimpleFileVisitor<>()
                {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                    {
                        Path fileName = file.getFileName();

                        if (attrs.isRegularFile() && fileName != null)
                        {
                            String name = fileName.toString();

                            if (isFont(name))
                            {
                                found.putIfAbsent(name, file);
                            }
                        }

                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException exc)
                    {
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
            catch (IOException ignored)
            {
                /* Skip unreadable font directories */
            }
        }

        return found;
    }

    private static synchronized Map<String, Path> getSystemFonts(boolean refresh)
    {
        if (refresh || cachedFonts == null)
        {
            List<Path> dirs = getSystemFontDirectories(System.getProperty("os.name"), System.getProperty("user.home"), System.getenv());

            cachedFonts = Collections.unmodifiableMap(scanFontDirectories(dirs));
        }

        return cachedFonts;
    }
}
