package mchorse.bbs_mod.ui.forms;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.FormRenderLast;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.VideoFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.MultiLinkThread;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.resources.PlayerSkins;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Offscreen 2048x2048 thumbnail atlas for {@link FormCellRenderer} and {@link mchorse.bbs_mod.ui.forms.editors.UIForms}
 * with optional persistent PNG cache under {@code config/bbs/settings/thumbnail_cache/}.
 *
 * <p>Serialization, asset timestamp stat calls, SHA-256 hashing, disk checks, and PNG decoding
 * all run on a bounded background pool so the render thread performs zero synchronous disk I/O.</p>
 */
public class FormThumbnailCache
{
    public static final int ATLAS_SIZE = 2048;
    public static final int TILE_SIZE = 128;
    public static final int GRID_COLS = ATLAS_SIZE / TILE_SIZE;
    public static final int MAX_SLOTS = GRID_COLS * GRID_COLS;

    private static final long BAKE_BUDGET_NS = 3_000_000L;
    private static final long TRANSIENT_RETRY_NS = 2_000_000_000L;
    private static final int IO_THREADS = 3;
    private static final int MAX_DEPTH = 8;

    private static final AtomicLong GLOBAL_VERSION = new AtomicLong();
    private static final AtomicLong DISK_EPOCH = new AtomicLong();
    private static final Matrix4f TEMP_ORTHO = new Matrix4f();

    private static final SlotAllocator ALLOCATOR = new SlotAllocator(MAX_SLOTS);
    private static final Map<String, Slot> SLOTS = new LinkedHashMap<>(MAX_SLOTS, 0.75F, true);
    private static final Map<Form, FormCacheState> FORM_STATES = new WeakHashMap<>();
    private static final LinkIndex LINK_INDEX = new LinkIndex();
    private static final Map<String, Long> TRANSIENT_RETRY_AT = new HashMap<>();

    private static final Set<String> DISK_MISSING = ConcurrentHashMap.newKeySet();
    private static final Set<ResolveKey> PENDING_RESOLVES = ConcurrentHashMap.newKeySet();
    private static final Set<String> PENDING_DISK_LOADS = ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<ResolvedThumbnail> READY_RESOLVES = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<DecodedThumbnail> READY_DISK_LOADS = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<Link> PENDING_LINK_INVALIDATIONS = new ConcurrentLinkedQueue<>();

    private static Framebuffer framebuffer;
    private static Texture atlasTexture;
    private static boolean framebufferFailed;
    private static boolean baking;

    private static long clearedVersion = -1L;
    private static long lastFrameEpoch = -1L;
    private static long frameStartNs;
    private static int bakesThisFrame;
    private static String packSignature = "";


    /**
     * Marks cached thumbnails stale from any thread (model reload, category refresh, resource reload).
     */
    public static void markDirty()
    {
        GLOBAL_VERSION.incrementAndGet();
    }


    /**
     * Queues a targeted invalidation for all cached thumbnails that reference {@code link}
     * (safe to call from any thread, including watchdog and async texture loaders).
     */
    public static void invalidateLink(Link link)
    {
        if (link == null)
        {
            return;
        }

        PENDING_LINK_INVALIDATIONS.add(link);
    }


    public static boolean isBaking()
    {
        return baking;
    }


    public static void beginFrame()
    {
        long epoch = RenderFrame.getEpoch();
        long version = GLOBAL_VERSION.get();

        if (epoch != lastFrameEpoch)
        {
            lastFrameEpoch = epoch;
            frameStartNs = System.nanoTime();
            bakesThisFrame = 0;
        }

        if (clearedVersion != version)
        {
            clear();
            clearedVersion = version;
            packSignature = readPackSignature();
        }

        drainPendingLinkInvalidations();
        drainReadyResolves();
        drainReadyDiskLoads();
    }


    public static void invalidate(Form form)
    {
        if (form == null)
        {
            return;
        }

        FormCacheState state = FORM_STATES.remove(form);

        if (state != null && state.diskKey != null)
        {
            evictSlotKey(state.diskKey);
        }
    }


    public static void clear()
    {
        SLOTS.clear();
        ALLOCATOR.reset();
        FORM_STATES.clear();
        LINK_INDEX.clear();
        TRANSIENT_RETRY_AT.clear();
        DISK_MISSING.clear();
        PENDING_RESOLVES.clear();
        PENDING_DISK_LOADS.clear();
        PENDING_LINK_INVALIDATIONS.clear();
        discardReadyResolves();
        discardReadyDiskLoads();
    }


    public static CacheStats clearDiskAndMemory()
    {
        DISK_EPOCH.incrementAndGet();
        clear();

        File dir = BBSMod.getThumbnailCacheFolder();

        clearCacheDirectory(dir);

        return inspectCacheDirectory(dir);
    }


