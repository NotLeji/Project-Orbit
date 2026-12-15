package mchorse.bbs_mod.fonts;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.SystemFonts;
import mchorse.bbs_mod.utils.watchdog.IWatchDogListener;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.Font;
import net.minecraft.client.font.FontFilterType;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.FreeTypeUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.font.TrueTypeFont;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hands out {@link FontRenderer}s over TrueType/OpenType files from the assets
 * "fonts" folder or standard OS/user font libraries.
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
    public static final String SYSTEM_SOURCE = SystemFonts.SOURCE;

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

    /**
     * For text whose on-screen size isn't knowable up front - a label standing in the
     * world is drawn at 1/16 of a block and then scaled by whatever the camera and its
     * transform do to it. It gets the finest raster the atlas can hold.
     */
    public static final float MAX_DETAIL = Float.MAX_VALUE;

    private static File cachedFallbackFile;
    private static byte[] cachedFallbackBytes;

    private final Map<FontKey, FontEntry> fonts = new HashMap<>();
    private final Set<FontKey> pendingReads = ConcurrentHashMap.newKeySet();
    private final Queue<PreloadedFont> readyReads = new ConcurrentLinkedQueue<>();
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor((r) ->
    {
        Thread thread = new Thread(r, "BBS-Font-IO");

        thread.setDaemon(true);

        return thread;
    });

    public static boolean isFont(String path)
    {
        return SystemFonts.isFont(path);
    }

    public static boolean isSupportedFormat(String format)
    {
        return "TrueType".equals(format) || "CFF".equals(format);
    }

    public static boolean isSystemFont(Link link)
    {
        return SystemFonts.isSystemFont(link);
    }

    public static String getDisplayName(Link link)
    {
        return SystemFonts.getDisplayName(link);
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

        links.addAll(SystemFonts.getSystemFontLinks());

        return links;
    }

    public static File getFolder()
    {
        return new File(BBSMod.getAssetsFolder(), FOLDER);
    }

    public static File resolveFontFile(Link link)
    {
        return SystemFonts.resolveFontFile(link);
    }

    public static List<Path> getSystemFontDirectories(String osName, String userHome, Map<String, String> env)
    {
        return SystemFonts.getSystemFontDirectories(osName, userHome, env);
    }

    public static Map<String, Path> scanFontDirectories(List<Path> directories)
    {
        return SystemFonts.scanFontDirectories(directories);
    }

    public static File findFallbackFontFile(File primaryFile, Map<String, Path> systemFontMap)
    {
        return SystemFonts.findFallbackFontFile(primaryFile, systemFontMap);
    }

    private static synchronized byte[] getFallbackBytes(File fallbackFile)
    {
        if (fallbackFile == null || !fallbackFile.isFile())
        {
            return null;
        }

        if (fallbackFile.equals(cachedFallbackFile) && cachedFallbackBytes != null)
        {
            return cachedFallbackBytes;
        }

        try
        {
            cachedFallbackBytes = Files.readAllBytes(fallbackFile.toPath());
            cachedFallbackFile = fallbackFile;

            return cachedFallbackBytes;
        }
        catch (IOException ignored)
        {
            return null;
        }
    }

    /**
     * The font at the given link, laid out at the given size, or null when there is no
     * such file or it isn't a font - the caller then falls back to the default renderer.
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
            entry = this.load(key, null, false);

            this.fonts.put(key, entry);
        }

        entry.lastUsed = System.currentTimeMillis();

        return entry.font;
    }

    /** Returns an already-loaded font without performing disk I/O or FreeType initialization. */
    public FontRenderer getCached(Link link, int size, float scale)
    {
        if (link == null)
        {
            return null;
        }

        FontKey key = new FontKey(link, Math.max(MIN_SIZE, Math.min(MAX_SIZE, size)), scale);
        FontEntry entry = this.fonts.get(key);

        if (entry == null)
        {
            return null;
        }

        entry.lastUsed = System.currentTimeMillis();

        return entry.font;
    }

    public boolean isLoaded(Link link, int size, float scale)
    {
        if (link == null)
        {
            return true;
        }

        FontKey key = new FontKey(link, Math.max(MIN_SIZE, Math.min(MAX_SIZE, size)), scale);

        return this.fonts.containsKey(key);
    }

    /** Queues off-thread file reading for a picker preview font; call {@link #pumpPreload(int)} on the render thread. */
    public void preloadAsync(Link link, int size, float scale)
    {
        if (link == null)
        {
            return;
        }

        FontKey key = new FontKey(link, Math.max(MIN_SIZE, Math.min(MAX_SIZE, size)), scale);

        if (this.fonts.containsKey(key) || !this.pendingReads.add(key))
        {
            return;
        }

        this.ioExecutor.execute(() ->
        {
            File file = resolveFontFile(key.link);
            byte[] bytes = null;

            if (file != null && file.isFile())
            {
                try
                {
                    bytes = Files.readAllBytes(file.toPath());
                }
                catch (IOException ignored)
                {
                    /* Handled on render thread as a failed entry */
                }
            }

            this.readyReads.add(new PreloadedFont(key, file, bytes));
        });
    }

    /** Bakes up to {@code maxPerFrame} preloaded preview fonts on the render thread to avoid frame hitches. */
    public void pumpPreload(int maxPerFrame)
    {
        int processed = 0;

        while (processed < maxPerFrame)
        {
            PreloadedFont ready = this.readyReads.poll();

            if (ready == null)
            {
                break;
            }

            this.pendingReads.remove(ready.key);

            if (this.fonts.containsKey(ready.key))
            {
                continue;
            }

            FontEntry entry = ready.bytes == null
                ? new FontEntry(null, null)
                : this.loadFromBytes(ready.key, ready.file, ready.bytes, true);

            this.fonts.put(ready.key, entry);
            processed += 1;
        }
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
        this.pendingReads.clear();
        this.readyReads.clear();
    }

    private FontEntry load(FontKey key, byte[] preloadedBytes, boolean previewMode)
    {
        File file = resolveFontFile(key.link);

        if (file == null || !file.isFile())
        {
            return new FontEntry(null, null);
        }

        try
        {
            byte[] bytes = preloadedBytes != null ? preloadedBytes : Files.readAllBytes(file.toPath());

            return this.loadFromBytes(key, file, bytes, previewMode);
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return new FontEntry(null, null);
        }
    }

    private FontEntry loadFromBytes(FontKey key, File file, byte[] bytes, boolean previewMode)
    {
        try
        {
            FontMetrics[] outMetrics = new FontMetrics[1];
            boolean[] hasLatin = new boolean[1];
            TrueTypeFont primary = this.loadTrueTypeFont(file.getName(), bytes, key.size, key.oversample, outMetrics, hasLatin);
            List<Font.FontFilterPair> pairs = new ArrayList<>();

            pairs.add(new Font.FontFilterPair(primary, FontFilterType.FilterMap.NO_FILTER));

            if (!previewMode || !hasLatin[0])
            {
                File fallbackFile = SystemFonts.findFallbackFontFile(file);
                byte[] fallbackBytes = getFallbackBytes(fallbackFile);

                if (fallbackBytes != null)
                {
                    try
                    {
                        TrueTypeFont fallback = this.loadTrueTypeFont(fallbackFile.getName(), fallbackBytes, key.size, key.oversample, null, null);

                        pairs.add(new Font.FontFilterPair(fallback, FontFilterType.FilterMap.NO_FILTER));
                    }
                    catch (Exception ignored)
                    {
                        /* Continue with the primary font alone if fallback loading fails */
                    }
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

    private TrueTypeFont loadTrueTypeFont(String name, byte[] bytes, int size, int oversample, FontMetrics[] outMetrics, boolean[] outHasLatin) throws Exception
    {
        ByteBuffer buffer = null;
        FT_Face face = null;
        boolean adopted = false;

        try
        {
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
                    throw new IllegalArgumentException("Unsupported font format (" + format + "): " + name);
                }

                FreeTypeUtil.checkFatalError(FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE), "Find unicode charmap");

                if (outMetrics != null)
                {
                    outMetrics[0] = FontMetrics.read(face, size);
                }

                if (outHasLatin != null)
                {
                    outHasLatin[0] = FreeType.FT_Get_Char_Index(face, 'A') != 0 && FreeType.FT_Get_Char_Index(face, 'a') != 0;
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

    private static class PreloadedFont
    {
        public final FontKey key;
        public final File file;
        public final byte[] bytes;

        public PreloadedFont(FontKey key, File file, byte[] bytes)
        {
            this.key = key;
            this.file = file;
            this.bytes = bytes;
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
