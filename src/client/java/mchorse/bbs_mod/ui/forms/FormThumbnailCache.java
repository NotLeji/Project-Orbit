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
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.Pixels;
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
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Offscreen 2048x2048 thumbnail atlas for {@link FormCellRenderer} with optional persistent PNG
 * cache under {@code config/bbs/settings/thumbnail_cache/}. Turns 60-90 live 3D cell renders and
 * scissored depth clears per frame into single textured quads while keeping cold starts fast.
 */
public class FormThumbnailCache
{
    public static final int ATLAS_SIZE = 2048;
    public static final int TILE_SIZE = 128;
    public static final int GRID_COLS = ATLAS_SIZE / TILE_SIZE;
    public static final int MAX_SLOTS = GRID_COLS * GRID_COLS;

    private static final long BAKE_BUDGET_NS = 3_000_000L;

    private static final AtomicLong GLOBAL_VERSION = new AtomicLong();
    private static final AtomicLong DISK_EPOCH = new AtomicLong();
    private static final Matrix4f TEMP_ORTHO = new Matrix4f();

    private static final SlotAllocator ALLOCATOR = new SlotAllocator(MAX_SLOTS);
    private static final Map<CacheKey, Slot> SLOTS = new LinkedHashMap<>(MAX_SLOTS, 0.75F, true);
    private static final Map<Form, String> FORM_SIGNATURES = new WeakHashMap<>();
    private static final Set<String> DISK_MISSING = ConcurrentHashMap.newKeySet();
    private static final Set<String> PENDING_DISK_LOADS = ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<DecodedThumbnail> READY_DISK_LOADS = new ConcurrentLinkedQueue<>();

    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor((runnable) ->
    {
        Thread thread = new Thread(runnable, "BBS thumbnail cache IO");

        thread.setDaemon(true);

        return thread;
    });

    private static Framebuffer framebuffer;
    private static Texture atlasTexture;
    private static boolean framebufferFailed;
    private static boolean baking;

    private static long clearedVersion = -1L;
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


    public static boolean isBaking()
    {
        return baking;
    }


    public static void beginFrame()
    {
        frameStartNs = System.nanoTime();
        bakesThisFrame = 0;

        long version = GLOBAL_VERSION.get();

        if (clearedVersion != version)
        {
            clear();
            clearedVersion = version;
            packSignature = readPackSignature();
        }

        drainReadyDiskLoads();
    }


    public static void invalidate(Form form)
    {
        if (form == null)
        {
            return;
        }

        FORM_SIGNATURES.remove(form);

        if (SLOTS.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<CacheKey, Slot>> iterator = SLOTS.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<CacheKey, Slot> entry = iterator.next();
            Form cached = entry.getKey().formRef.get();

            if (cached == null || cached == form)
            {
                ALLOCATOR.release(entry.getValue().slotIndex);
                iterator.remove();
            }
        }
    }


