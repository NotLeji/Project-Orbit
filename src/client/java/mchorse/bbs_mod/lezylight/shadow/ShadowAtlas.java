package mchorse.bbs_mod.lezylight.shadow;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Single 2D depth and colour-transmittance atlas holding every shadowed light's tiles.
 */
public final class ShadowAtlas
{
    public static final int MIN_TILE_SIZE = 512;
    public static final int MAX_TILE_SIZE = 8192;
    public static final int DEFAULT_TILE_SIZE = 1024;
    public static final float NEAR = 0.05F;

    private static final int[] SIDE_LADDER = {8192, 12288, 16384, 24576, 32768};
    private static final int STALE_FRAMES = 2;
    private static final int GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX = 0x9049;
    private static final long RESERVE_KB = Long.getLong("lezylight.shadow.vramreserve", 2560L) * 1024L;
    private static final boolean NO_VRAM_BUDGET = System.getProperty("lezylight.shadow.novram") != null;
    private static final boolean DEBUG = System.getProperty("lezylight.shadow.debug") != null;
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");

    public static int TILE_SIZE = DEFAULT_TILE_SIZE;
    public static int TILES_ACROSS = SIDE_LADDER[0] / DEFAULT_TILE_SIZE;
    public static int TILE_COUNT = TILES_ACROSS * TILES_ACROSS;

    private static int requestedTile = DEFAULT_TILE_SIZE;
    private static int sideStep;
    private static int budgetStep = LezyLightAPI.shadowMemoryStep();
    private static boolean depth16 = LezyLightAPI.shadowDepth16();
    private static int driverMax = SIDE_LADDER[0];
    private static boolean measured;
    private static int refusedSide = Integer.MAX_VALUE;
    private static boolean outOfMemory;
    private static boolean growPending;
    private static boolean nvxMeasured;
    private static boolean nvxAvailable;
    private static int lastVramLogSide;
    private static int lastStaticVramLogSize;

    private static int texture = -1;
    private static int colorTexture = -1;
    private static int fbo = -1;
    private static int staticTexture = -1;
    private static int staticColorTexture = -1;
    private static int staticFbo = -1;

    private static long[] OWNER = new long[0];
    private static int[] LAST_USED = new int[0];
    private static final Map<Long, Integer> LEASES = new HashMap<>();

    private static int frame;
    private static boolean lastLeaseExisting;
    private static int[] subRect;


    /**
     * Returns whether dedicated GPU memory telemetry is available (false on integrated iGPUs like Intel UHD).
     */
    public static boolean isDedicatedGpu()
    {
        if (!nvxMeasured)
        {
            availableKb();
        }

        return nvxAvailable;
    }


    /**
     * Returns whether the last {@link #lease} call kept an existing tile assignment.
     */
    public static boolean lastLeaseWasExisting()
    {
        return lastLeaseExisting;
    }


    /**
     * Returns the OpenGL depth texture id of the shadow atlas.
     */
    public static int getTexture()
    {
        return texture;
    }


    /**
     * Returns the OpenGL RGBA16 colour transmittance texture id of the shadow atlas.
     */
    public static int getColorTexture()
    {
        return colorTexture;
    }


    private static int maxSide()
    {
        int cappedBudget = SIDE_LADDER[Math.max(0, Math.min(budgetStep, SIDE_LADDER.length - 1))];

        return Math.min(driverMax, Math.min(cappedBudget, vramFitSide()));
    }


    private static long availableKb()
    {
        if (NO_VRAM_BUDGET)
        {
            return Long.MAX_VALUE;
        }

        if (!nvxMeasured)
        {
            nvxMeasured = true;
            nvxAvailable = GL.getCapabilities().GL_NVX_gpu_memory_info;

            if (!nvxAvailable)
            {
                log("shadow atlas: GL_NVX_gpu_memory_info is absent — VRAM budget off,"
                    + " the memory setting is the only cap");
            }
        }

        return nvxAvailable ? GL11.glGetInteger(GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX) : Long.MAX_VALUE;
    }


