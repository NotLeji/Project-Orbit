package mchorse.bbs_mod.fonts;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.watchdog.IWatchDogListener;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.Font;
import net.minecraft.client.font.FontFilterType;
import net.minecraft.client.font.FreeTypeUtil;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.font.TrueTypeFont;
import net.minecraft.util.Identifier;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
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
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Hands out {@link FontRenderer}s over TrueType files the user dropped into the
 * "fonts" folder of the assets.
 *
 * <p>Minecraft's own font system is fed from resource packs and only through a full
 * resource reload - neither hot, nor addressable by a file path, nor something that
 * travels with a film. The pieces below it, however, are public: a {@link TrueTypeFont}
 * rasterizes glyphs, a {@link FontStorage} bakes them into atlases, and a
 * {@link TextRenderer} lays them out. Assembled by hand they give back a renderer that
 * every existing draw call takes as-is - no styled text, no formatting code round trip.</p>
 */
public class FontManager implements IWatchDogListener
{
    public static final String FOLDER = "fonts";
    public static final String SYSTEM_SOURCE = "system";

    public static final int MIN_SIZE = 4;
    public static final int MAX_SIZE = 96;

    /** A font nobody asked for during this long hands its glyph atlases back. */
    private static final long DELETE_MS = 30_000;

    /**
     * Glyphs are baked into 256x256 atlas pages, and a glyph that doesn't fit into a page
     * never gets drawn at all. Its bitmap is about this tall and, for a wide letter, about
     * as much again in width - which is where the page runs out.
     */
    private static final int MAX_RASTER = 192;

    /** Maximum subdirectory depth when scanning OS and user font directories. */
    private static final int SYSTEM_SCAN_DEPTH = 6;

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

    /**
     * For text whose on-screen size isn't knowable up front - a label standing in the
     * world is drawn at 1/16 of a block and then scaled by whatever the camera and its
     * transform do to it. It gets the finest raster the atlas can hold.
     */
    public static final float MAX_DETAIL = Float.MAX_VALUE;

    private static Map<String, Path> systemFonts;

    private final Map<FontKey, FontEntry> fonts = new HashMap<>();

    public static boolean isFont(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);

