package mchorse.bbs_mod.fonts;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.OS;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Headless verification suite for {@link SystemFontLibrary} and {@link Link#SYSTEM_FONT}.
 */
public class SystemFontLibraryTest
{
    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception
    {
        testSupportedExtensions();
        testOsDirectories();
        testDiscoveryAndPrecedence();
        testCaseInsensitiveAndSecurity();
        testRefreshAndLinkRoundTrip();

        System.out.println("SystemFontLibraryTest: " + passed + " passed, " + failed + " failed.");

        if (failed > 0)
        {
            System.exit(1);
        }
    }

    private static void check(boolean condition, String message)
    {
        if (condition)
        {
            passed += 1;
        }
        else
        {
            failed += 1;
            System.err.println("FAIL: " + message);
        }
    }

    private static void testSupportedExtensions()
    {
        check(SystemFontLibrary.isSupportedFontFile("Roboto-Regular.ttf"), ".ttf is supported");
        check(SystemFontLibrary.isSupportedFontFile("Inter.OTF"), ".OTF is supported case-insensitively");
        check(SystemFontLibrary.isSupportedFontFile("Helvetica.ttc"), ".ttc is supported");
        check(SystemFontLibrary.isSupportedFontFile("NotoSansCJK.otc"), ".otc is supported");
        check(!SystemFontLibrary.isSupportedFontFile("readme.txt"), ".txt is rejected");
        check(!SystemFontLibrary.isSupportedFontFile("font.woff2"), ".woff2 is rejected");
        check(!SystemFontLibrary.isSupportedFontFile(null), "null path is rejected");
    }

    private static void testOsDirectories()
    {
        Map<String, String> winEnv = new HashMap<>();

        winEnv.put("LOCALAPPDATA", "C:\\Users\\Alice\\AppData\\Local");
        winEnv.put("WINDIR", "D:\\Windows");

        List<File> winDirs = SystemFontLibrary.getFontDirectories(OS.WINDOWS, winEnv, "C:\\Users\\Alice");

        check(winDirs.size() == 2, "Windows has user + system font directories");
        check(winDirs.get(0).getPath().replace('\\', '/').endsWith("Microsoft/Windows/Fonts"), "Windows user fonts come first");
        check(winDirs.get(1).getPath().replace('\\', '/').equals("D:/Windows/Fonts"), "Windows respects WINDIR");

        List<File> macDirs = SystemFontLibrary.getFontDirectories(OS.MACOS, Collections.emptyMap(), "/Users/alice");

        check(macDirs.get(0).getPath().replace('\\', '/').equals("/Users/alice/Library/Fonts"), "macOS user fonts come first");
        check(containsPathEnding(macDirs, "/System/Library/Fonts"), "macOS includes /System/Library/Fonts");
        check(containsPathEnding(macDirs, "/Library/Fonts"), "macOS includes /Library/Fonts");

        Map<String, String> linuxEnv = new HashMap<>();

        linuxEnv.put("XDG_DATA_HOME", "/home/alice/.xdg");
        linuxEnv.put("ANDROID_ROOT", "/system");

        List<File> linuxDirs = SystemFontLibrary.getFontDirectories(OS.LINUX, linuxEnv, "/home/alice");

        check(linuxDirs.get(0).getPath().replace('\\', '/').equals("/home/alice/.xdg/fonts"), "Linux respects XDG_DATA_HOME");
        check(containsPathEnding(linuxDirs, "/usr/share/fonts"), "Linux includes /usr/share/fonts");
        check(containsPathEnding(linuxDirs, "/run/host/fonts"), "Linux includes Flatpak host fonts");
        check(containsPathEnding(linuxDirs, "/system/fonts"), "Linux/Android includes $ANDROID_ROOT/fonts");
        check(containsPathEnding(linuxDirs, "/storage/emulated/0/Fonts"), "Android includes user storage Fonts");
    }

    private static void testDiscoveryAndPrecedence() throws IOException
    {
        Path tempRoot = Files.createTempDirectory("bbs-sysfont-test");

        try
        {
            Path userDir = Files.createDirectories(tempRoot.resolve("user"));
            Path systemDir = Files.createDirectories(tempRoot.resolve("system"));
            Path nestedA = Files.createDirectories(systemDir.resolve("familyA"));
            Path nestedB = Files.createDirectories(systemDir.resolve("familyB"));

            Path userArial = Files.writeString(userDir.resolve("Arial.ttf"), "user-arial");
            Files.writeString(systemDir.resolve("arial.ttf"), "system-arial");
            Files.writeString(systemDir.resolve("ignored.txt"), "not-a-font");
            Path regularA = Files.writeString(nestedA.resolve("Regular.otf"), "regular-a");
            Path regularB = Files.writeString(nestedB.resolve("Regular.otf"), "regular-b");
            Path cjk = Files.writeString(systemDir.resolve("Noto.ttc"), "cjk");

            SystemFontLibrary library = new SystemFontLibrary(Arrays.asList(userDir.toFile(), systemDir.toFile()));
            List<Link> links = library.getFontLinks();

            check(links.size() == 4, "Discovers 4 distinct font links (got " + links.size() + ")");
            check(links.contains(Link.systemFont("Arial.ttf")), "Contains user Arial.ttf");
            check(links.contains(Link.systemFont("Noto.ttc")), "Contains Noto.ttc");
            check(links.contains(Link.systemFont("Regular.otf")), "Contains first Regular.otf");
            check(links.contains(Link.systemFont("familyB/Regular.otf")), "Disambiguates same-tier collision with parent dir");

            File resolvedArial = library.resolve(Link.systemFont("Arial.ttf"));

            check(resolvedArial != null && resolvedArial.toPath().equals(userArial), "User font overrides system font of same name");

            File resolvedA = library.resolve(Link.systemFont("Regular.otf"));
            File resolvedB = library.resolve(Link.systemFont("familyB/Regular.otf"));
            File resolvedCjk = library.resolve(Link.systemFont("Noto.ttc"));

            check(resolvedA != null && resolvedA.toPath().equals(regularA), "Resolves first Regular.otf");
            check(resolvedB != null && resolvedB.toPath().equals(regularB), "Resolves disambiguated familyB/Regular.otf");
            check(resolvedCjk != null && resolvedCjk.toPath().equals(cjk), "Resolves .ttc font");
        }
        finally
        {
            deleteRecursively(tempRoot.toFile());
        }
    }

    private static void testCaseInsensitiveAndSecurity() throws IOException
    {
        Path tempRoot = Files.createTempDirectory("bbs-sysfont-sec");

        try
        {
            Path fontsDir = Files.createDirectories(tempRoot.resolve("fonts"));
            Path secret = Files.writeString(tempRoot.resolve("secret.ttf"), "outside");
            Path roboto = Files.writeString(fontsDir.resolve("Roboto-Regular.ttf"), "roboto");

            SystemFontLibrary library = new SystemFontLibrary(Collections.singletonList(fontsDir.toFile()));

            File lowerMatch = library.resolve(Link.systemFont("roboto-regular.ttf"));

            check(lowerMatch != null && lowerMatch.toPath().equals(roboto), "Case-insensitive lookup resolves Roboto-Regular.ttf");
            check(library.resolve(Link.systemFont("../secret.ttf")) == null, "Path traversal ../secret.ttf is rejected");
            check(library.resolve(Link.systemFont(secret.toAbsolutePath().toString())) == null, "Absolute path link is rejected");
            check(library.resolve(Link.assets("fonts/Roboto-Regular.ttf")) == null, "Non-sysfont link returns null");
            check(library.resolve(null) == null, "Null link returns null");
        }
        finally
        {
            deleteRecursively(tempRoot.toFile());
        }
    }

    private static void testRefreshAndLinkRoundTrip() throws IOException
    {
        Path tempRoot = Files.createTempDirectory("bbs-sysfont-refresh");

        try
        {
            SystemFontLibrary library = new SystemFontLibrary(Collections.singletonList(tempRoot.toFile()));

            check(library.getFontLinks().isEmpty(), "Initially empty directory returns 0 fonts");

            Path added = Files.writeString(tempRoot.resolve("JetBrainsMono.ttf"), "jb");

            check(library.getFontLinks().isEmpty(), "Cached result stays empty before refresh");

            library.refresh();

            check(library.getFontLinks().size() == 1, "Refresh picks up newly installed font");
            check(library.resolve(Link.systemFont("JetBrainsMono.ttf")) != null, "Newly installed font resolves after refresh");

            Files.deleteIfExists(added);
            library.refresh();

            check(library.getFontLinks().isEmpty(), "Refresh drops deleted font");

            Link original = Link.systemFont("JetBrainsMono.ttf");
            BaseType serialized = LinkUtils.toData(original);
            Link restored = LinkUtils.create(serialized);

            check(original.equals(restored), "LinkUtils round-trips sysfont link");
            check(Link.isSystemFont(restored), "Round-tripped link preserves Link.SYSTEM_FONT source");
            check("sysfont:JetBrainsMono.ttf".equals(restored.toString()), "Link.toString() uses sysfont: prefix");
        }
        finally
        {
            deleteRecursively(tempRoot.toFile());
        }
    }

    private static boolean containsPathEnding(List<File> files, String suffix)
    {
        for (File file : files)
        {
            if (file.getPath().replace('\\', '/').endsWith(suffix))
            {
                return true;
            }
        }

        return false;
    }

    private static void deleteRecursively(File file)
    {
        if (file == null || !file.exists())
        {
            return;
        }

        if (file.isDirectory())
        {
            File[] children = file.listFiles();

            if (children != null)
            {
                for (File child : children)
                {
                    deleteRecursively(child);
                }
            }
        }

        file.delete();
    }
}