    private static int vramFitSide()
    {
        long budget = availableKb() - RESERVE_KB;
        int fit = SIDE_LADDER[0];

        if (budget > 0L)
        {
            long bytesPerTexel = depth16 ? 10L : 12L;

            for (int side : SIDE_LADDER)
            {
                if ((long) side * side * bytesPerTexel / 1024L <= budget)
                {
                    fit = side;
                }
                else
                {
                    break;
                }
            }
        }

        return fit;
    }


    private static int sideFor(int step)
    {
        return Math.min(SIDE_LADDER[Math.min(step, SIDE_LADDER.length - 1)], maxSide());
    }


    private static boolean canGrow()
    {
        return sideStep + 1 < SIDE_LADDER.length
            && sideFor(sideStep) < maxSide()
            && sideFor(sideStep + 1) < refusedSide;
    }


    private static int startStep()
    {
        for (int i = 0; i < SIDE_LADDER.length; i++)
        {
            if (sideFor(i) / TILE_SIZE >= 3)
            {
                return i;
            }
        }

        return SIDE_LADDER.length - 1;
    }


    private static int clampTile(int wanted)
    {
        int tile = Math.max(MIN_TILE_SIZE, Math.min(wanted, MAX_TILE_SIZE));

        while (tile > MIN_TILE_SIZE && tile > maxSide() / 3)
        {
            tile >>= 1;
        }

        return tile;
    }