    public static CacheStats getDiskStats()
    {
        return inspectCacheDirectory(BBSMod.getThumbnailCacheFolder());
    }


    public static void delete()
    {
        clear();

        if (framebuffer != null)
        {
            framebuffer.delete();
            framebuffer = null;
            atlasTexture = null;
        }

        framebufferFailed = false;
    }


    public static int[] fitSlotDimensions(int cellW, int cellH, int guiScale, int tileSize)
    {
        int w = Math.max(1, cellW * Math.max(1, guiScale));
        int h = Math.max(1, cellH * Math.max(1, guiScale));

        if (w <= tileSize && h <= tileSize)
        {
            return new int[] {w, h};
        }

        float scale = Math.min(tileSize / (float) w, tileSize / (float) h);

        return new int[]
        {
            Math.max(1, Math.round(w * scale)),
            Math.max(1, Math.round(h * scale))
        };
    }


    public static String hashKey(String input)
    {
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(24);

            for (int i = 0; i < 12 && i < hash.length; i++)
            {
                int b = hash[i] & 0xFF;

                if (b < 16)
                {
                    hex.append('0');
                }

                hex.append(Integer.toHexString(b));
            }

            return hex.toString();
        }
        catch (Exception e)
        {
            return Integer.toHexString(input.hashCode());
        }
    }


    public static void flipRows(ByteBuffer buffer, int rowBytes, int height)
    {
        if (buffer == null || rowBytes <= 0 || height <= 1)
        {
            return;
        }

        byte[] topRow = new byte[rowBytes];
        byte[] bottomRow = new byte[rowBytes];

        for (int y = 0; y < height / 2; y++)
        {
            int topOffset = y * rowBytes;
            int bottomOffset = (height - 1 - y) * rowBytes;

            buffer.position(topOffset);
            buffer.get(topRow, 0, rowBytes);
            buffer.position(bottomOffset);
            buffer.get(bottomRow, 0, rowBytes);

            buffer.position(topOffset);
            buffer.put(bottomRow, 0, rowBytes);
            buffer.position(bottomOffset);
            buffer.put(topRow, 0, rowBytes);
        }

        buffer.position(0);
    }


    /**
     * Returns {@code true} when at least one RGBA pixel has a non-zero alpha channel.
     * Does not mutate the buffer's position or limit.
     */
    public static boolean hasVisiblePixels(ByteBuffer rgba, int pixelCount)
    {
        if (rgba == null || pixelCount <= 0)
        {
            return false;
        }

        int totalBytes = pixelCount * 4;

        if (rgba.limit() < totalBytes)
        {
            return false;
        }

        for (int i = 3; i < totalBytes; i += 4)
        {
            if ((rgba.get(i) & 0xFF) != 0)
            {
                return true;
            }
        }

        return false;
    }


    /**
     * Returns {@code true} when a baked thumbnail capture is valid for disk persistence.
     */
    public static boolean shouldPersistCapture(boolean errorTextureBound, ByteBuffer rgba, int pixelCount)
    {
        return !errorTextureBound && hasVisiblePixels(rgba, pixelCount);
    }


    /**
     * Checks whether a cached form thumbnail entry still matches the requested tile size,
     * global cache generation, and form mutation version.
     */
    public static boolean isCacheStateValid(int cachedTexW, int cachedTexH, long cachedGlobalVersion, int cachedFormVersion, int texW, int texH, long globalVersion, int formVersion)
    {
        return cachedTexW == texW
            && cachedTexH == texH
            && cachedGlobalVersion == globalVersion
            && cachedFormVersion == formVersion;
    }


    /**
     * Checks whether an asynchronously resolved thumbnail still matches the form's current mutation version.
     */
    public static boolean isResolvedVersionCurrent(int resolvedFormVersion, int currentFormVersion)
    {
        return resolvedFormVersion == currentFormVersion;
    }


    public static CacheStats inspectCacheDirectory(File dir)
    {
        if (dir == null || !dir.isDirectory())
        {
            return new CacheStats(0, 0L);
        }

        File[] files = dir.listFiles();

        if (files == null)
        {
            return new CacheStats(0, 0L);
        }

        int count = 0;
        long bytes = 0L;

        for (File file : files)
        {
            if (file.isFile() && file.getName().endsWith(".png"))
            {
                count += 1;
                bytes += file.length();
            }
        }

        return new CacheStats(count, bytes);
    }


    public static boolean clearCacheDirectory(File dir)
    {
        if (dir == null || !dir.isDirectory())
        {
            return true;
        }

        File[] files = dir.listFiles();

        if (files == null)
        {
            return true;
        }

        boolean ok = true;

        for (File file : files)
        {
            if (file.isFile() && (file.getName().endsWith(".png") || file.getName().endsWith(".png.tmp")))
            {
                if (!file.delete())
                {
                    ok = false;
                }
            }
        }

        return ok;
    }


    /**
     * Renders a cached thumbnail for {@code form} inside {@code [x, y, x+w, y+h]}.
     * Returns {@code false} while resolving, loading from disk, awaiting async assets, or
     * when the per-frame bake budget is exhausted so callers can draw a cheap 2D placeholder.
     */
    public static boolean render(UIContext context, Form form, int x, int y, int w, int h)
    {
        if (form == null || w <= 0 || h <= 0 || !ensureFramebuffer())
        {
            return false;
        }

        drainPendingLinkInvalidations();

        int guiScale = Math.max(1, (int) Math.ceil(MinecraftClient.getInstance().getWindow().getScaleFactor()));
        int[] dims = fitSlotDimensions(w, h, guiScale, TILE_SIZE);
        int texW = dims[0];
        int texH = dims[1];
        boolean diskEnabled = BBSSettings.thumbnailDiskCache != null && BBSSettings.thumbnailDiskCache.get();

        int formVersion = form.getMutationVersion();
        FormCacheState state = FORM_STATES.get(form);

        if (state == null || !isCacheStateValid(state.texW, state.texH, state.globalVersion, state.formVersion, texW, texH, clearedVersion, formVersion))
        {
            if (state != null && state.formVersion != formVersion)
            {
                FORM_STATES.remove(form);
            }

            queueResolve(form, texW, texH, formVersion, diskEnabled);

            return false;
        }

        String diskKey = state.diskKey;

        if (diskKey == null)
        {
            return false;
        }

        Slot slot = SLOTS.get(diskKey);

        if (slot != null)
        {
            drawSlot(context, slot, x, y, w, h);

            return true;
        }

        if (PENDING_DISK_LOADS.contains(diskKey))
        {
            return false;
        }

        Long retryAt = TRANSIENT_RETRY_AT.get(diskKey);

        if (retryAt != null && System.nanoTime() < retryAt)
        {
            return false;
        }

        if (diskEnabled && !DISK_MISSING.contains(diskKey) && retryAt == null)
        {
            queueDiskLoad(diskKey, texW, texH);

            return false;
        }

        if (!isFormReady(form, 0))
        {
            return false;
        }

        if (bakesThisFrame > 0 && System.nanoTime() - frameStartNs >= BAKE_BUDGET_NS)
        {
            return false;
        }

        slot = allocateSlot(diskKey, texW, texH);

        if (slot == null)
        {
            return false;
        }

        bakesThisFrame += 1;

        boolean valid = bakeSlot(context, form, slot, w, h, diskKey, diskEnabled);

        if (!valid)
        {
            ALLOCATOR.release(slot.slotIndex);
            TRANSIENT_RETRY_AT.put(diskKey, System.nanoTime() + TRANSIENT_RETRY_NS);

            return false;
        }

        TRANSIENT_RETRY_AT.remove(diskKey);
        SLOTS.put(diskKey, slot);
        drawSlot(context, slot, x, y, w, h);

        return true;
    }


    private static void evictSlotKey(String diskKey)
    {
        Slot removed = SLOTS.remove(diskKey);

        if (removed != null)
        {
            ALLOCATOR.release(removed.slotIndex);
        }

        LINK_INDEX.removeKey(diskKey);
        TRANSIENT_RETRY_AT.remove(diskKey);
        DISK_MISSING.remove(diskKey);
    }


    private static void drainPendingLinkInvalidations()
    {
        if (PENDING_LINK_INVALIDATIONS.isEmpty())
        {
            return;
        }

        Set<String> affectedKeys = new HashSet<>();

        while (!PENDING_LINK_INVALIDATIONS.isEmpty())
        {
            Link link = PENDING_LINK_INVALIDATIONS.poll();

            if (link == null)
            {
                break;
            }

            Set<String> keys = LINK_INDEX.removeLink(link);

            if (keys != null)
            {
                affectedKeys.addAll(keys);
            }
        }

        if (affectedKeys.isEmpty())
        {
            return;
        }

        for (String key : affectedKeys)
        {
            Slot removed = SLOTS.remove(key);

            if (removed != null)
            {
                ALLOCATOR.release(removed.slotIndex);
            }

            TRANSIENT_RETRY_AT.remove(key);
            DISK_MISSING.remove(key);
        }

        Iterator<Map.Entry<Form, FormCacheState>> iterator = FORM_STATES.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<Form, FormCacheState> entry = iterator.next();

            if (affectedKeys.contains(entry.getValue().diskKey))
            {
                iterator.remove();
            }
        }
    }


    private static Slot allocateSlot(String diskKey, int texW, int texH)
    {
        int slotIndex = ALLOCATOR.acquire();

        if (slotIndex < 0)
        {
            Iterator<Map.Entry<String, Slot>> eldest = SLOTS.entrySet().iterator();

            if (eldest.hasNext())
            {
                Map.Entry<String, Slot> entry = eldest.next();

                slotIndex = entry.getValue().slotIndex;
                TRANSIENT_RETRY_AT.remove(entry.getKey());
                eldest.remove();
            }
        }

        if (slotIndex < 0)
        {
            return null;
        }

        int col = slotIndex % GRID_COLS;
        int row = slotIndex / GRID_COLS;

        return new Slot(slotIndex, col * TILE_SIZE, row * TILE_SIZE, texW, texH);
    }


    private static void queueResolve(Form form, int texW, int texH, int formVersion, boolean diskEnabled)
    {
        ResolveKey resolveKey = new ResolveKey(form, texW, texH, formVersion);

        if (!PENDING_RESOLVES.add(resolveKey))
        {
            return;
        }

        long epoch = DISK_EPOCH.get();
        long globalVersion = clearedVersion;
        String currentPack = packSignature;
        File cacheDir = BBSMod.getThumbnailCacheFolder();

        BBSExecutors.io().submit(() ->
        {
            Pixels decoded = null;
            String diskKey = null;
            Set<Link> links = new HashSet<>();
            boolean diskMissing = true;

            try
            {
                if (epoch != DISK_EPOCH.get() || globalVersion != GLOBAL_VERSION.get())
                {
                    return;
                }

                BaseType data = FormUtils.toData(form);

                if (data == null)
                {
                    return;
                }

                StringBuilder sb = new StringBuilder();

                sb.append(DataToString.toString(data, false));
                sb.append('|').append(currentPack);
                collectAssetStampsAndLinks(form, sb, links, 0);

                diskKey = hashKey(sb.toString()) + "_" + texW + "x" + texH;

                if (diskEnabled && !DISK_MISSING.contains(diskKey))
                {
                    File pngFile = new File(cacheDir, diskKey + ".png");

                    if (pngFile.isFile())
                    {
                        decoded = decodePngFile(pngFile, texW, texH, epoch);
                        diskMissing = decoded == null;
                    }
                }

                if (epoch == DISK_EPOCH.get() && globalVersion == GLOBAL_VERSION.get())
                {
                    READY_RESOLVES.add(new ResolvedThumbnail(form, texW, texH, epoch, globalVersion, formVersion, diskKey, links, decoded, diskMissing));
                    decoded = null;
                }
            }
            catch (Exception ignored)
            {}
            finally
            {
                if (decoded != null)
                {
                    decoded.delete();
                }

                PENDING_RESOLVES.remove(resolveKey);
            }
        });
    }


    private static void drainReadyResolves()
    {
        if (READY_RESOLVES.isEmpty())
        {
            return;
        }

        int uploads = 0;

        while (!READY_RESOLVES.isEmpty())
        {
            ResolvedThumbnail resolved = READY_RESOLVES.peek();

            if (resolved == null)
            {
                break;
            }

            if (resolved.pixels != null && uploads > 0 && System.nanoTime() - frameStartNs >= BAKE_BUDGET_NS)
            {
                break;
            }

            READY_RESOLVES.poll();

            try
            {
                if (resolved.epoch != DISK_EPOCH.get() || resolved.globalVersion != clearedVersion)
                {
                    continue;
                }

                if (!isResolvedVersionCurrent(resolved.formVersion, resolved.form.getMutationVersion()))
                {
                    continue;
                }

                FORM_STATES.put(resolved.form, new FormCacheState(resolved.diskKey, resolved.texW, resolved.texH, resolved.globalVersion, resolved.formVersion));
                LINK_INDEX.register(resolved.diskKey, resolved.links);

                if (resolved.diskMissing)
                {
                    DISK_MISSING.add(resolved.diskKey);
                }
                else
                {
                    DISK_MISSING.remove(resolved.diskKey);
                }

                if (resolved.pixels != null && !SLOTS.containsKey(resolved.diskKey) && ensureFramebuffer())
                {
                    Slot slot = allocateSlot(resolved.diskKey, resolved.texW, resolved.texH);

                    if (slot != null)
                    {
                        atlasTexture.bind();
                        atlasTexture.uploadSubTexture(slot.x, slot.y, resolved.texW, resolved.texH, 0, 0, resolved.texW, resolved.pixels.getBuffer());
                        SLOTS.put(resolved.diskKey, slot);
                        TRANSIENT_RETRY_AT.remove(resolved.diskKey);
                        uploads += 1;
                    }
                }
            }
            finally
            {
                if (resolved.pixels != null)
                {
                    resolved.pixels.delete();
                }
            }
        }
    }


    private static void drainReadyDiskLoads()
    {
        if (READY_DISK_LOADS.isEmpty() || !ensureFramebuffer())
        {
            return;
        }

        int uploads = 0;

        while (!READY_DISK_LOADS.isEmpty())
        {
            if (uploads > 0 && System.nanoTime() - frameStartNs >= BAKE_BUDGET_NS)
            {
                break;
            }

            DecodedThumbnail decoded = READY_DISK_LOADS.poll();

            if (decoded == null)
            {
                break;
            }

            try
            {
                if (decoded.epoch != DISK_EPOCH.get() || SLOTS.containsKey(decoded.diskKey))
                {
                    continue;
                }

                Slot slot = allocateSlot(decoded.diskKey, decoded.texW, decoded.texH);

                if (slot == null)
                {
                    continue;
                }

                atlasTexture.bind();
                atlasTexture.uploadSubTexture(slot.x, slot.y, decoded.texW, decoded.texH, 0, 0, decoded.texW, decoded.pixels.getBuffer());
                SLOTS.put(decoded.diskKey, slot);
                TRANSIENT_RETRY_AT.remove(decoded.diskKey);
                uploads += 1;
            }
            finally
            {
                decoded.pixels.delete();
            }
        }
    }


    private static void discardReadyResolves()
    {
        while (!READY_RESOLVES.isEmpty())
        {
            ResolvedThumbnail resolved = READY_RESOLVES.poll();

            if (resolved != null && resolved.pixels != null)
            {
                resolved.pixels.delete();
            }
        }
    }


    private static void discardReadyDiskLoads()
    {
        while (!READY_DISK_LOADS.isEmpty())
        {
            DecodedThumbnail decoded = READY_DISK_LOADS.poll();

            if (decoded != null)
            {
                decoded.pixels.delete();
            }
        }
    }


    private static Pixels decodePngFile(File pngFile, int texW, int texH, long epoch)
    {
        Pixels pixels = null;

        try
        {
            if (epoch != DISK_EPOCH.get() || !pngFile.isFile())
            {
                return null;
            }

            try (InputStream stream = new FileInputStream(pngFile))
            {
                pixels = Pixels.fromPNGStream(stream);
            }

            if (pixels != null && pixels.bits == 4 && pixels.width == texW && pixels.height == texH && epoch == DISK_EPOCH.get())
            {
                flipRows(pixels.getBuffer(), pixels.width * 4, pixels.height);
                pixels.rewindBuffer();

                Pixels result = pixels;

                pixels = null;

                return result;
            }
        }
        catch (Exception ignored)
        {}
        finally
        {
            if (pixels != null)
            {
                pixels.delete();
            }
        }

        return null;
    }


    private static void queueDiskLoad(String diskKey, int texW, int texH)
    {
        if (!PENDING_DISK_LOADS.add(diskKey))
        {
            return;
        }

        long epoch = DISK_EPOCH.get();
        File pngFile = new File(BBSMod.getThumbnailCacheFolder(), diskKey + ".png");

        BBSExecutors.io().submit(() ->
        {
            Pixels pixels = null;

            try
            {
                pixels = decodePngFile(pngFile, texW, texH, epoch);

                if (pixels != null && epoch == DISK_EPOCH.get())
                {
                    READY_DISK_LOADS.add(new DecodedThumbnail(diskKey, texW, texH, epoch, pixels));
                    pixels = null;
                }
                else
                {
                    DISK_MISSING.add(diskKey);
                }
            }
            catch (Exception e)
            {
                DISK_MISSING.add(diskKey);
            }
            finally
            {
                if (pixels != null)
                {
                    pixels.delete();
                }

                PENDING_DISK_LOADS.remove(diskKey);
            }
        });
    }


    private static void queueDiskSave(String diskKey, Pixels capture)
    {
        long epoch = DISK_EPOCH.get();
        File dir = BBSMod.getThumbnailCacheFolder();

        DISK_MISSING.remove(diskKey);

        BBSExecutors.io().submit(() ->
        {
            try
            {
                if (epoch != DISK_EPOCH.get())
                {
                    return;
                }

                if (!dir.exists() && !dir.mkdirs())
                {
                    return;
                }

                flipRows(capture.getBuffer(), capture.width * 4, capture.height);
                capture.rewindBuffer();

                File tmp = new File(dir, diskKey + ".png.tmp");
                File target = new File(dir, diskKey + ".png");

                PNGEncoder.writeToFile(capture, tmp);

                if (epoch == DISK_EPOCH.get())
                {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                else
                {
                    tmp.delete();
                }
            }
            catch (Exception ignored)
            {}
            finally
            {
                capture.delete();
            }
        });
    }


    private static void collectAssetStampsAndLinks(Form form, StringBuilder sb, Set<Link> links, int depth)
    {
        if (depth > MAX_DEPTH || form == null)
        {
            return;
        }

        if (form instanceof ModelForm modelForm)
        {
            String id = modelForm.model.get();

            if (!id.isEmpty())
            {
                File modelDir = BBSMod.getProvider().getFile(Link.assets("models/" + id));

                if (modelDir != null && modelDir.isDirectory())
                {
                    long maxModified = modelDir.lastModified();
                    File[] files = modelDir.listFiles();

                    if (files != null)
                    {
                        for (File file : files)
                        {
                            if (file.isFile() && file.lastModified() > maxModified)
                            {
                                maxModified = file.lastModified();
                            }
                        }
                    }

                    sb.append('|').append(id).append(':').append(maxModified);
                }
            }
        }

        for (BaseValue value : form.getAll())
        {
            if (value instanceof ValueLink valueLink && valueLink.get() != null)
            {
                Link link = valueLink.get();

                collectLinkReferences(link, links, 0);

                File file = BBSMod.getProvider().getFile(link);

                if (file != null)
                {
                    sb.append('|').append(link.toString()).append(':').append(file.lastModified());
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child != null)
            {
                collectAssetStampsAndLinks(child, sb, links, depth + 1);
            }
        }
    }


    private static void collectLinkReferences(Link link, Set<Link> links, int depth)
    {
        if (link == null || depth > MAX_DEPTH)
        {
            return;
        }

        links.add(link);

        if (link instanceof MultiLink multi)
        {
            for (FilteredLink child : multi.children)
            {
                if (child != null && child.path != null)
                {
                    collectLinkReferences(child.path, links, depth + 1);
                }
            }
        }
    }


    private static String readPackSignature()
    {
        try
        {
            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc != null && mc.getResourcePackManager() != null)
            {
                return String.join(",", mc.getResourcePackManager().getEnabledIds());
            }
        }
        catch (Exception ignored)
        {}

        return "";
    }


    private static void drawSlot(UIContext context, Slot slot, int x, int y, int w, int h)
    {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        context.batcher.texturedBox(
            GameRenderer::getPositionTexColorProgram,
            atlasTexture.id,
            Colors.WHITE,
            x, y, w, h,
            slot.x, slot.y + slot.h,
            slot.x + slot.w, slot.y,
            ATLAS_SIZE, ATLAS_SIZE
        );
    }


    private static boolean bakeSlot(UIContext context, Form form, Slot slot, int w, int h, String diskKey, boolean diskEnabled)
    {
        context.batcher.flush();

        int[] prevViewport = UIUtils.currentViewport();
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] prevScissor = new int[4];

        if (scissorEnabled)
        {
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, prevScissor);
        }

        float[] prevClearColor = new float[4];

        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, prevClearColor);

        Matrix4f prevProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter prevSorter = RenderSystem.getVertexSorting();
        Matrix4f prevMV = new Matrix4f(RenderSystem.getModelViewMatrix());
        Vector3f prevLight0 = RenderSystem.shaderLightDirections[0];
        Vector3f prevLight1 = RenderSystem.shaderLightDirections[1];
        boolean queueWasActive = FormTranslucentQueue.suspend();
        boolean renderLastWasActive = FormRenderLast.suspend();

        Matrix4fStack renderStack = RenderSystem.getModelViewStack();
        MatrixStack guiStack = context.batcher.getContext().getMatrices();
        TextureManager textures = BBSModClient.getTextures();

        framebuffer.bind();
        RenderSystem.viewport(slot.x, slot.y, slot.w, slot.h);
        RenderSystem.enableScissor(slot.x, slot.y, slot.w, slot.h);
        RenderSystem.clearColor(0F, 0F, 0F, 0F);
        RenderSystem.clearDepth(1D);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);

        RenderSystem.setProjectionMatrix(TEMP_ORTHO.setOrtho(0F, w, h, 0F, -1000F, 1000F), VertexSorter.BY_Z);
        renderStack.pushMatrix();
        renderStack.identity();
        RenderSystem.applyModelViewMatrix();

        guiStack.push();
        guiStack.peek().getPositionMatrix().identity();
        guiStack.peek().getNormalMatrix().identity();

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableBlend();

        baking = true;
        textures.resetErrorBound();

        try
        {
            FormUtilsClient.renderPreview(form, context, 0, 0, w, h);
            context.batcher.flush();

            boolean errorBound = textures.wasErrorBound();

            if (errorBound || textures.wasLoadingBound())
            {
                return false;
            }

            int pixelCount = slot.w * slot.h;
            ByteBuffer raw = MemoryUtil.memAlloc(pixelCount * 4);

            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
            GL11.glReadPixels(slot.x, slot.y, slot.w, slot.h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, raw);

            if (!shouldPersistCapture(errorBound, raw, pixelCount))
            {
                MemoryUtil.memFree(raw);

                return false;
            }

            if (diskEnabled && diskKey != null)
            {
                queueDiskSave(diskKey, new Pixels(raw, slot.w, slot.h));
            }
            else
            {
                MemoryUtil.memFree(raw);
            }

            return true;
        }
        finally
        {
            baking = false;

            guiStack.pop();

            renderStack.popMatrix();
            renderStack.pushMatrix();
            renderStack.identity();
            renderStack.mul(prevMV);
            RenderSystem.applyModelViewMatrix();
            renderStack.popMatrix();

            RenderSystem.setProjectionMatrix(prevProj, prevSorter);
            RenderSystem.setShaderLights(prevLight0, prevLight1);
            FormTranslucentQueue.restore(queueWasActive);
            FormRenderLast.restore(renderLastWasActive);

            RenderSystem.clearColor(prevClearColor[0], prevClearColor[1], prevClearColor[2], prevClearColor[3]);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            UIUtils.restoreViewport(prevViewport);

            if (scissorEnabled)
            {
                RenderSystem.enableScissor(prevScissor[0], prevScissor[1], prevScissor[2], prevScissor[3]);
            }
            else
            {
                RenderSystem.disableScissor();
            }

            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            RenderSystem.disableDepthTest();
        }
    }


    private static boolean ensureFramebuffer()
    {
        if (framebufferFailed)
        {
            return false;
        }

        if (framebuffer != null && atlasTexture != null && atlasTexture.isValid())
        {
            return true;
        }

        delete();

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        Framebuffer fbo = new Framebuffer();

        try
        {
            Texture texture = new Texture();

            texture.setSize(ATLAS_SIZE, ATLAS_SIZE);
            texture.setFilter(GL11.GL_LINEAR);
            texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
            texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);

            Renderbuffer depth = new Renderbuffer();

            depth.resize(ATLAS_SIZE, ATLAS_SIZE);

            fbo.deleteTextures().attach(texture, GL30.GL_COLOR_ATTACHMENT0);
            fbo.attach(depth);

            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE)
            {
                fbo.delete();
                framebufferFailed = true;

                return false;
            }

            framebuffer = fbo;
            atlasTexture = texture;

            return true;
        }
        catch (RuntimeException | Error e)
        {
            fbo.delete();
            framebufferFailed = true;

            return false;
        }
        finally
        {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        }
    }


    private static boolean isFormReady(Form form, int depth)
    {
        if (depth > MAX_DEPTH || form == null)
        {
            return true;
        }

        if (form instanceof ModelForm modelForm)
        {
            String id = modelForm.model.get();

            if (!id.isEmpty() && ModelFormRenderer.getModel(modelForm) == null && BBSModClient.getModels().isPending(id))
            {
                return false;
            }
        }

        if (form instanceof VideoForm videoForm)
        {
            FormRenderer renderer = FormUtilsClient.getRenderer(videoForm);

            if (renderer instanceof VideoFormRenderer videoRenderer && !videoRenderer.isPreviewReady())
            {
                return false;
            }
        }

        for (BaseValue value : form.getAll())
        {
            if (value instanceof ValueLink valueLink && !isLinkReady(valueLink.get(), 0))
            {
                return false;
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child != null && !isFormReady(child, depth + 1))
            {
                return false;
            }
        }

        return true;
    }


    private static boolean isLinkReady(Link link, int depth)
    {
        if (link == null || depth > MAX_DEPTH)
        {
            return true;
        }

        if (PlayerSkins.isPending(link))
        {
            return false;
        }

        if (link instanceof MultiLink multi)
        {
            if (MultiLinkThread.isPending(multi))
            {
                return false;
            }

            for (FilteredLink child : multi.children)
            {
                if (child != null && !isLinkReady(child.path, depth + 1))
                {
                    return false;
                }
            }
        }

        return true;
    }


    /**
     * Pure-Java slot allocator supporting capacity-bounded reuse and reset for tests.
     */
    public static class SlotAllocator
    {
        private final int capacity;
        private final boolean[] used;
        private int cursor;


        public SlotAllocator(int capacity)
        {
            this.capacity = capacity;
            this.used = new boolean[capacity];
        }


        public int acquire()
        {
            for (int i = 0; i < this.capacity; i++)
            {
                int index = (this.cursor + i) % this.capacity;

                if (!this.used[index])
                {
                    this.used[index] = true;
                    this.cursor = (index + 1) % this.capacity;

                    return index;
                }
            }

            return -1;
        }


        public void release(int index)
        {
            if (index >= 0 && index < this.capacity)
            {
                this.used[index] = false;
            }
        }


        public void reset()
        {
            for (int i = 0; i < this.capacity; i++)
            {
                this.used[i] = false;
            }

            this.cursor = 0;
        }
    }


    /**
     * Pure-Java reverse index between content disk keys and referenced texture links.
     */
    public static class LinkIndex
    {
        private final Map<Link, Set<String>> linkToKeys = new HashMap<>();
        private final Map<String, Set<Link>> keyToLinks = new HashMap<>();


        public void register(String diskKey, Set<Link> links)
        {
            if (diskKey == null)
            {
                return;
            }

            this.removeKey(diskKey);

            if (links == null || links.isEmpty())
            {
                return;
            }

            Set<Link> copy = new HashSet<>(links);

            this.keyToLinks.put(diskKey, copy);

            for (Link link : copy)
            {
                if (link != null)
                {
                    this.linkToKeys.computeIfAbsent(link, (ignored) -> new HashSet<>()).add(diskKey);
                }
            }
        }


        public Set<String> removeLink(Link link)
        {
            Set<String> keys = this.linkToKeys.remove(link);

            if (keys == null || keys.isEmpty())
            {
                return Collections.emptySet();
            }

            Set<String> affected = new HashSet<>(keys);

            for (String key : affected)
            {
                Set<Link> links = this.keyToLinks.remove(key);

                if (links == null)
                {
                    continue;
                }

                for (Link other : links)
                {
                    if (other.equals(link))
                    {
                        continue;
                    }

                    Set<String> otherKeys = this.linkToKeys.get(other);

                    if (otherKeys != null)
                    {
                        otherKeys.remove(key);

                        if (otherKeys.isEmpty())
                        {
                            this.linkToKeys.remove(other);
                        }
                    }
                }
            }

            return affected;
        }


        public void removeKey(String diskKey)
        {
            Set<Link> links = this.keyToLinks.remove(diskKey);

            if (links == null)
            {
                return;
            }

            for (Link link : links)
            {
                Set<String> keys = this.linkToKeys.get(link);

                if (keys != null)
                {
                    keys.remove(diskKey);

                    if (keys.isEmpty())
                    {
                        this.linkToKeys.remove(link);
                    }
                }
            }
        }


        public void clear()
        {
            this.linkToKeys.clear();
            this.keyToLinks.clear();
        }


        public int size()
        {
            return this.keyToLinks.size();
        }


        public boolean containsKey(String diskKey)
        {
            return this.keyToLinks.containsKey(diskKey);
        }
    }


    public static class CacheStats
    {
        public final int count;
        public final long bytes;


        public CacheStats(int count, long bytes)
        {
            this.count = count;
            this.bytes = bytes;
        }
    }


    private static class FormCacheState
    {
        private final String diskKey;
        private final int texW;
        private final int texH;
        private final long globalVersion;
        private final int formVersion;


        public FormCacheState(String diskKey, int texW, int texH, long globalVersion, int formVersion)
        {
            this.diskKey = diskKey;
            this.texW = texW;
            this.texH = texH;
            this.globalVersion = globalVersion;
            this.formVersion = formVersion;
        }
    }


    private static class ResolveKey
    {
        private final Form form;
        private final int identityHash;
        private final int texW;
        private final int texH;
        private final int formVersion;


        public ResolveKey(Form form, int texW, int texH, int formVersion)
        {
            this.form = form;
            this.identityHash = System.identityHashCode(form);
            this.texW = texW;
            this.texH = texH;
            this.formVersion = formVersion;
        }


        @Override
        public int hashCode()
        {
            int result = this.identityHash;

            result = 31 * result + this.texW;
            result = 31 * result + this.texH;
            result = 31 * result + this.formVersion;

            return result;
        }


        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof ResolveKey other))
            {
                return false;
            }

            return this.form == other.form
                && this.texW == other.texW
                && this.texH == other.texH
                && this.formVersion == other.formVersion;
        }
    }


    private static class Slot
    {
        private final int slotIndex;
        private final int x;
        private final int y;
        private final int w;
        private final int h;


        public Slot(int slotIndex, int x, int y, int w, int h)
        {
            this.slotIndex = slotIndex;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }


    private static class ResolvedThumbnail
    {
        private final Form form;
        private final int texW;
        private final int texH;
        private final long epoch;
        private final long globalVersion;
        private final int formVersion;
        private final String diskKey;
        private final Set<Link> links;
        private final Pixels pixels;
        private final boolean diskMissing;


        public ResolvedThumbnail(Form form, int texW, int texH, long epoch, long globalVersion, int formVersion, String diskKey, Set<Link> links, Pixels pixels, boolean diskMissing)
        {
            this.form = form;
            this.texW = texW;
            this.texH = texH;
            this.epoch = epoch;
            this.globalVersion = globalVersion;
            this.formVersion = formVersion;
            this.diskKey = diskKey;
            this.links = links;
            this.pixels = pixels;
            this.diskMissing = diskMissing;
        }
    }


    private static class DecodedThumbnail
    {
        private final String diskKey;
        private final int texW;
        private final int texH;
        private final long epoch;
        private final Pixels pixels;


        public DecodedThumbnail(String diskKey, int texW, int texH, long epoch, Pixels pixels)
        {
            this.diskKey = diskKey;
            this.texW = texW;
            this.texH = texH;
            this.epoch = epoch;
            this.pixels = pixels;
        }
    }
}