        return lower.endsWith(".ttf") || lower.endsWith(".otf") || lower.endsWith(".ttc") || lower.endsWith(".otc");
    }

    public static boolean isSupportedFormat(String format)
    {
        return "TrueType".equals(format) || "CFF".equals(format);
    }

    public static boolean isSystemFont(Link link)
    {
        return link != null && SYSTEM_SOURCE.equals(link.source);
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

    /** Every font file sitting in the assets or installed in system/user font directories, for the pickers. */
    public static List<Link> getFontLinks()
    {
        List<Link> links = new ArrayList<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(FOLDER)))
        {
            if (isFont(link.path))
            {
                links.add(link);
            }
        }

        for (String name : getSystemFonts(true).keySet())
        {
            links.add(new Link(SYSTEM_SOURCE, name));
        }

        return links;
    }

    public static File getFolder()
    {
        return new File(BBSMod.getAssetsFolder(), FOLDER);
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
                Files.walkFileTree(dir, EnumSet.of(FileVisitOption.FOLLOW_LINKS), SYSTEM_SCAN_DEPTH, new SimpleFileVisitor<>()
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

    private static synchronized Map<String, Path> getSystemFonts(boolean refresh)
    {
        if (refresh || systemFonts == null)
        {
            List<Path> dirs = getSystemFontDirectories(System.getProperty("os.name"), System.getProperty("user.home"), System.getenv());

            systemFonts = scanFontDirectories(dirs);
        }

        return systemFonts;
    }

    /**
     * The font at the given link, laid out at the given size, or null when there is no
     * such file or it isn't a font - the caller then falls back to the default renderer.
     *
     * <p>The scale is how many screen pixels one unit of that layout is going to cover
     * where the text is about to be drawn. Glyph atlases are point-sampled (the text
     * render layer binds them with blur off), so a glyph only looks right while its
     * atlas pixels land about one to one on screen pixels: rasterized too coarsely it
     * comes out as chewed-up stair steps when it's blown up, too finely and the
     * sampling throws most of it away. Callers that know their scale - the interface,
     * a subtitle - pass it; the rest pass {@link #MAX_DETAIL}.</p>
     */
    public FontRenderer get(Link link, int size, float scale)
    {
        if (link == null)
        {
            return null;
        }

        FontKey key = new FontKey(link, Math.max(MIN_SIZE, Math.min(MAX_SIZE, size)), scale);
        FontEntry entry = this.fonts.get(key);

        if (entry == null)
        {
            entry = this.load(key);

            this.fonts.put(key, entry);
        }

        entry.lastUsed = System.currentTimeMillis();

        return entry.font;
    }

    /** Drops the atlases of fonts that went unused, see {@link #DELETE_MS}. */
    public void update()
    {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<FontKey, FontEntry>> it = this.fonts.entrySet().iterator();

        while (it.hasNext())
        {
            FontEntry entry = it.next().getValue();

            if (now - entry.lastUsed > DELETE_MS)
            {
                entry.delete();
                it.remove();
            }
        }
    }

    /** A font file that changed on disk gets rebuilt on the next request. */
    @Override
    public void accept(Path path, WatchDogEvent event)
    {
        if (!isFont(path.toString()))
        {
            return;
        }

        Link link = BBSMod.getProvider().getLink(path.toFile());

        if (link == null)
        {
            return;
        }

        Iterator<Map.Entry<FontKey, FontEntry>> it = this.fonts.entrySet().iterator();

        while (it.hasNext())
        {
            Map.Entry<FontKey, FontEntry> entry = it.next();

            if (entry.getKey().link.equals(link))
            {
                entry.getValue().delete();
                it.remove();
            }
        }
    }

    public void delete()
    {
        for (FontEntry entry : this.fonts.values())
        {
            entry.delete();
        }

        this.fonts.clear();
    }

    private FontEntry load(FontKey key)
    {
        File file = resolveFontFile(key.link);

        if (file == null || !file.isFile())
        {
            return new FontEntry(null, null);
        }

        try
        {
            FontMetrics[] outMetrics = new FontMetrics[1];
            TrueTypeFont primary = this.loadTrueTypeFont(file, key.size, key.oversample, outMetrics);
            List<Font.FontFilterPair> pairs = new ArrayList<>();

            pairs.add(new Font.FontFilterPair(primary, FontFilterType.FilterMap.NO_FILTER));

            File fallbackFile = findFallbackFontFile(file, getSystemFonts(false));

            if (fallbackFile != null)
            {
                try
                {
                    TrueTypeFont fallback = this.loadTrueTypeFont(fallbackFile, key.size, key.oversample, null);

                    pairs.add(new Font.FontFilterPair(fallback, FontFilterType.FilterMap.NO_FILTER));
                }
                catch (Exception ignored)
                {
                    /* Continue with the primary font alone if fallback loading fails */
                }
            }

            FontStorage storage = new FontStorage(MinecraftClient.getInstance().getTextureManager(), this.getStorageId(key));

            storage.setFonts(pairs, Collections.emptySet());

            FontRenderer font = new FontRenderer();

            /* Every identifier resolves to the one storage: the font is picked by which
             * renderer is drawing, not by the style of the text being drawn. */
            font.setRenderer(new TextRenderer((id) -> storage, false), outMetrics[0].height, outMetrics[0].lineHeight);

            return new FontEntry(font, storage);
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return new FontEntry(null, null);
        }
    }

    private TrueTypeFont loadTrueTypeFont(File file, int size, int oversample, FontMetrics[] outMetrics) throws Exception
    {
        ByteBuffer buffer = null;
        FT_Face face = null;
        boolean adopted = false;

        try
        {
            byte[] bytes = Files.readAllBytes(file.toPath());

            /* FreeType keeps reading out of this buffer for as long as the font lives, so it
             * has to be off-heap - and it's TrueTypeFont that frees it when it's closed. */
            buffer = MemoryUtil.memAlloc(bytes.length);
            buffer.put(bytes);
            buffer.flip();

            /* Since 1.21.1 the game rasterizes with FreeType, not stb: both TrueType (.ttf/.ttc)
             * and OpenType CFF (.otf/.otc) outlines are supported under FreeType's lock. */
            synchronized (FreeTypeUtil.LOCK)
            {
                try (MemoryStack stack = MemoryStack.stackPush())
                {
                    PointerBuffer pointer = stack.mallocPointer(1);

                    FreeTypeUtil.checkFatalError(FreeType.FT_New_Memory_Face(FreeTypeUtil.initialize(), buffer, 0L, pointer), "Initializing font face");

                    face = FT_Face.create(pointer.get());
                }

                String format = FreeType.FT_Get_Font_Format(face);

                if (!isSupportedFormat(format))
                {
                    throw new IllegalArgumentException("Unsupported font format (" + format + "): " + file.getName());
                }

                FreeTypeUtil.checkFatalError(FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE), "Find unicode charmap");

                if (outMetrics != null)
                {
                    outMetrics[0] = FontMetrics.read(face, size);
                }
            }

            TrueTypeFont ttf = new TrueTypeFont(buffer, face, size, oversample, 0F, 0F, "");

            adopted = true;

            return ttf;
        }
        finally
        {
            if (!adopted)
            {
                if (face != null)
                {
                    synchronized (FreeTypeUtil.LOCK)
                    {
                        FreeType.FT_Done_Face(face);
                    }
                }

                if (buffer != null)
                {
                    MemoryUtil.memFree(buffer);
                }
            }
        }
    }

    /** Names the storage's atlas pages - it has to be unique per font and per size. */
    private Identifier getStorageId(FontKey key)
    {
        StringBuilder builder = new StringBuilder("font/");

        for (char c : (key.link.source + "/" + key.link.path).toLowerCase(Locale.ROOT).toCharArray())
        {
            boolean valid = c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '.' || c == '-' || c == '/';

            builder.append(valid ? c : '_');
        }

        return Identifier.of(BBSMod.MOD_ID, builder.append('_').append(key.size).append('x').append(key.oversample).toString());
    }

    /**
     * Vertical metrics of a font at a given layout size. {@link TextRenderer#fontHeight}
     * is a constant 9 no matter which font is drawing, so nothing that lays text out can
     * ask the renderer how tall it is.
     */
    private static class FontMetrics
    {
        public final int height;
        public final int lineHeight;

        public static FontMetrics read(FT_Face face, int size)
        {
            /* FreeType keeps the vertical metrics in font units, so they scale by the design
             * grid the same way stb's scale-for-pixel-height did. face.height() is already
             * ascender - descender + line gap. */
            int unitsPerEm = face.units_per_EM();
            float scale = unitsPerEm == 0 ? 0F : size / (float) unitsPerEm;
            int height = Math.max(1, Math.round(face.ascender() * scale));

            return new FontMetrics(height, Math.max(height + 1, Math.round(face.height() * scale)));
        }

        public FontMetrics(int height, int lineHeight)
        {
            this.height = height;
            this.lineHeight = lineHeight;
        }
    }

    private static class FontKey
    {
        public final Link link;
        public final int size;

        /**
         * How many times finer than the layout the glyphs are rasterized. Rounded to a
         * whole number on purpose: an animated scale would otherwise build a fresh set
         * of atlases on every frame it moved through.
         */
        public final int oversample;

        public FontKey(Link link, int size, float scale)
        {
            this.link = link;
            this.size = size;
            this.oversample = Math.max(1, Math.min(Math.max(1, MAX_RASTER / size), Math.round(Math.min(scale, MAX_RASTER))));
        }

        @Override
        public boolean equals(Object obj)
        {
            if (obj instanceof FontKey)
            {
                FontKey key = (FontKey) obj;

                return this.size == key.size && this.oversample == key.oversample && Objects.equals(this.link, key.link);
            }

            return false;
        }

        @Override
        public int hashCode()
        {
            return (this.link.hashCode() * 31 + this.size) * 31 + this.oversample;
        }
    }

    private static class FontEntry
    {
        /** null when the file is missing or isn't a font. */
        public final FontRenderer font;

        private final FontStorage storage;

        public long lastUsed;

        public FontEntry(FontRenderer font, FontStorage storage)
        {
            this.font = font;
            this.storage = storage;
            this.lastUsed = System.currentTimeMillis();
        }

        /** Closing the storage also closes the fonts that were handed to it. */
        public void delete()
        {
            if (this.storage != null)
            {
                this.storage.close();
            }
        }
    }
}