    private static void measure()
    {
        if (measured)
        {
            return;
        }

        measured = true;
        driverMax = Math.min(SIDE_LADDER[SIDE_LADDER.length - 1],
            GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE));
    }


    /**
     * Allocates the shadow atlas textures and framebuffer on first use.
     */
    public static void ensure()
    {
        if (texture != -1 || outOfMemory)
        {
            return;
        }

        measure();
        requestedTile = LezyLightAPI.shadowTileSize();
        budgetStep = LezyLightAPI.shadowMemoryStep();
        depth16 = LezyLightAPI.shadowDepth16();
        TILE_SIZE = clampTile(requestedTile);
        sideStep = Math.max(sideStep, startStep());

        while (sideStep >= 0)
        {
            TILES_ACROSS = Math.max(1, sideFor(sideStep) / TILE_SIZE);
            TILE_COUNT = TILES_ACROSS * TILES_ACROSS;

            if (OWNER.length < TILE_COUNT)
            {
                OWNER = new long[TILE_COUNT];
                LAST_USED = new int[TILE_COUNT];
            }

            if (TILES_ACROSS * TILE_SIZE < refusedSide && allocate())
            {
                return;
            }

            sideStep--;
        }

        sideStep = 0;
        outOfMemory = true;
        log("shadow atlas: no size could be allocated — lights render without shadows."
            + " Lower the quality setting or free VRAM.");
    }


    private static long megabytes(int side)
    {
        return (long) side * side * (depth16 ? 10L : 12L) / (1024L * 1024L);
    }


    private static int depthInternalFormat()
    {
        return depth16 ? GL14.GL_DEPTH_COMPONENT16 : GL14.GL_DEPTH_COMPONENT24;
    }


    private static boolean allocate()
    {
        int size = TILE_SIZE * TILES_ACROSS;

        for (int i = 0; i < 32 && GL11.glGetError() != GL11.GL_NO_ERROR; i++)
        {}

        texture = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(texture);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_BORDER);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_BORDER);
        GL11.glTexParameterfv(GL11.GL_TEXTURE_2D, GL13.GL_TEXTURE_BORDER_COLOR, new float[] {1F, 1F, 1F, 1F});
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, depthInternalFormat(),
            size, size, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null);

        colorTexture = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(colorTexture);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_BORDER);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_BORDER);
        GL11.glTexParameterfv(GL11.GL_TEXTURE_2D, GL13.GL_TEXTURE_BORDER_COLOR, new float[] {1F, 1F, 1F, 1F});
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA16,
            size, size, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_SHORT, null);

        if (GL11.glGetError() != GL11.GL_NO_ERROR)
        {
            GlStateManager._deleteTexture(texture);
            GlStateManager._deleteTexture(colorTexture);
            texture = -1;
            colorTexture = -1;
            refusedSide = Math.min(refusedSide, size);
            log("shadow atlas: driver refused " + size + "^2 (~" + megabytes(size)
                + " MiB) — stepping down");

            return false;
        }

        fbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
            GL11.GL_TEXTURE_2D, texture, 0);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
            GL11.GL_TEXTURE_2D, colorTexture, 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);

        for (int i = 0; i < TILE_COUNT; i++)
        {
            OWNER[i] = Long.MIN_VALUE;
        }

        log("shadow atlas: " + TILES_ACROSS + "x" + TILES_ACROSS + " tiles of " + TILE_SIZE + "px ("
            + size + "^2, ~" + megabytes(size) + " MiB), ceiling " + maxSide());

        return true;
    }


    private static void discard()
    {
        if (texture != -1)
        {
            GlStateManager._deleteTexture(texture);
        }

        if (colorTexture != -1)
        {
            GlStateManager._deleteTexture(colorTexture);
        }

        if (fbo != -1)
        {
            GlStateManager._glDeleteFramebuffers(fbo);
        }

        if (staticTexture != -1)
        {
            GlStateManager._deleteTexture(staticTexture);
        }

        if (staticColorTexture != -1)
        {
            GlStateManager._deleteTexture(staticColorTexture);
        }

        if (staticFbo != -1)
        {
            GlStateManager._glDeleteFramebuffers(staticFbo);
        }

        staticTexture = -1;
        staticColorTexture = -1;
        staticFbo = -1;
        texture = -1;
        colorTexture = -1;
        fbo = -1;
        LEASES.clear();
        OWNER = new long[0];
        LAST_USED = new int[0];
    }


    /**
     * Returns whether the mirrored static shadow layer is allocated.
     */
    public static boolean staticAllocated()
    {
        return staticFbo != -1;
    }


    /**
     * Lazily allocates the static mirror layer matching the live atlas formats and dimensions.
     */
    public static void ensureStatic()
    {
        if (staticFbo != -1 || texture == -1)
        {
            return;
        }

        int previousFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int size = TILE_SIZE * TILES_ACROSS;

        if ((long) size * size * (depth16 ? 10L : 12L) / 1024L > availableKb() - RESERVE_KB)
        {
            if (size != lastStaticVramLogSize)
            {
                lastStaticVramLogSize = size;
                log("shadow atlas: VRAM budget refused static layer (" + size + "^2)");
            }

            return;
        }

        for (int i = 0; i < 32 && GL11.glGetError() != GL11.GL_NO_ERROR; i++)
        {}

        staticTexture = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(staticTexture);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_BORDER);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_BORDER);
        GL11.glTexParameterfv(GL11.GL_TEXTURE_2D, GL13.GL_TEXTURE_BORDER_COLOR, new float[] {1F, 1F, 1F, 1F});
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, depthInternalFormat(),
            size, size, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null);

        staticColorTexture = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(staticColorTexture);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_BORDER);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_BORDER);
        GL11.glTexParameterfv(GL11.GL_TEXTURE_2D, GL13.GL_TEXTURE_BORDER_COLOR, new float[] {1F, 1F, 1F, 1F});
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA16,
            size, size, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_SHORT, null);

        if (GL11.glGetError() != GL11.GL_NO_ERROR)
        {
            GlStateManager._deleteTexture(staticTexture);
            GlStateManager._deleteTexture(staticColorTexture);
            staticTexture = -1;
            staticColorTexture = -1;
            log("shadow atlas: driver refused static layer (" + size + "^2)");

            return;
        }

        staticFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, staticFbo);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
            GL11.GL_TEXTURE_2D, staticTexture, 0);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
            GL11.GL_TEXTURE_2D, staticColorTexture, 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFbo);
    }


    /**
     * Advances the atlas frame counter and processes pending quality changes or growth.
     */
    public static void beginFrame()
    {
        frame++;

        int wanted = LezyLightAPI.shadowTileSize();
        int wantedBudget = LezyLightAPI.shadowMemoryStep();
        boolean wantedDepth16 = LezyLightAPI.shadowDepth16();

        if (wanted != requestedTile || wantedBudget != budgetStep || wantedDepth16 != depth16)
        {
            log("shadow quality changed: tile " + requestedTile + "px -> " + wanted
                + "px, memory cap " + SIDE_LADDER[budgetStep] + "^2 -> " + SIDE_LADDER[wantedBudget]
                + "^2, depth16=" + wantedDepth16);

            requestedTile = wanted;
            budgetStep = wantedBudget;
            depth16 = wantedDepth16;
            sideStep = 0;
            growPending = false;
            outOfMemory = false;
            discard();
            ensure();

            return;
        }

        if (growPending)
        {
            growPending = false;

            if (texture != -1 && canGrow())
            {
                sideStep++;
                log("shadow atlas full — growing to " + sideFor(sideStep) + "^2");
                discard();
                ensure();
            }
            else if (texture != -1 && sideStep + 1 < SIDE_LADDER.length
                && SIDE_LADDER[sideStep + 1] <= Math.min(driverMax,
                    SIDE_LADDER[Math.max(0, Math.min(budgetStep, SIDE_LADDER.length - 1))])
                && SIDE_LADDER[sideStep + 1] > vramFitSide()
                && SIDE_LADDER[sideStep + 1] != lastVramLogSide)
            {
                lastVramLogSide = SIDE_LADDER[sideStep + 1];
                log("shadow atlas: VRAM budget refused growth to " + SIDE_LADDER[sideStep + 1]
                    + "^2 (~" + megabytes(SIDE_LADDER[sideStep + 1]) + " MiB)");
            }
        }
    }


    /**
     * Pre-sizes the atlas before rendering a frame if {@code minTiles} exceeds current capacity.
     */
    public static void ensureCapacity(int minTiles)
    {
        if (texture == -1 || outOfMemory || minTiles <= TILE_COUNT)
        {
            return;
        }

        int targetStep = sideStep;

        while (targetStep + 1 < SIDE_LADDER.length
            && sideFor(targetStep) < maxSide()
            && sideFor(targetStep + 1) < refusedSide)
        {
            int nextAcross = Math.max(1, sideFor(targetStep + 1) / TILE_SIZE);

            targetStep++;

            if (nextAcross * nextAcross >= minTiles)
            {
                break;
            }
        }

        if (targetStep > sideStep)
        {
            sideStep = targetStep;
            growPending = false;
            log("shadow atlas pre-sized to " + sideFor(sideStep) + "^2 for " + minTiles + " tiles");
            discard();
            ensure();
        }
    }


    /**
     * Returns whether the shadow atlas matches active quality settings with no pending resize.
     */
    public static boolean isReady()
    {
        return (texture != -1 || outOfMemory)
            && !growPending
            && requestedTile == LezyLightAPI.shadowTileSize()
            && budgetStep == LezyLightAPI.shadowMemoryStep()
            && depth16 == LezyLightAPI.shadowDepth16();
    }


    private static void log(String message)
    {
        LOG.info(message);
    }


    private static int freeTileCount()
    {
        int free = 0;

        for (int i = 0; i < TILE_COUNT; i++)
        {
            if (OWNER[i] == Long.MIN_VALUE)
            {
                free++;
            }
        }

        return free;
    }


    private static int longestFreeRun()
    {
        int longest = 0;
        int current = 0;

        for (int i = 0; i < TILE_COUNT; i++)
        {
            if (OWNER[i] == Long.MIN_VALUE)
            {
                current++;
                longest = Math.max(longest, current);
            }
            else
            {
                current = 0;
            }
        }

        return longest;
    }


    /**
     * Leases {@code count} consecutive tiles for {@code lightId}, or {@code -1} if full.
     */
    public static int lease(long lightId, int count)
    {
        lastLeaseExisting = false;

        if (texture == -1)
        {
            return -1;
        }

        Integer existing = LEASES.get(lightId);

        if (existing != null)
        {
            boolean ownsAll = existing + count <= TILE_COUNT;

            if (ownsAll)
            {
                for (int i = existing; i < existing + count; i++)
                {
                    if (OWNER[i] != lightId)
                    {
                        ownsAll = false;

                        break;
                    }
                }
            }

            if (ownsAll)
            {
                touch(existing, count);
                lastLeaseExisting = true;

                return existing;
            }

            release(lightId);
        }

        int start = findRun(count, false);

        if (start < 0)
        {
            start = findRun(count, true);
        }

        if (start < 0)
        {
            if (canGrow())
            {
                growPending = true;
            }

            if (DEBUG)
            {
                log("lease failed: lightId=" + lightId + " count=" + count
                    + " free=" + freeTileCount() + "/" + TILE_COUNT
                    + " longestRun=" + longestFreeRun());
            }

            return -1;
        }

        for (int i = start; i < start + count; i++)
        {
            long previous = OWNER[i];

            if (previous != Long.MIN_VALUE)
            {
                LEASES.remove(previous);
            }

            OWNER[i] = lightId;
            LAST_USED[i] = frame;
        }

        LEASES.put(lightId, start);

        return start;
    }


    private static void touch(int start, int count)
    {
        for (int i = start; i < Math.min(start + count, TILE_COUNT); i++)
        {
            LAST_USED[i] = frame;
        }
    }


    private static int findRun(int count, boolean allowStale)
    {
        for (int start = 0; start + count <= TILE_COUNT; start++)
        {
            boolean usable = true;

            for (int i = start; i < start + count; i++)
            {
                boolean free = OWNER[i] == Long.MIN_VALUE;
                boolean stale = allowStale && frame - LAST_USED[i] >= STALE_FRAMES;

                if (!free && !stale)
                {
                    usable = false;

                    break;
                }
            }

            if (usable)
            {
                return start;
            }
        }

        return -1;
    }


    /**
     * Binds and clears {@code tile} in the shadow atlas.
     */
    public static void beginTile(int tile)
    {
        rebindTile(tile);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._clearColor(1F, 1F, 1F, 1F);
        GlStateManager._clearDepth(1D);
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, false);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GlStateManager._colorMask(false, false, false, false);
    }


    /**
     * Narrows subsequent tile scissors to tile-local {@code rect}, or {@code null} for full tile.
     */
    public static void setSubRect(int[] rect)
    {
        subRect = rect;
    }


    /**
     * Rebinds the atlas framebuffer, viewport, and scissor for {@code tile} without clearing.
     */
    public static void rebindTile(int tile)
    {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);

        int x = (tile % TILES_ACROSS) * TILE_SIZE;
        int y = (tile / TILES_ACROSS) * TILE_SIZE;

        GlStateManager._viewport(x, y, TILE_SIZE, TILE_SIZE);
        GlStateManager._enableScissorTest();

        if (subRect != null)
        {
            int x0 = Math.max(0, Math.min(TILE_SIZE, subRect[0]));
            int y0 = Math.max(0, Math.min(TILE_SIZE, subRect[1]));
            int x1 = Math.max(x0, Math.min(TILE_SIZE, subRect[2]));
            int y1 = Math.max(y0, Math.min(TILE_SIZE, subRect[3]));

            GlStateManager._scissorBox(x + x0, y + y0, x1 - x0, y1 - y0);

            return;
        }

        GlStateManager._scissorBox(x, y, TILE_SIZE, TILE_SIZE);
    }


    /**
     * Restores the caller framebuffer, viewport, and scissor state after atlas rendering.
     */
    public static void end(int previousFbo, int[] previousViewport)
    {
        GlStateManager._disableScissorTest();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFbo);
        GlStateManager._viewport(previousViewport[0], previousViewport[1],
            previousViewport[2], previousViewport[3]);
    }


    /**
     * Binds and clears {@code tile} in the static mirror layer.
     */
    public static void beginStaticTile(int tile)
    {
        rebindStaticTile(tile);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._clearColor(1F, 1F, 1F, 1F);
        GlStateManager._clearDepth(1D);
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, false);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GlStateManager._colorMask(false, false, false, false);
    }


    /**
     * Rebinds the static mirror framebuffer, viewport, and scissor for {@code tile}.
     */
    public static void rebindStaticTile(int tile)
    {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, staticFbo);

        int x = (tile % TILES_ACROSS) * TILE_SIZE;
        int y = (tile / TILES_ACROSS) * TILE_SIZE;

        GlStateManager._viewport(x, y, TILE_SIZE, TILE_SIZE);
        GlStateManager._enableScissorTest();
        GlStateManager._scissorBox(x, y, TILE_SIZE, TILE_SIZE);
    }


    /**
     * Copies {@code count} static mirror tiles over the live atlas (depth and colour transmittance).
     */
    public static void blitStaticToLive(int firstTile, int count)
    {
        blitStaticToLive(firstTile, count, -1, null);
    }


    /**
     * Copies static mirror tiles for faces in {@code faceMask}, optionally clipped per face by {@code rects}.
     */
    public static void blitStaticToLive(int firstTile, int count, int faceMask, int[] rects)
    {
        if (staticFbo == -1)
        {
            return;
        }

        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissorWas = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, staticFbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
        GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);

        if (scissorWas)
        {
            GlStateManager._disableScissorTest();
        }

        for (int i = 0; i < count; i++)
        {
            if ((faceMask & (1 << i)) == 0)
            {
                continue;
            }

            int tile = firstTile + i;
            int x = (tile % TILES_ACROSS) * TILE_SIZE;
            int y = (tile / TILES_ACROSS) * TILE_SIZE;
            int x0 = rects == null ? 0 : Math.max(0, Math.min(TILE_SIZE, rects[i * 4]));
            int y0 = rects == null ? 0 : Math.max(0, Math.min(TILE_SIZE, rects[i * 4 + 1]));
            int x1 = rects == null ? TILE_SIZE : Math.max(x0, Math.min(TILE_SIZE, rects[i * 4 + 2]));
            int y1 = rects == null ? TILE_SIZE : Math.max(y0, Math.min(TILE_SIZE, rects[i * 4 + 3]));

            if (x1 == x0 || y1 == y0)
            {
                continue;
            }

            GL30.glBlitFramebuffer(x + x0, y + y0, x + x1, y + y1,
                x + x0, y + y0, x + x1, y + y1,
                GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        }

        GL11.glReadBuffer(GL11.GL_NONE);
        GL11.glDrawBuffer(GL11.GL_NONE);

        if (scissorWas)
        {
            GlStateManager._enableScissorTest();
        }

        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
    }


    /**
     * Releases any tile lease held by {@code lightId}.
     */
    public static void release(long lightId)
    {
        Integer start = LEASES.remove(lightId);

        if (start == null)
        {
            return;
        }

        for (int i = 0; i < TILE_COUNT; i++)
        {
            if (OWNER[i] == lightId)
            {
                OWNER[i] = Long.MIN_VALUE;
            }
        }
    }


    private ShadowAtlas()
    {}
}
