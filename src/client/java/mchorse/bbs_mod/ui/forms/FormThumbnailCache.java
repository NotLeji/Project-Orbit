package mchorse.bbs_mod.ui.forms;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.FormRenderLast;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Offscreen 2048x2048 thumbnail atlas for {@link FormCellRenderer}, turning 60-90 live 3D cell
 * renders and scissored depth clears per frame into single textured quads while budgeting new bakes.
 */
public class FormThumbnailCache
{
    public static final int ATLAS_SIZE = 2048;
    public static final int TILE_SIZE = 128;
    public static final int GRID_COLS = ATLAS_SIZE / TILE_SIZE;
    public static final int MAX_SLOTS = GRID_COLS * GRID_COLS;

    private static final long BAKE_BUDGET_NS = 3_000_000L;

    private static final AtomicLong GLOBAL_VERSION = new AtomicLong();
    private static final Matrix4f TEMP_ORTHO = new Matrix4f();

    private static Framebuffer framebuffer;
    private static Texture atlasTexture;
    private static boolean framebufferFailed;
    private static boolean baking;

    private static long clearedVersion = -1L;
    private static long frameStartNs;
    private static int bakesThisFrame;

    private static final SlotAllocator ALLOCATOR = new SlotAllocator(MAX_SLOTS);
    private static final Map<CacheKey, Slot> SLOTS = new LinkedHashMap<>(MAX_SLOTS, 0.75F, true);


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
        }
    }


    public static void invalidate(Form form)
    {
        if (form == null || SLOTS.isEmpty())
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


    /**
     * Renders a cached thumbnail for {@code form} inside {@code [x, y, x+w, y+h]}, baking at most
     * the per-frame time budget on cache misses. Returns false if FBO initialization failed.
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

        if (!isFormReady(form, 0))
        {
            return false;
        }

        if (bakesThisFrame > 0 && System.nanoTime() - frameStartNs >= BAKE_BUDGET_NS)
        {
            return true;
        }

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
            return false;
        }

        int col = slotIndex % GRID_COLS;
        int row = slotIndex / GRID_COLS;

        slot = new Slot(slotIndex, col * TILE_SIZE, row * TILE_SIZE, texW, texH);

        bakeSlot(context, form, slot, w, h);
        SLOTS.put(key, slot);
        bakesThisFrame += 1;

        drawSlot(context, slot, x, y, w, h);

        return true;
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


    private static void bakeSlot(UIContext context, Form form, Slot slot, int w, int h)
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
}
