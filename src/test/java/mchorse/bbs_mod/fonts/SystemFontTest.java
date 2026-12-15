package mchorse.bbs_mod.fonts;

import mchorse.bbs_mod.resources.Link;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Standalone checks for OS/user font directory discovery and scanning. */
public class SystemFontTest
{
    public static void main(String[] args) throws Exception
    {
        testWindowsPaths();
        testMacPaths();
        testLinuxAndAndroidPaths();
        testScanPriorityAndFiltering();
        testSystemLinkRoundTrip();
        testFormatAndFallbackSupport();

        System.out.println("System font checks passed");
    }

    private static void testWindowsPaths()
    {
        Map<String, String> env = new HashMap<>();

        env.put("LOCALAPPDATA", "C:\\Users\\user\\AppData\\Local");
        env.put("WINDIR", "D:\\Windows");

        List<Path> dirs = FontManager.getSystemFontDirectories("Windows 11", "C:\\Users\\user", env);

        check(dirs.size() == 2, "Windows should return user + system font directories");
        check(dirs.get(0).toString().contains("Microsoft") && dirs.get(0).toString().endsWith("Fonts"), "Windows user font dir must come first");
        check(dirs.get(1).toString().contains("D:\\Windows") && dirs.get(1).toString().endsWith("Fonts"), "Windows system font dir must respect WINDIR");
    }

    private static void testMacPaths()
    {
        List<Path> dirs = FontManager.getSystemFontDirectories("Mac OS X", "/Users/user", Collections.emptyMap());

        check(dirs.size() == 3, "macOS should return user, /Library, and /System/Library font directories");
        check(dirs.get(0).toString().equals("/Users/user/Library/Fonts"), "macOS user fonts must come first");
        check(dirs.get(1).toString().equals("/Library/Fonts"), "macOS local library fonts expected");
        check(dirs.get(2).toString().equals("/System/Library/Fonts"), "macOS system library fonts expected");
    }

    private static void testLinuxAndAndroidPaths()
    {
        Map<String, String> env = new HashMap<>();

        env.put("XDG_DATA_HOME", "/home/user/.xdg");

        List<Path> dirs = FontManager.getSystemFontDirectories("Linux", "/home/user", env);
        List<String> paths = dirs.stream().map(Path::toString).toList();

        check(paths.get(0).equals("/home/user/.xdg/fonts"), "Linux XDG_DATA_HOME/fonts must come first");
        check(paths.contains("/home/user/.fonts"), "Linux ~/.fonts must be included");
        check(paths.contains("/home/user/fonts"), "User ~/fonts must be included");
        check(paths.contains("/usr/share/fonts"), "Linux /usr/share/fonts must be included");
        check(paths.contains("/system/fonts"), "Android /system/fonts must be included");
        check(paths.contains("/product/fonts"), "Android /product/fonts must be included");
    }

    private static void testScanPriorityAndFiltering() throws Exception
    {
        Path root = Files.createTempDirectory("bbs-system-font-test");
        Path userDir = Files.createDirectories(root.resolve("user/nested"));
        Path sysDir = Files.createDirectories(root.resolve("system"));
        Path userFont = Files.write(userDir.resolve("Shared.ttf"), new byte[] {1});
        Path sysShared = Files.write(sysDir.resolve("shared.ttf"), new byte[] {2});
        Path sysOtf = Files.write(sysDir.resolve("Display.OTF"), new byte[] {3});

        Files.write(sysDir.resolve("readme.txt"), new byte[] {4});

        Map<String, Path> found = FontManager.scanFontDirectories(Arrays.asList(userDir.getParent(), sysDir, root.resolve("missing")));

        check(found.size() == 2, "Only .ttf and .otf files should be indexed, got: " + found.keySet());
        check(userFont.equals(found.get("Shared.ttf")), "User directory must take priority over system directory on collision");
        check(!sysShared.equals(found.get("shared.ttf")), "Case-insensitive lookup must resolve to higher-priority user font");
        check(sysOtf.equals(found.get("Display.OTF")), "Uppercase .OTF extension must be indexed");
    }

    private static void testSystemLinkRoundTrip()
    {
        Link link = Link.create("system:Roboto-Regular.ttf");

        check(FontManager.isSystemFont(link), "system: link must be recognized as system font");
        check("Roboto-Regular.ttf".equals(link.path), "system: link path must preserve filename");
        check(!FontManager.isSystemFont(Link.assets("fonts/Roboto-Regular.ttf")), "assets: link must not be treated as system font");
        check("Roboto-Regular".equals(FontManager.getDisplayName(link)), "Display name must strip system: prefix and extension");
        check("Open Sans".equals(FontManager.getDisplayName(Link.assets("fonts/Open_Sans.otf"))), "Display name must strip assets/fonts path, extension, and underscores");
    }

    private static void testFormatAndFallbackSupport() throws Exception
    {
        check(FontManager.isFont("C059-Bold.otf"), ".otf must be accepted");
        check(FontManager.isFont("Helvetica.ttc"), ".ttc must be accepted");
        check(FontManager.isFont("NotoSansCJK.otc"), ".otc must be accepted");
        check(FontManager.isSupportedFormat("TrueType"), "TrueType format must be supported");
        check(FontManager.isSupportedFormat("CFF"), "OpenType CFF format must be supported");
        check(!FontManager.isSupportedFormat("BDF"), "Bitmap BDF format must not be accepted");

        Path root = Files.createTempDirectory("bbs-fallback-font-test");
        Path primary = Files.write(root.resolve("ScriptOnly.ttf"), new byte[] {1});
        Path fallback = Files.write(root.resolve("DejaVuSans.ttf"), new byte[] {2});
        Map<String, Path> map = FontManager.scanFontDirectories(Collections.singletonList(root));

        check(fallback.toFile().equals(FontManager.findFallbackFontFile(primary.toFile(), map)), "Fallback font must resolve when primary differs");
        check(FontManager.findFallbackFontFile(fallback.toFile(), map) == null, "Fallback must not duplicate primary font");
    }

    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