    public static void clear()
    {
        SLOTS.clear();
        ALLOCATOR.reset();
        FORM_SIGNATURES.clear();
        DISK_MISSING.clear();
        PENDING_DISK_LOADS.clear();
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
     * Renders a cached thumbnail for {@code form} inside {@code [x, y, x+w, y+h]}, decoding from
     * disk cache asynchronously or baking within the per-frame time budget on cache misses.
     */
    public static boolean render(UIContext context, Form form, int x, int y, int w, int h)
    {
        if (form == null || w <= 0 || h <= 0 || !ensureFramebuffer())
        {
            return false;
        }

        int guiScale = Math.max(1, (int) Math.ceil(MinecraftClient.getInstance().getWindow().getScaleFactor()));
        int[] dims = fitSlotDimensions(w, h, guiScale, TILE_SIZE);
        int texW = dims[0];
        int texH = dims[1];

        CacheKey key = new CacheKey(form, w, h, texW, texH);
        Slot slot = SLOTS.get(key);

        if (slot != null)
        {
            drawSlot(context, slot, x, y, w, h);

            return true;
        }

        boolean diskEnabled = BBSSettings.thumbnailDiskCache != null && BBSSettings.thumbnailDiskCache.get();
        String diskKey = diskEnabled ? getOrComputeDiskKey(form, texW, texH) : null;

        if (diskKey != null && !DISK_MISSING.contains(diskKey))
        {
            if (PENDING_DISK_LOADS.contains(diskKey))
            {
                return true;
            }

            File pngFile = new File(BBSMod.getThumbnailCacheFolder(), diskKey + ".png");

            if (pngFile.isFile())
            {
                queueDiskLoad(key, diskKey, pngFile, texW, texH);

                return true;
            }

            DISK_MISSING.add(diskKey);
        }

        if (!isFormReady(form, 0))
        {
            return false;
        }

        if (bakesThisFrame > 0 && System.nanoTime() - frameStartNs >= BAKE_BUDGET_NS)
        {
            return true;
        }

        slot = allocateSlot(texW, texH);

        if (slot == null)
        {
            return false;
        }

        bakeSlot(context, form, slot, w, h, diskKey);
        SLOTS.put(key, slot);
        bakesThisFrame += 1;

        drawSlot(context, slot, x, y, w, h);

        return true;
    }


    private static Slot allocateSlot(int texW, int texH)
    {
        int slotIndex = ALLOCATOR.acquire();

        if (slotIndex < 0)
        {
            Iterator<Map.Entry<CacheKey, Slot>> eldest = SLOTS.entrySet().iterator();

            if (eldest.hasNext())
            {
                slotIndex = eldest.next().getValue().slotIndex;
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
                if (decoded.epoch != DISK_EPOCH.get() || decoded.key.formRef.get() == null)
                {
                    continue;
                }

                if (SLOTS.containsKey(decoded.key))
                {
                    continue;
                }

                Slot slot = allocateSlot(decoded.texW, decoded.texH);

                if (slot == null)
                {
                    continue;
                }

                atlasTexture.bind();
                atlasTexture.uploadSubTexture(slot.x, slot.y, decoded.texW, decoded.texH, 0, 0, decoded.texW, decoded.pixels.getBuffer());
                SLOTS.put(decoded.key, slot);
                uploads += 1;
            }
            finally
            {
                decoded.pixels.delete();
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


    private static void queueDiskLoad(CacheKey key, String diskKey, File pngFile, int texW, int texH)
    {
        if (!PENDING_DISK_LOADS.add(diskKey))
        {
            return;
        }

        long epoch = DISK_EPOCH.get();

        IO_EXECUTOR.submit(() ->
        {
            Pixels pixels = null;

            try
            {
                if (epoch != DISK_EPOCH.get() || !pngFile.isFile())
                {
                    DISK_MISSING.add(diskKey);

                    return;
                }

                try (InputStream stream = new FileInputStream(pngFile))
                {
                    pixels = Pixels.fromPNGStream(stream);
                }

                if (pixels != null && pixels.bits == 4 && pixels.width == texW && pixels.height == texH && epoch == DISK_EPOCH.get())
                {
                    flipRows(pixels.getBuffer(), pixels.width * 4, pixels.height);
                    pixels.rewindBuffer();
                    READY_DISK_LOADS.add(new DecodedThumbnail(key, texW, texH, epoch, pixels));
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

        IO_EXECUTOR.submit(() ->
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


    private static String getOrComputeDiskKey(Form form, int texW, int texH)
    {
        String signature = FORM_SIGNATURES.get(form);

        if (signature == null)
        {
            BaseType data = FormUtils.toData(form);

            if (data == null)
            {
                return null;
            }

            StringBuilder sb = new StringBuilder();

            sb.append(DataToString.toString(data, false));
            sb.append('|').append(packSignature);
            collectAssetStamps(form, sb, 0);
            signature = hashKey(sb.toString());
            FORM_SIGNATURES.put(form, signature);
        }

        return signature + "_" + texW + "x" + texH;
    }


    private static void collectAssetStamps(Form form, StringBuilder sb, int depth)
    {
        if (depth > 8 || form == null)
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
                File file = BBSMod.getProvider().getFile(valueLink.get());

                if (file != null)
                {
                    sb.append('|').append(valueLink.get().toString()).append(':').append(file.lastModified());
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child != null)
            {
                collectAssetStamps(child, sb, depth + 1);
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


    private static void bakeSlot(UIContext context, Form form, Slot slot, int w, int h, String diskKey)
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

        try
        {
            FormUtilsClient.renderPreview(form, context, 0, 0, w, h);
            context.batcher.flush();

            if (diskKey != null)
            {
                ByteBuffer raw = MemoryUtil.memAlloc(slot.w * slot.h * 4);

                GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
                GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
                GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
                GL11.glReadPixels(slot.x, slot.y, slot.w, slot.h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, raw);

                queueDiskSave(diskKey, new Pixels(raw, slot.w, slot.h));
            }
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
        if (depth > 8 || form == null)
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


    private static class CacheKey
    {
        private final WeakReference<Form> formRef;
        private final int identityHash;
        private final int cellW;
        private final int cellH;
        private final int texW;
        private final int texH;


        public CacheKey(Form form, int cellW, int cellH, int texW, int texH)
        {
            this.formRef = new WeakReference<>(form);
            this.identityHash = System.identityHashCode(form);
            this.cellW = cellW;
            this.cellH = cellH;
            this.texW = texW;
            this.texH = texH;
        }


        @Override
        public int hashCode()
        {
            int result = this.identityHash;

            result = 31 * result + this.cellW;
            result = 31 * result + this.cellH;
            result = 31 * result + this.texW;
            result = 31 * result + this.texH;

            return result;
        }


        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof CacheKey other))
            {
                return false;
            }

            Form a = this.formRef.get();
            Form b = other.formRef.get();

            return a != null && a == b
                && this.cellW == other.cellW
                && this.cellH == other.cellH
                && this.texW == other.texW
                && this.texH == other.texH;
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


    private static class DecodedThumbnail
    {
        private final CacheKey key;
        private final int texW;
        private final int texH;
        private final long epoch;
        private final Pixels pixels;


        public DecodedThumbnail(CacheKey key, int texW, int texH, long epoch, Pixels pixels)
        {
            this.key = key;
            this.texW = texW;
            this.texH = texH;
            this.epoch = epoch;
            this.pixels = pixels;
        }
    }
}
