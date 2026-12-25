package mchorse.bbs_mod.lezylight.shadow;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.film.ProjectMatrices;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.lezylight.collect.GlassFormCollector;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Renders each shadow-casting light's block, entity, BBS-form, and stained-glass occluders into the shadow atlas.
 */
public final class ShadowMapper
{
    private static final Vector3f[] FACE_DIR =
    {
        new Vector3f(1F, 0F, 0F), new Vector3f(-1F, 0F, 0F),
        new Vector3f(0F, 1F, 0F), new Vector3f(0F, -1F, 0F),
        new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F)
    };

    private static final Vector3f[] FACE_UP =
    {
        new Vector3f(0F, -1F, 0F), new Vector3f(0F, -1F, 0F),
        new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F),
        new Vector3f(0F, -1F, 0F), new Vector3f(0F, -1F, 0F)
    };

    private static final int FULL_BRIGHT = LightmapTextureManager.pack(15, 15);
    private static final float WIDE_SPOT_COS = 0.5F;

    private static final boolean DEBUG = System.getProperty("lezylight.shadow.debug") != null;
    private static final boolean NO_SKIP = System.getProperty("lezylight.shadow.noskip") != null;
    private static final boolean NO_ACTOR_OFFSET = System.getProperty("lezylight.shadow.nooffset") != null;
    private static final boolean NO_ACTOR_TILE = System.getProperty("lezylight.shadow.noactor") != null;
    private static final boolean NO_STATIC_LIVE = System.getProperty("lezylight.opt.nostaticlive") != null;
    private static final boolean ACTOR_STATIC = System.getProperty("lezylight.shadow.actorstatic") != null;
    private static final boolean ACTOR_DEBUG = System.getProperty("lezylight.shadow.actordebug") != null;
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");

    private static final int[] ACTOR_SLOT_TARGET = new int[Light.ACTOR_SLOTS];
    private static final int[] SUB_RECT = new int[4];

    private static int frame;
    private static int frameShadowedCount;
    private static int staticRebaked;
    private static int blitted;
    private static boolean active;
    private static ShaderProgram glassShader;
    private static int tilesSkipped;
    private static int tilesRendered;
    private static long lastActorDebug;
    private static VertexBuffer glassFormScratch;
    private static int glassFormsFrame = -1;
    private static int glassFormsOriginX;
    private static int glassFormsOriginY;
    private static int glassFormsOriginZ;
    private static boolean actorDepthOffset;
    private static boolean suppressActorOffset;


    /**
     * Sets the shader program used to write stained-glass transmittance and depth into the colour atlas.
     */
    public static void setGlassShader(ShaderProgram shader)
    {
        glassShader = shader;
    }


    /**
     * Returns whether shadow atlas rendering is currently active on the render thread.
     */
    public static boolean isActive()
    {
        return active;
    }


    /**
     * Returns whether {@code light} uses a 6-face cube shadow map rather than a single frustum tile.
     */
    public static boolean usesCube(Light light)
    {
        return light.type != Light.Type.SPOT || light.cosOuter < WIDE_SPOT_COS;
    }


    /**
     * Re-applies persisted shadow tile and matrix metadata to a freshly collected light instance.
     */
    public static void applyPersisted(Light light)
    {
        ShadowStateCache.applyPersisted(light);
    }


    /**
     * Releases persisted shadow and actor tile leases when an occluder entry is pruned.
     */
    public static void forget(long lightId)
    {
        ShadowStateCache.forget(lightId);
        ShadowCandidates.removePending(lightId);
    }


    /**
     * Returns whether two lights match within cached epsilon tolerance for headless verification.
     */
    public static boolean isSameCachedStateForTest(Light a, Light b, int tileCount)
    {
        return ShadowStateCache.isSameCachedState(a, b, tileCount);
    }


    /**
     * Exposes per-face caster rectangle union logic for headless verification.
     */
    public static int[] mergeRectsForTest(int[] cur, int curMask, int[] saved, int savedMask,
        int baseTiles, int tileSize)
    {
        return ShadowCasters.mergeRectsWithTile(cur, curMask, saved, savedMask, baseTiles, tileSize);
    }


    /**
     * Verifies dynamic-only cache reuse does not ratchet cached static transform state across frames.
     */
    public static boolean detectCumulativeDriftOnDynamicReuseForTest(double step, int steps)
    {
        return ShadowStateCache.detectCumulativeDriftOnDynamicReuse(step, steps);
    }


    /**
     * Exposes AUTO split-cache threshold logic for headless verification.
     */
    public static boolean shouldUseSplitForTest(int mode, boolean dedicatedGpu, int shadowedCount)
    {
        return ShadowCandidates.shouldUseSplit(mode, dedicatedGpu, shadowedCount);
    }


    /**
     * Returns whether all shadow-casting lights and atlas allocations are settled for video export.
     */
    public static boolean isReadyForExport()
    {
        for (Light light : LightRegistry.getLights())
        {
            if (ShadowCandidates.castsShadow(light))
            {
                return ShadowAtlas.isReady() && !ShadowCandidates.hasPending();
            }
        }

        return true;
    }


    /**
     * Exposes camera-facing light culling for headless verification.
     */
    public static boolean isCulledForTest(double camX, double camY, double camZ, Quaternionf rotation, Light light)
    {
        return ShadowCandidates.isCulled(camX, camY, camZ, rotation, light);
    }


    /**
     * Exposes view-frustum sphere culling for headless verification.
     */
    public static boolean isCulledForTest(double camX, double camY, double camZ, Matrix4f viewProj, Light light)
    {
        return ShadowCandidates.isCulled(camX, camY, camZ, viewProj, light);
    }


    /**
     * Exposes round-robin dynamic cadence skip logic for headless verification.
     */
    public static boolean isCadenceSkipForTest(int frameIndex, long lightId, int cadence,
        boolean exporting, boolean noDynCadence)
    {
        return ShadowCandidates.isCadenceSkip(frameIndex, lightId, cadence, exporting, noDynCadence);
    }


    /**
     * Renders shadow maps for all active shadow-casting lights using {@code viewProj} for frustum culling.
     */
    public static void renderAll(List<Light> lights, Matrix4f viewProj)
    {
        int previousFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int[] previousViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, previousViewport);
        ShadowCandidates.setFrustum(viewProj);

        try
        {
            renderAll(lights, previousFbo, previousViewport);
        }
        finally
        {
            ShadowCandidates.clearFrustum();
        }
    }


    private static float tickDelta()
    {
        return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
    }


    private static void renderAll(List<Light> lights, int previousFbo, int[] previousViewport)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;

        if (world == null)
        {
            return;
        }

        Vec3d cam = mc.gameRenderer.getCamera().getPos();
        int neededTiles = ShadowCandidates.prepare(lights, cam);

        if (ShadowCandidates.count() == 0)
        {
            return;
        }

        frameShadowedCount = ShadowCandidates.count();
        frame++;

        float td = tickDelta();

        ShadowCandidates.resetRebakeBudgets(LezyLightAPI.isExporting(), LezyLightAPI.rebakeBudget());
        ShadowCasters.collectFrame(world, td);

        ShadowAtlas.ensure();
        ShadowAtlas.beginFrame();
        ShadowAtlas.ensureCapacity(neededTiles);

        if (glassShader == null)
        {
            glassShader = BBSShaders.getLightGlassProgram();
        }

        ShaderProgram shader = GameRenderer.getPositionProgram();

        if (shader == null)
        {
            return;
        }

        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.colorMask(false, false, false, false);

        List<Light> snapshot = ShadowCandidates.orderedSnapshot();

        active = true;

        try
        {
            for (Light light : snapshot)
            {
                renderLight(light, world, shader, td);
            }
        }
        finally
        {
            active = false;
        }

        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enableCull();
        ShadowAtlas.end(previousFbo, previousViewport);
        OccluderCache.prune(frame, 60);

        if (DEBUG && frame % 300 == 0)
        {
            LOG.info("shadow tiles: {} skipped / {} rendered (static={}, blits={}, pending={})",
                tilesSkipped, tilesRendered, staticRebaked, blitted, ShadowCandidates.pendingCount());
        }
    }


    private static boolean useFastShadows()
    {
        return ShadowCandidates.shouldUseSplit(LezyLightAPI.fastShadowsMode(), ShadowAtlas.isDedicatedGpu(), frameShadowedCount);
    }


    private static boolean reuseDynamicAndActors(Light light, ShadowStateCache.Persisted saved, List<double[]> actors,
        int first, long id)
    {
        if (saved.lastActorCount != actors.size())
        {
            return false;
        }

        for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
        {
            if (saved.actorTile[slot] >= 0
                && ShadowAtlas.lease(ShadowStateCache.actorId(id, slot), 1) != saved.actorTile[slot])
            {
                return false;
            }
        }

        applyPersisted(light);
        tilesSkipped++;

        return light.shadowTile == first;
    }


    private static void renderLight(Light light, ClientWorld world, ShaderProgram shader, float tickDelta)
    {
        long id = ShadowStateCache.idOf(light);

        if (!ShadowCandidates.isNoCull() && ShadowCandidates.isCulled(light))
        {
            applyPersisted(light);

            return;
        }

        boolean point = usesCube(light);
        int baseTiles = point ? 6 : 1;
        int first = ShadowAtlas.lease(id, baseTiles);
        boolean leaseKept = ShadowAtlas.lastLeaseWasExisting();

        if (first < 0)
        {
            if (DEBUG)
            {
                LOG.info("shadow map skipped: {} at [{}, {}, {}] (tiles={}, id={})",
                    light.type, light.x, light.y, light.z, baseTiles, id);
            }

            return;
        }

        ShadowStateCache.Persisted sticky = ShadowStateCache.get(id);
        float occRadius = Math.min(light.range, 48F);
        boolean paidBudget = false;
        boolean allowOccBuild = true;

        if (!ShadowCandidates.isNoBudget() && !LezyLightAPI.isExporting()
            && OccluderCache.needsBuild(id, light.x, light.y, light.z, occRadius))
        {
            allowOccBuild = ShadowCandidates.consumeRebakeBudget(id, sticky == null);
            paidBudget = allowOccBuild;
        }

        OccluderCache.Entry occluders = OccluderCache.get(id, world,
            light.x, light.y, light.z, occRadius, frame, allowOccBuild);

        if (occluders == null)
        {
            if (sticky != null)
            {
                reuseStaleMap(light, sticky, first, leaseKept);
            }

            return;
        }

        ShadowCasters.gatherForLight(world, light, tickDelta, frame);

        List<double[]> actors = !light.affectEntities || NO_ACTOR_TILE || !LezyLightAPI.qualityActorTiles()
            ? Collections.emptyList() : ActorShadowTiles.nearestActors(light, sticky);
        ShadowStateCache.Persisted saved = ShadowStateCache.getOrCreate(id);
        int dynMask = ShadowCasters.dynamicFaceMask(light, FACE_DIR);

        if (!point)
        {
            dynMask = dynMask != 0 ? 1 : 0;
        }

        boolean hasDynamic = dynMask != 0;
        float far = Math.max(light.range, ShadowAtlas.NEAR + 0.15F);
        Matrix4f[] views = new Matrix4f[baseTiles];
        Matrix4f[] projections = new Matrix4f[baseTiles];

        setupFaceMatrices(light, occluders, point, far, views, projections);

        boolean cadenceSkip = ShadowCandidates.isCadenceSkip(frame, id);

        if (useFastShadows() && !NO_STATIC_LIVE)
        {
            renderLightSplit(light, occluders, shader, saved, actors, first, leaseKept,
                id, baseTiles, far, hasDynamic, dynMask, views, projections, paidBudget, cadenceSkip);

            return;
        }

        /* Un-split baseline: redraw all base tiles unless static/unchanged or cadence-skipped. */
        if (!NO_SKIP && leaseKept && saved.valid && saved.tile == first
            && occluders.builtFrame != frame
            && saved.sameState(light, baseTiles))
        {
            if (!hasDynamic && !saved.hadDynamic)
            {
                light.shadowTile = first;
                light.shadowMatrix.set(saved.matrix);
                tilesSkipped++;

                return;
            }

            if (hasDynamic && saved.hadDynamic && cadenceSkip
                && reuseDynamicAndActors(light, saved, actors, first, id))
            {
                return;
            }
        }

        tilesRendered++;

        for (int i = 0; i < baseTiles; i++)
        {
            ShadowAtlas.setSubRect(null);
            ShadowAtlas.beginTile(first + i);
            drawOccluders(occluders, views[i], projections[i], shader);
            renderEntities(views[i], projections[i], first + i,
                occluders.originX, occluders.originY, occluders.originZ,
                light, light.range, tickDelta, point ? FACE_DIR[i] : null);
            reassertPassState(first + i, false);
            renderGlass(occluders, views[i], projections[i], first + i, far, false, true, true);
        }

        finishLight(light, occluders, shader, saved, actors, first, id, baseTiles,
            hasDynamic, dynMask, null, true);
    }


    private static void setupFaceMatrices(Light light, OccluderCache.Entry occluders, boolean point,
        float far, Matrix4f[] views, Matrix4f[] projections)
    {
        float lx = (float) (light.x - occluders.originX);
        float ly = (float) (light.y - occluders.originY);
        float lz = (float) (light.z - occluders.originZ);

        if (point)
        {
            Matrix4f projection = new Matrix4f().perspective(2F * (float) Math.atan(1.03D), 1F,
                ShadowAtlas.NEAR, far);

            for (int face = 0; face < 6; face++)
            {
                Vector3f dir = FACE_DIR[face];
                Vector3f up = FACE_UP[face];

                views[face] = new Matrix4f().lookAt(
                    lx, ly, lz,
                    lx + dir.x, ly + dir.y, lz + dir.z,
                    up.x, up.y, up.z);
                projections[face] = projection;
            }

            return;
        }

        float cosEdge = light.dispersion > 0.001F ? light.cosOuter - 0.35F : light.cosOuter;
        float angle = (float) Math.toDegrees(Math.acos(Math.max(-0.999F, Math.min(0.999F, cosEdge)))) * 2F;
        Matrix4f projection = new Matrix4f().perspective(
            (float) Math.toRadians(Math.max(10F, Math.min(170F, angle))), 1F, ShadowAtlas.NEAR, far);
        Vector3f dir = new Vector3f(light.dirX, light.dirY, light.dirZ).normalize();
        Vector3f up = Math.abs(dir.y) > 0.99F ? new Vector3f(0F, 0F, 1F) : new Vector3f(0F, 1F, 0F);

        views[0] = new Matrix4f().lookAt(
            lx, ly, lz,
            lx + dir.x, ly + dir.y, lz + dir.z,
            up.x, up.y, up.z);
        projections[0] = projection;
        light.shadowMatrix.set(projection).mul(views[0]).translate(
            -occluders.originX, -occluders.originY, -occluders.originZ);
    }


    private static void renderLightSplit(Light light, OccluderCache.Entry occluders,
        ShaderProgram shader, ShadowStateCache.Persisted saved, List<double[]> actors, int first, boolean leaseKept,
        long id, int baseTiles, float far, boolean hasDynamic, int dynMask,
        Matrix4f[] views, Matrix4f[] projections, boolean paidBudget, boolean cadenceSkip)
    {
        int[] dynRects = ShadowCasters.computeDynRects(views, projections, occluders, baseTiles);
        boolean mapValid = hasDynamic ? saved.staticValid : saved.valid;
        boolean staticDirty = NO_SKIP || !leaseKept || saved.tile != first
            || occluders.builtFrame != saved.occludersFrame || !mapValid
            || (saved.hadDynamic && !saved.staticValid)
            || !saved.sameState(light, baseTiles);

        if (!staticDirty && !hasDynamic && !saved.hadDynamic)
        {
            light.shadowTile = first;
            light.shadowMatrix.set(saved.matrix);
            tilesSkipped++;

            return;
        }

        if (!staticDirty && !hasDynamic)
        {
            light.shadowMatrix.set(saved.matrix);
            ShadowAtlas.blitStaticToLive(first, baseTiles, saved.lastDynMask, saved.lastDynRects);
            blitted++;
            tilesRendered++;
            finishLight(light, occluders, shader, saved, actors, first, id, baseTiles,
                false, 0, null, false);

            return;
        }

        if (!staticDirty)
        {
            light.shadowMatrix.set(saved.matrix);

            if (cadenceSkip && reuseDynamicAndActors(light, saved, actors, first, id))
            {
                return;
            }

            int[] merged = ShadowCasters.mergeRectsWithTile(dynRects, dynMask, saved.lastDynRects,
                saved.lastDynMask, baseTiles, ShadowAtlas.TILE_SIZE);

            ShadowAtlas.blitStaticToLive(first, baseTiles, dynMask | saved.lastDynMask, merged);
            blitted++;
            tilesRendered++;
            renderDynamic(occluders, views, projections, first, baseTiles, light, far, dynMask, dynRects);
            finishLight(light, occluders, shader, saved, actors, first, id, baseTiles,
                true, dynMask, dynRects, false);

            return;
        }

        boolean mandatory = !leaseKept || saved.tile != first || (!saved.valid && !saved.staticValid);

        if (!paidBudget && !ShadowCandidates.isNoBudget() && !ShadowCandidates.consumeRebakeBudget(id, mandatory))
        {
            reuseStaleMap(light, saved, first, leaseKept);

            return;
        }

        staticRebaked++;
        tilesRendered++;

        boolean toStaticLayer = (hasDynamic || ShadowAtlas.staticAllocated())
            && ShadowAtlas.TILES_ACROSS * ShadowAtlas.TILE_SIZE <= 16384;

        if (toStaticLayer)
        {
            ShadowAtlas.ensureStatic();
            toStaticLayer = ShadowAtlas.staticAllocated();
        }

        for (int i = 0; i < baseTiles; i++)
        {
            ShadowAtlas.setSubRect(null);

            if (toStaticLayer)
            {
                ShadowAtlas.beginStaticTile(first + i);
            }
            else
            {
                ShadowAtlas.beginTile(first + i);
            }

            drawOccluders(occluders, views[i], projections[i], shader);
            reassertPassState(first + i, toStaticLayer);
            renderGlass(occluders, views[i], projections[i], first + i, far, toStaticLayer, true, false);
        }

        if (toStaticLayer)
        {
            ShadowAtlas.blitStaticToLive(first, baseTiles);
        }

        saved.staticValid = toStaticLayer;

        if (hasDynamic)
        {
            renderDynamic(occluders, views, projections, first, baseTiles, light, far, dynMask, dynRects);
        }

        finishLight(light, occluders, shader, saved, actors, first, id, baseTiles,
            hasDynamic, dynMask, dynRects, true);
    }


    private static void reuseStaleMap(Light light, ShadowStateCache.Persisted saved, int first, boolean leaseKept)
    {
        if (leaseKept && saved.valid && saved.tile == first)
        {
            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                if (saved.actorTile[slot] >= 0
                    && ShadowAtlas.lease(ShadowStateCache.actorId(ShadowStateCache.idOf(light), slot), 1) != saved.actorTile[slot])
                {
                    saved.actorTile[slot] = -1;
                }
            }

            applyPersisted(light);
        }
    }


    private static void renderDynamic(OccluderCache.Entry occluders,
        Matrix4f[] views, Matrix4f[] projections, int first, int baseTiles, Light light, float far,
        int faceMask, int[] rects)
    {
        float td = tickDelta();

        try
        {
            for (int i = 0; i < baseTiles; i++)
            {
                if ((faceMask & (1 << i)) == 0)
                {
                    continue;
                }

                if (rects != null)
                {
                    System.arraycopy(rects, i * 4, SUB_RECT, 0, 4);
                    ShadowAtlas.setSubRect(SUB_RECT);
                }

                reassertPassState(first + i, false);
                renderEntities(views[i], projections[i], first + i,
                    occluders.originX, occluders.originY, occluders.originZ,
                    light, light.range, td, baseTiles == 6 ? FACE_DIR[i] : null);
                reassertPassState(first + i, false);
                renderGlass(occluders, views[i], projections[i], first + i, far, false, false, true);
            }
        }
        finally
        {
            ShadowAtlas.setSubRect(null);
        }
    }


    private static void finishLight(Light light, OccluderCache.Entry occluders,
        ShaderProgram shader, ShadowStateCache.Persisted saved, List<double[]> actors, int first,
        long id, int stateTiles, boolean hasDynamic, int dynMask, int[] dynRects, boolean updateStatic)
    {
        light.shadowTile = first;
        Arrays.fill(light.actorTile, -1);

        if (!actors.isEmpty())
        {
            ActorShadowTiles.assignTargets(saved, actors, ACTOR_SLOT_TARGET);

            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                int candidate = ACTOR_SLOT_TARGET[slot];

                if (candidate < 0)
                {
                    continue;
                }

                int actorLease = ShadowAtlas.lease(ShadowStateCache.actorId(id, slot), 1);

                if (actorLease < 0)
                {
                    continue;
                }

                double[] target = actors.get(candidate);

                renderActorTile(occluders, shader, light, saved, slot, target[0], target[1],
                    target[2], actorLease);
            }
        }
        else
        {
            Arrays.fill(saved.hasTarget, false);
            Arrays.fill(saved.snapValid, false);
        }

        for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
        {
            saved.actorTile[slot] = light.actorTile[slot];
            saved.actorNear[slot] = light.actorNear[slot];
            saved.actorFar[slot] = light.actorFar[slot];
            saved.actorTan[slot] = light.actorTan[slot];
            saved.actorMatrix[slot].set(light.actorMatrix[slot]);
        }

        saved.lastActorCount = actors.size();

        if (updateStatic)
        {
            saved.tile = first;
            saved.matrix.set(light.shadowMatrix);
            saved.occludersFrame = occluders.builtFrame;
            saved.record(light, stateTiles, hasDynamic, dynMask, dynRects);
        }
        else
        {
            saved.recordDynamic(hasDynamic, dynMask, dynRects);
        }
    }


    private static void renderActorTile(OccluderCache.Entry occluders,
        ShaderProgram shader, Light light, ShadowStateCache.Persisted saved, int slot,
        double ax, double ay, double az, int tile)
    {
        ActorShadowTiles.SlotCone cone = ActorShadowTiles.computeCone(occluders, light, saved, slot, ax, ay, az);

        if (cone == null)
        {
            return;
        }

        ShadowAtlas.setSubRect(null);
        ShadowAtlas.beginTile(tile);

        if (ACTOR_STATIC)
        {
            drawOccluders(occluders, cone.view, cone.projection, shader);
        }

        suppressActorOffset = true;

        try
        {
            renderEntities(cone.view, cone.projection, tile,
                occluders.originX, occluders.originY, occluders.originZ,
                light, light.range, tickDelta(), null);
        }
        finally
        {
            suppressActorOffset = false;
            applyActorDepthOffset();
        }

        reassertPassState(tile, false);

        light.actorTile[slot] = tile;
        light.actorNear[slot] = cone.near;
        light.actorFar[slot] = cone.far;
        light.actorTan[slot] = cone.tanHalf;
        light.actorMatrix[slot].set(cone.projection).mul(cone.view).translate(
            -occluders.originX, -occluders.originY, -occluders.originZ);

        if (ACTOR_DEBUG)
        {
            LOG.info("[lezylight] actordbg f={} slot={} tile={} dist={} distQ={}",
                frame, slot, tile, String.format(Locale.ROOT, "%.3f", cone.dist),
                String.format(Locale.ROOT, "%.3f", cone.snappedDist));
        }

        if (DEBUG)
        {
            long now = System.currentTimeMillis();

            if (now - lastActorDebug > 1000L)
            {
                lastActorDebug = now;
                LOG.info("actor tile {} (slot {}): light [{}, {}, {}] target [{}, {}, {}]",
                    tile, slot, light.x, light.y, light.z, ax, ay, az);
            }
        }
    }


    private static void renderGlass(OccluderCache.Entry occluders, Matrix4f view, Matrix4f projection,
        int tile, float far, boolean staticLayer, boolean includeWorld, boolean includeForms)
    {
        boolean world = includeWorld && !occluders.glassEmpty && occluders.glassBuffer != null;
        List<GlassFormCollector.GlassBox> forms = includeForms
            ? GlassFormCollector.getBoxes() : Collections.emptyList();

        if ((!world && forms.isEmpty()) || glassShader == null)
        {
            return;
        }

        if (glassShader.getUniform("Range") != null)
        {
            glassShader.getUniform("Range").set(far);
        }

        if (staticLayer)
        {
            ShadowAtlas.rebindStaticTile(tile);
        }
        else
        {
            ShadowAtlas.rebindTile(tile);
        }

        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthMask(false);
        GlStateManager._blendFuncSeparate(GL11.GL_ZERO, GL11.GL_SRC_COLOR, GL11.GL_ONE, GL11.GL_ONE);
        GL14.glBlendFuncSeparate(GL11.GL_ZERO, GL11.GL_SRC_COLOR, GL11.GL_ONE, GL11.GL_ONE);
        GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_MIN);

        if (world)
        {
            draw(occluders.glassBuffer, view, projection, glassShader);
        }

        if (!forms.isEmpty())
        {
            drawGlassForms(forms, occluders, view, projection);
        }

        GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        GL11.glDrawBuffer(GL11.GL_NONE);
        reassertPassState(tile, staticLayer);
    }


    private static void drawGlassForms(List<GlassFormCollector.GlassBox> forms,
        OccluderCache.Entry occluders, Matrix4f view, Matrix4f projection)
    {
        if (glassFormScratch != null && glassFormsFrame == frame
            && glassFormsOriginX == occluders.originX
            && glassFormsOriginY == occluders.originY
            && glassFormsOriginZ == occluders.originZ)
        {
            draw(glassFormScratch, view, projection, glassShader);

            return;
        }

        BufferBuilder builder = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        Vector4f corner = new Vector4f();

        for (GlassFormCollector.GlassBox box : forms)
        {
            int r = (int) (box.tintR * 255F);
            int g = (int) (box.tintG * 255F);
            int b = (int) (box.tintB * 255F);
            float[] xs = new float[8];
            float[] ys = new float[8];
            float[] zs = new float[8];

            for (int i = 0; i < 8; i++)
            {
                corner.set((i & 1) == 0 ? -0.51F : 0.51F, (i & 2) == 0 ? -0.01F : 1.01F,
                    (i & 4) == 0 ? -0.51F : 0.51F, 1F);
                box.matrix.transform(corner);
                xs[i] = corner.x - occluders.originX;
                ys[i] = corner.y - occluders.originY;
                zs[i] = corner.z - occluders.originZ;
            }

            quad(builder, xs, ys, zs, 0, 1, 3, 2, r, g, b);
            quad(builder, xs, ys, zs, 4, 6, 7, 5, r, g, b);
            quad(builder, xs, ys, zs, 0, 4, 5, 1, r, g, b);
            quad(builder, xs, ys, zs, 2, 3, 7, 6, r, g, b);
            quad(builder, xs, ys, zs, 0, 2, 6, 4, r, g, b);
            quad(builder, xs, ys, zs, 1, 5, 7, 3, r, g, b);
        }

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        if (glassFormScratch == null)
        {
            glassFormScratch = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        }

        glassFormScratch.bind();
        glassFormScratch.upload(built);
        VertexBuffer.unbind();
        glassFormsFrame = frame;
        glassFormsOriginX = occluders.originX;
        glassFormsOriginY = occluders.originY;
        glassFormsOriginZ = occluders.originZ;
        draw(glassFormScratch, view, projection, glassShader);
    }


    private static void quad(BufferBuilder builder,
        float[] xs, float[] ys, float[] zs, int a, int b, int c, int d, int red, int green, int blue)
    {
        builder.vertex(xs[a], ys[a], zs[a]).color(red, green, blue, 255);
        builder.vertex(xs[b], ys[b], zs[b]).color(red, green, blue, 255);
        builder.vertex(xs[c], ys[c], zs[c]).color(red, green, blue, 255);
        builder.vertex(xs[d], ys[d], zs[d]).color(red, green, blue, 255);
    }


    private static void draw(VertexBuffer buffer, Matrix4f view, Matrix4f projection, ShaderProgram shader)
    {
        buffer.bind();
        buffer.draw(view, projection, shader);
        VertexBuffer.unbind();
    }


    private static void drawOccluders(OccluderCache.Entry occluders, Matrix4f view, Matrix4f projection,
        ShaderProgram shader)
    {
        Matrix4f previousApplied = new Matrix4f(RenderSystem.getModelViewMatrix());
        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();

        try
        {
            if (occluders.boxes > 0 && occluders.buffer != null)
            {
                draw(occluders.buffer, view, projection, shader);
            }

            if (!occluders.cutoutEmpty && occluders.cutoutBuffer != null)
            {
                RenderLayer layer = RenderLayer.getCutoutMipped();

                layer.startDrawing();

                ShaderProgram cutoutShader = RenderSystem.getShader();

                if (cutoutShader != null)
                {
                    occluders.cutoutBuffer.bind();
                    occluders.cutoutBuffer.draw(view, projection, cutoutShader);
                    VertexBuffer.unbind();
                }

                layer.endDrawing();

                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
                RenderSystem.disableCull();
            }
        }
        finally
        {
            restoreModelView(modelView, previousApplied);
        }
    }


    private static void restoreModelView(Matrix4fStack modelView, Matrix4f previousApplied)
    {
        modelView.popMatrix();
        modelView.pushMatrix();
        modelView.identity();
        modelView.mul(previousApplied);
        RenderSystem.applyModelViewMatrix();
        modelView.popMatrix();
    }


    private static void reassertPassState(int tile, boolean staticLayer)
    {
        if (staticLayer)
        {
            ShadowAtlas.rebindStaticTile(tile);
        }
        else
        {
            ShadowAtlas.rebindTile(tile);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.colorMask(false, false, false, false);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        applyActorDepthOffset();
    }


    private static void applyActorDepthOffset()
    {
        if (actorDepthOffset && !suppressActorOffset && !NO_ACTOR_OFFSET)
        {
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(3F, 4F);
        }
        else
        {
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(0F, 0F);
        }
    }


    private static void renderEntities(Matrix4f view, Matrix4f projection, int tile,
        double originX, double originY, double originZ, Light light,
        float range, float tickDelta, Vector3f faceDir)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        VertexConsumerProvider.Immediate consumers = mc.getBufferBuilders().getEntityVertexConsumers();
        Matrix4f previousProjection = RenderSystem.getProjectionMatrix();
        VertexSorter previousSorter = RenderSystem.getVertexSorting();
        Matrix4f previousApplied = new Matrix4f(RenderSystem.getModelViewMatrix());
        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_DISTANCE);

        actorDepthOffset = true;
        applyActorDepthOffset();

        MatrixStack matrices = new MatrixStack();

        matrices.multiplyPositionMatrix(view);

        float rangeSq = range * range;
        double lightX = light.x;
        double lightY = light.y;
        double lightZ = light.z;

        for (ShadowCasters.EntityEntry entry : ShadowCasters.entities())
        {
            if (entry.distSq > rangeSq)
            {
                continue;
            }

            if (!ShadowCasters.facesDir(entry.x - lightX, entry.y - lightY, entry.z - lightZ, entry.margin, faceDir))
            {
                continue;
            }

            try
            {
                dispatcher.render(entry.entity, entry.x - originX, entry.y - originY, entry.z - originZ,
                    entry.entity.getYaw(), tickDelta, matrices, consumers, FULL_BRIGHT);
            }
            catch (Throwable ignored)
            {}
        }

        try
        {
            consumers.draw();
            renderBbsForms(matrices, tile, originX, originY, originZ, light, rangeSq, tickDelta, faceDir);
        }
        finally
        {
            actorDepthOffset = false;
            applyActorDepthOffset();
            RenderSystem.setProjectionMatrix(previousProjection, previousSorter);
            restoreModelView(modelView, previousApplied);
        }
    }


    private static void renderBbsForms(MatrixStack matrices, int tile,
        double originX, double originY, double originZ, Light light,
        float rangeSq, float tickDelta, Vector3f faceDir)
    {
        double lightX = light.x;
        double lightY = light.y;
        double lightZ = light.z;
        double range = Math.sqrt(rangeSq);
        boolean previousIris = BBSRendering.isIris();

        BBSRendering.setIris(false);

        try
        {
            reassertPassState(tile, false);

            for (ShadowCasters.ActorEntry actor : ShadowCasters.actors())
            {
                double dx = actor.x - lightX;
                double dy = actor.y - lightY;
                double dz = actor.z - lightZ;
                double actorMargin = 1.6D;
                double actorReach = range + actorMargin;

                if (dx * dx + dy * dy + dz * dz > actorReach * actorReach)
                {
                    continue;
                }

                if (!ShadowCasters.facesDir(dx, dy, dz, actorMargin, faceDir))
                {
                    continue;
                }

                try
                {
                    Matrix4f model = ProjectMatrices.getMatrixForRenderWithRotation(
                        actor.actor, originX, originY, originZ, actor.transition);

                    matrices.push();
                    matrices.multiplyPositionMatrix(model);

                    FormRenderingContext context = new FormRenderingContext()
                        .set(FormRenderType.ENTITY, actor.actor, matrices, FULL_BRIGHT,
                            OverlayTexture.DEFAULT_UV, actor.transition);

                    FormUtilsClient.render(actor.form, context);
                }
                catch (Throwable ignored)
                {}
                finally
                {
                    matrices.pop();
                }

                reassertPassState(tile, false);
            }

            for (ShadowCasters.ModelBlockEntry entry : ShadowCasters.modelBlocks())
            {
                Form form = entry.props.getForm();
                double dx = entry.x - lightX;
                double dy = entry.y - lightY;
                double dz = entry.z - lightZ;
                double blockMargin = 2D;
                double blockReach = range + blockMargin;

                if (dx * dx + dy * dy + dz * dz > blockReach * blockReach)
                {
                    continue;
                }

                if (!ShadowCasters.facesDir(dx, dy, dz, blockMargin, faceDir))
                {
                    continue;
                }

                try
                {
                    BlockPos pos = entry.block.getPos();

                    matrices.push();
                    matrices.translate(
                        pos.getX() + 0.5F - originX,
                        pos.getY() - originY,
                        pos.getZ() + 0.5F - originZ);
                    MatrixStackUtils.applyTransform(matrices, entry.props.getTransform());

                    FormRenderingContext context = new FormRenderingContext()
                        .set(FormRenderType.MODEL_BLOCK, entry.block.getEntity(), matrices,
                            FULL_BRIGHT, OverlayTexture.DEFAULT_UV, tickDelta);

                    FormUtilsClient.render(form, context);
                }
                catch (Throwable ignored)
                {}
                finally
                {
                    matrices.pop();
                }

                reassertPassState(tile, false);
            }

            FormUtilsClient.getProvider().draw();
        }
        finally
        {
            BBSRendering.setIris(previousIris);
            reassertPassState(tile, false);
        }
    }


    private ShadowMapper()
    {}
}
