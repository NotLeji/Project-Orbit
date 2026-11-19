package mchorse.bbs_mod.lezylight.shadow;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmMatrices;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.lezylight.collect.ActorCategories;
import mchorse.bbs_mod.lezylight.collect.FilmLightTracker;
import mchorse.bbs_mod.lezylight.collect.GlassFormCollector;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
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
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.FrustumIntersection;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    private static final float ACTOR_FIT_RADIUS = 1.6F;
    private static final int MAX_CASTERS = 64;
    private static final int RECT_PAD = 4;
    private static final int AUTO_SPLIT_THRESHOLD = Integer.getInteger("lezylight.shadow.splitthreshold", 6);

    private static final boolean DEBUG = System.getProperty("lezylight.shadow.debug") != null;
    private static final boolean NO_SKIP = System.getProperty("lezylight.shadow.noskip") != null;
    private static final boolean NO_ACTOR_OFFSET = System.getProperty("lezylight.shadow.nooffset") != null;
    private static final boolean NO_ACTOR_TILE = System.getProperty("lezylight.shadow.noactor") != null;
    private static final boolean NO_CULL = System.getProperty("lezylight.opt.nocull") != null;
    private static final boolean NO_LEASE_PRIO = System.getProperty("lezylight.shadow.noleaseprio") != null;
    private static final boolean NO_STATIC_LIVE = System.getProperty("lezylight.opt.nostaticlive") != null;
    private static final boolean NO_BUDGET = System.getProperty("lezylight.opt.nobudget") != null;
    private static final boolean NO_PARTIAL = System.getProperty("lezylight.shadow.nopartial") != null;
    private static final boolean NO_DYNCADENCE = System.getProperty("lezylight.shadow.nodyncadence") != null;
    private static final boolean FAST_SHADOWS_PROP = Boolean.getBoolean("lezylight.shadow.fast");
    private static final boolean ACTOR_STATIC = System.getProperty("lezylight.shadow.actorstatic") != null;
    private static final boolean ACTOR_DEBUG = System.getProperty("lezylight.shadow.actordebug") != null;
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");

    private static final List<Entity> FRAME_ENTITIES = new ArrayList<>(256);
    private static final List<ActorEntry> FRAME_ACTORS = new ArrayList<>(32);
    private static final List<EntityEntry> LIGHT_ENTITIES = new ArrayList<>(32);
    private static final List<ActorEntry> LIGHT_ACTORS = new ArrayList<>(16);
    private static final List<ModelBlockEntry> LIGHT_MODEL_BLOCKS = new ArrayList<>(32);
    private static final List<Light> SHADOW_CANDIDATES = new ArrayList<>(64);
    private static final Set<Long> BUDGETED_IDS = new HashSet<>();
    private static final FrustumIntersection FRUSTUM = new FrustumIntersection();
    private static final Map<Long, Persisted> PERSISTED = new HashMap<>();
    private static final Set<Long> PENDING_IDS = new HashSet<>();
    private static final int[] ACTOR_SLOT_TARGET = new int[Light.ACTOR_SLOTS];
    private static final int[] SUB_RECT = new int[4];
    private static final double[][] CASTERS = new double[MAX_CASTERS][4];
    private static final Vector4f RECT_CORNER = new Vector4f();
    private static final Map<Long, List<ModelBlockEntry>> MB_CACHE = new HashMap<>();
    private static final Comparator<Light> LEASE_PRIO = ShadowMapper::compareLeasePriority;

    private static double leaseCamX;
    private static double leaseCamY;
    private static double leaseCamZ;
    private static int frame;
    private static int rebakeBudget;
    private static int mandatoryBudget;
    private static int frameShadowedCount;
    private static int staticRebaked;
    private static int blitted;
    private static int pending;
    private static int casterCount;
    private static boolean casterOverflow;
    private static boolean active;
    private static boolean hasFrustum;
    private static ShaderProgram glassShader;
    private static int tilesSkipped;
    private static int tilesRendered;
    private static long lastActorDebug;
    private static int mbCacheFrame = -1;
    private static VertexBuffer glassFormScratch;
    private static int glassFormsFrame = -1;
    private static int glassFormsOriginX;
    private static int glassFormsOriginY;
    private static int glassFormsOriginZ;
    private static Set<Integer> currentAllowedIds;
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
        if (light.shadowTile >= 0)
        {
            return;
        }

        Persisted saved = PERSISTED.get(idOf(light));

        if (saved != null)
        {
            light.shadowTile = saved.tile;
            light.shadowMatrix.set(saved.matrix);

            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                light.actorTile[slot] = saved.actorTile[slot];
                light.actorNear[slot] = saved.actorNear[slot];
                light.actorFar[slot] = saved.actorFar[slot];
                light.actorTan[slot] = saved.actorTan[slot];
                light.actorMatrix[slot].set(saved.actorMatrix[slot]);
            }
        }
    }


    /**
     * Releases persisted shadow and actor tile leases when an occluder entry is pruned.
     */
    public static void forget(long lightId)
    {
        PERSISTED.remove(lightId);
        PENDING_IDS.remove(lightId);

        for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
        {
            ShadowAtlas.release(actorId(lightId, slot));
        }
    }


    /**
     * Returns whether two lights match within cached epsilon tolerance for headless verification.
     */
    public static boolean isSameCachedStateForTest(Light a, Light b, int tileCount)
    {
        Persisted state = new Persisted();

        state.record(a, tileCount, false, 0, null);

        return state.sameState(b, tileCount);
    }


    /**
     * Exposes per-face caster rectangle union logic for headless verification.
     */
    public static int[] mergeRectsForTest(int[] cur, int curMask, int[] saved, int savedMask,
        int baseTiles, int tileSize)
    {
        return mergeRectsWithTile(cur, curMask, saved, savedMask, baseTiles, tileSize);
    }


    /**
     * Verifies dynamic-only cache reuse does not ratchet cached static transform state across frames.
     */
    public static boolean detectCumulativeDriftOnDynamicReuseForTest(double step, int steps)
    {
        Light light = new Light();

        light.type = Light.Type.POINT;
        light.range = 12F;

        Persisted state = new Persisted();

        state.record(light, 6, true, 1, null);

        for (int i = 0; i < steps; i++)
        {
            if (state.sameState(light, 6))
            {
                state.recordDynamic(true, 1, null);
            }

            light.x += step;
        }

        return !state.sameState(light, 6);
    }


    /**
     * Renders shadow maps for all active shadow-casting lights in the current frame.
     */
    public static void renderAll(List<Light> lights)
    {
        renderAll(lights, null);
    }


    /**
     * Renders shadow maps for all active shadow-casting lights using {@code viewProj} for frustum culling.
     */
    public static void renderAll(List<Light> lights, Matrix4f viewProj)
    {
        int previousFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int[] previousViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, previousViewport);

        if (viewProj != null)
        {
            FRUSTUM.set(viewProj);
            hasFrustum = true;
        }
        else
        {
            hasFrustum = false;
        }

        try
        {
            renderAll(lights, previousFbo, previousViewport);
        }
        finally
        {
            hasFrustum = false;
        }
    }


    private static float tickDelta()
    {
        return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
    }


    private static int prepareShadowCandidates(List<Light> lights, Vec3d cam)
    {
        SHADOW_CANDIDATES.clear();

        float maxPointDist = LezyLightAPI.pointShadowMaxDistance();
        double maxPointDistSq = maxPointDist < Float.MAX_VALUE ? (double) maxPointDist * maxPointDist : Double.MAX_VALUE;

        for (Light light : lights)
        {
            light.shadowTile = -1;
            Arrays.fill(light.actorTile, -1);

            if (!castsShadow(light))
            {
                continue;
            }

            if (!NO_CULL && isCulled(light))
            {
                applyPersisted(light);

                continue;
            }

            if (maxPointDist < Float.MAX_VALUE && usesCube(light))
            {
                double dx = light.x - cam.x;
                double dy = light.y - cam.y;
                double dz = light.z - cam.z;

                if (dx * dx + dy * dy + dz * dz > maxPointDistSq)
                {
                    continue;
                }
            }

            SHADOW_CANDIDATES.add(light);
        }

        if (SHADOW_CANDIDATES.isEmpty())
        {
            ShadowBudget.select(Collections.emptyList(), 0, ShadowMapper::idOf, BUDGETED_IDS);

            return 0;
        }

        if (!NO_LEASE_PRIO && SHADOW_CANDIDATES.size() > 1)
        {
            leaseCamX = cam.x;
            leaseCamY = cam.y;
            leaseCamZ = cam.z;
            SHADOW_CANDIDATES.sort(LEASE_PRIO);
        }

        ShadowBudget.select(SHADOW_CANDIDATES, LezyLightAPI.shadowBudget(), ShadowMapper::idOf, BUDGETED_IDS);
        SHADOW_CANDIDATES.removeIf(light -> !BUDGETED_IDS.contains(idOf(light)));

        int neededTiles = 0;

        for (Light light : SHADOW_CANDIDATES)
        {
            neededTiles += usesCube(light) ? 6 : 1;
        }

        return neededTiles;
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
        int neededTiles = prepareShadowCandidates(lights, cam);

        if (SHADOW_CANDIDATES.isEmpty())
        {
            return;
        }

        frameShadowedCount = SHADOW_CANDIDATES.size();
        frame++;
        boolean exporting = LezyLightAPI.isExporting();
        float td = tickDelta();
        int presetRebake = LezyLightAPI.rebakeBudget();

        rebakeBudget = exporting ? Integer.MAX_VALUE : presetRebake;
        mandatoryBudget = exporting ? Integer.MAX_VALUE : presetRebake;
        FRAME_ENTITIES.clear();
        world.getEntities().forEach(FRAME_ENTITIES::add);
        collectFrameActors(td);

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

        List<Light> snapshot = new ArrayList<>(SHADOW_CANDIDATES);

        if (!PENDING_IDS.isEmpty())
        {
            List<Light> ordered = new ArrayList<>(snapshot.size());

            for (Light light : snapshot)
            {
                if (PENDING_IDS.contains(idOf(light)))
                {
                    ordered.add(light);
                }
            }

            for (Light light : snapshot)
            {
                if (!PENDING_IDS.contains(idOf(light)))
                {
                    ordered.add(light);
                }
            }

            snapshot = ordered;
            PENDING_IDS.clear();
        }

        active = true;

        try
        {
            for (Light light : snapshot)
            {
                renderLight(light, world, shader);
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
                tilesSkipped, tilesRendered, staticRebaked, blitted, pending);
        }
    }


    /**
     * Exposes AUTO split-cache threshold logic for headless verification.
     */
    public static boolean shouldUseSplitForTest(int mode, boolean dedicatedGpu, int shadowedCount)
    {
        if (FAST_SHADOWS_PROP || mode == LezyLightAPI.OPT_ON)
        {
            return true;
        }

        if (mode == LezyLightAPI.OPT_AUTO)
        {
            return dedicatedGpu || shadowedCount >= AUTO_SPLIT_THRESHOLD;
        }

        return false;
    }


    private static boolean useFastShadows()
    {
        return shouldUseSplitForTest(LezyLightAPI.fastShadowsMode(), ShadowAtlas.isDedicatedGpu(), frameShadowedCount);
    }


    private static boolean castsShadow(Light light)
    {
        return light.shadows && light.type != Light.Type.AMBIENT && light.intensity > 0.001F;
    }


    private static int compareLeasePriority(Light a, Light b)
    {
        double dax = a.x - leaseCamX;
        double day = a.y - leaseCamY;
        double daz = a.z - leaseCamZ;
        double dbx = b.x - leaseCamX;
        double dby = b.y - leaseCamY;
        double dbz = b.z - leaseCamZ;
        double pa = (a.intensity * a.range) / Math.max(Math.sqrt(dax * dax + day * day + daz * daz), 1D);
        double pb = (b.intensity * b.range) / Math.max(Math.sqrt(dbx * dbx + dby * dby + dbz * dbz), 1D);

        return Double.compare(pb, pa);
    }


    private static long idOf(Light light)
    {
        return light.key == null ? System.identityHashCode(light) : light.key.hashCode();
    }


    private static long actorId(long lightId, int slot)
    {
        return lightId ^ (0x9E3779B97F4A7C15L * (slot + 1L));
    }


    /**
     * Returns whether all shadow-casting lights and atlas allocations are settled for video export.
     */
    public static boolean isReadyForExport()
    {
        for (Light light : LightRegistry.getLights())
        {
            if (castsShadow(light))
            {
                return ShadowAtlas.isReady() && PENDING_IDS.isEmpty();
            }
        }

        return true;
    }


    /**
     * Exposes camera-facing light culling for headless verification.
     */
    public static boolean isCulledForTest(double camX, double camY, double camZ, Quaternionf rotation, Light light)
    {
        double dx = light.x - camX;
        double dy = light.y - camY;
        double dz = light.z - camZ;
        Vector3f forward = rotation.transform(new Vector3f(0F, 0F, -1F));

        return dx * forward.x + dy * forward.y + dz * forward.z < -light.range;
    }


    /**
     * Exposes view-frustum sphere culling for headless verification.
     */
    public static boolean isCulledForTest(double camX, double camY, double camZ, Matrix4f viewProj, Light light)
    {
        if (light.range <= 0F || !Float.isFinite(light.range))
        {
            return false;
        }

        FrustumIntersection frustum = new FrustumIntersection(viewProj);

        return !frustum.testSphere((float) (light.x - camX), (float) (light.y - camY),
            (float) (light.z - camZ), light.range * 1.05F);
    }


    private static boolean isCulled(Light light)
    {
        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Vec3d cam = camera.getPos();

        if (hasFrustum && light.range > 0F && Float.isFinite(light.range))
        {
            return !FRUSTUM.testSphere((float) (light.x - cam.x), (float) (light.y - cam.y),
                (float) (light.z - cam.z), light.range * 1.05F);
        }

        return isCulledForTest(cam.x, cam.y, cam.z, camera.getRotation(), light);
    }


    /**
     * Exposes round-robin dynamic cadence skip logic for headless verification.
     */
    public static boolean isCadenceSkipForTest(int frameIndex, long lightId, int cadence,
        boolean exporting, boolean noDynCadence)
    {
        return !noDynCadence && !exporting && cadence > 1 && Math.floorMod(frameIndex + (int) lightId, cadence) != 0;
    }


    private static boolean reuseDynamicAndActors(Light light, Persisted saved, List<double[]> actors,
        int first, long id)
    {
        if (saved.lastActorCount != actors.size())
        {
            return false;
        }

        for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
        {
            if (saved.actorTile[slot] >= 0
                && ShadowAtlas.lease(actorId(id, slot), 1) != saved.actorTile[slot])
            {
                return false;
            }
        }

        applyPersisted(light);
        tilesSkipped++;

        return light.shadowTile == first;
    }


    private static void renderLight(Light light, ClientWorld world, ShaderProgram shader)
    {
        long id = idOf(light);

        if (!NO_CULL && isCulled(light))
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

        Persisted sticky = PERSISTED.get(id);
        float occRadius = Math.min(light.range, 48F);
        boolean paidBudget = false;
        boolean allowOccBuild = true;

        if (!NO_BUDGET && !LezyLightAPI.isExporting()
            && OccluderCache.needsBuild(id, light.x, light.y, light.z, occRadius))
        {
            allowOccBuild = consumeRebakeBudget(id, sticky == null);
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

        gatherLightCasters(world, light);

        List<double[]> actors = !light.affectEntities || NO_ACTOR_TILE || !LezyLightAPI.qualityActorTiles()
            ? Collections.emptyList() : nearestActors(light, sticky);
        Persisted saved = PERSISTED.computeIfAbsent(id, (k) -> new Persisted());
        int dynMask = dynamicFaceMask(light);

        if (!point)
        {
            dynMask = dynMask != 0 ? 1 : 0;
        }

        boolean hasDynamic = dynMask != 0;
        float far = Math.max(light.range, ShadowAtlas.NEAR + 0.15F);
        Matrix4f[] views = new Matrix4f[baseTiles];
        Matrix4f[] projections = new Matrix4f[baseTiles];

        setupFaceMatrices(light, occluders, point, far, views, projections);

        boolean cadenceSkip = isCadenceSkipForTest(frame, id, LezyLightAPI.dynCadence(),
            LezyLightAPI.isExporting(), NO_DYNCADENCE);

        if (useFastShadows() && !NO_STATIC_LIVE)
        {
            renderLightSplit(light, world, occluders, shader, saved, actors, first, leaseKept,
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
                light, light.range, tickDelta(), point ? FACE_DIR[i] : null);
            reassertPassState(first + i, false);
            renderGlass(occluders, views[i], projections[i], first + i, far, false, true, true);
        }

        finishLight(light, world, occluders, shader, saved, actors, first, id, baseTiles,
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


    private static void renderLightSplit(Light light, ClientWorld world, OccluderCache.Entry occluders,
        ShaderProgram shader, Persisted saved, List<double[]> actors, int first, boolean leaseKept,
        long id, int baseTiles, float far, boolean hasDynamic, int dynMask,
        Matrix4f[] views, Matrix4f[] projections, boolean paidBudget, boolean cadenceSkip)
    {
        int[] dynRects = computeDynRects(views, projections, occluders, baseTiles);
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
            finishLight(light, world, occluders, shader, saved, actors, first, id, baseTiles,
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

            int[] merged = mergeRectsWithTile(dynRects, dynMask, saved.lastDynRects, saved.lastDynMask,
                baseTiles, ShadowAtlas.TILE_SIZE);

            ShadowAtlas.blitStaticToLive(first, baseTiles, dynMask | saved.lastDynMask, merged);
            blitted++;
            tilesRendered++;
            renderDynamic(world, occluders, views, projections, first, baseTiles, light, far, dynMask,
                dynRects);
            finishLight(light, world, occluders, shader, saved, actors, first, id, baseTiles,
                true, dynMask, dynRects, false);

            return;
        }

        boolean mandatory = !leaseKept || saved.tile != first || (!saved.valid && !saved.staticValid);

        if (!paidBudget && !NO_BUDGET && !consumeRebakeBudget(id, mandatory))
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

        if (toStaticLayer)
        {
            for (int i = 0; i < baseTiles; i++)
            {
                ShadowAtlas.setSubRect(null);
                ShadowAtlas.beginStaticTile(first + i);
                drawOccluders(occluders, views[i], projections[i], shader);
                reassertPassState(first + i, true);
                renderGlass(occluders, views[i], projections[i], first + i, far, true, true, false);
            }

            ShadowAtlas.blitStaticToLive(first, baseTiles);
        }
        else
        {
            for (int i = 0; i < baseTiles; i++)
            {
                ShadowAtlas.setSubRect(null);
                ShadowAtlas.beginTile(first + i);
                drawOccluders(occluders, views[i], projections[i], shader);
                reassertPassState(first + i, false);
                renderGlass(occluders, views[i], projections[i], first + i, far, false, true, false);
            }
        }

        saved.staticValid = toStaticLayer;

        if (hasDynamic)
        {
            renderDynamic(world, occluders, views, projections, first, baseTiles, light, far, dynMask,
                dynRects);
        }

        finishLight(light, world, occluders, shader, saved, actors, first, id, baseTiles,
            hasDynamic, dynMask, dynRects, true);
    }


    private static boolean consumeRebakeBudget(long id, boolean mandatory)
    {
        if (mandatory)
        {
            if (mandatoryBudget <= 0)
            {
                PENDING_IDS.add(id);
                pending++;

                return false;
            }

            mandatoryBudget--;

            return true;
        }

        if (rebakeBudget <= 0)
        {
            PENDING_IDS.add(id);
            pending++;

            return false;
        }

        rebakeBudget--;

        return true;
    }


    private static void reuseStaleMap(Light light, Persisted saved, int first, boolean leaseKept)
    {
        if (leaseKept && saved.valid && saved.tile == first)
        {
            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                if (saved.actorTile[slot] >= 0
                    && ShadowAtlas.lease(actorId(idOf(light), slot), 1) != saved.actorTile[slot])
                {
                    saved.actorTile[slot] = -1;
                }
            }

            applyPersisted(light);
        }
    }


    private static void renderDynamic(ClientWorld world, OccluderCache.Entry occluders,
        Matrix4f[] views, Matrix4f[] projections, int first, int baseTiles, Light light, float far,
        int faceMask, int[] rects)
    {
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
                    light, light.range, tickDelta(), baseTiles == 6 ? FACE_DIR[i] : null);
                reassertPassState(first + i, false);
                renderGlass(occluders, views[i], projections[i], first + i, far, false, false, true);
            }
        }
        finally
        {
            ShadowAtlas.setSubRect(null);
        }
    }


    private static void finishLight(Light light, ClientWorld world, OccluderCache.Entry occluders,
        ShaderProgram shader, Persisted saved, List<double[]> actors, int first,
        long id, int stateTiles, boolean hasDynamic, int dynMask, int[] dynRects, boolean updateStatic)
    {
        light.shadowTile = first;
        Arrays.fill(light.actorTile, -1);

        if (!actors.isEmpty())
        {
            assignActorTargets(saved, actors, ACTOR_SLOT_TARGET);

            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                int candidate = ACTOR_SLOT_TARGET[slot];

                if (candidate < 0)
                {
                    continue;
                }

                int actorLease = ShadowAtlas.lease(actorId(id, slot), 1);

                if (actorLease < 0)
                {
                    continue;
                }

                double[] target = actors.get(candidate);

                renderActorTile(world, occluders, shader, light, saved, slot, target[0], target[1],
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


    private static void collectFrameActors(float tickDelta)
    {
        FRAME_ACTORS.clear();

        for (BaseFilmController controller : FilmLightTracker.controllers())
        {
            for (Map.Entry<String, IEntity> entry : controller.getEntities().entrySet())
            {
                IEntity actor = entry.getValue();
                Form form = actor == null ? null : actor.getForm();

                if (form == null)
                {
                    continue;
                }

                float transition = controller.getRenderTransition(actor, tickDelta);
                Transform actorTransform = form.transform.get();
                double x = MathHelper.lerp(transition, actor.getPrevX(), actor.getX());
                double y = MathHelper.lerp(transition, actor.getPrevY(), actor.getY());
                double z = MathHelper.lerp(transition, actor.getPrevZ(), actor.getZ());
                double maxScale = Math.max(Math.abs(actorTransform.scale.x),
                    Math.max(Math.abs(actorTransform.scale.y), Math.abs(actorTransform.scale.z)));
                double margin = Math.max(1.8D, maxScale * 2.2D);
                String category = ActorCategories.categoryOf(controller, entry.getKey());

                FRAME_ACTORS.add(new ActorEntry(controller, actor, form, category, transition,
                    x, y, z,
                    x + actorTransform.translate.x,
                    y + 0.9D + actorTransform.translate.y,
                    z + actorTransform.translate.z,
                    margin));
            }
        }
    }


    private static void gatherLightCasters(ClientWorld world, Light light)
    {
        float td = tickDelta();
        double lightX = light.x;
        double lightY = light.y;
        double lightZ = light.z;
        float range = light.range;
        double rangeSq = (double) range * range;
        double candReach = range + 1.2D;
        double candReachSq = candReach * candReach;
        boolean groupFiltered = light.groupFilter && !light.groups.isEmpty();

        currentAllowedIds = groupFiltered ? allowedEntityIds(light.groups) : null;
        LIGHT_ENTITIES.clear();

        for (Entity entity : FRAME_ENTITIES)
        {
            if (entity.isSpectator()
                || (currentAllowedIds != null && !currentAllowedIds.contains(entity.getId())))
            {
                continue;
            }

            double ex = MathHelper.lerp(td, entity.prevX, entity.getX());
            double ey = MathHelper.lerp(td, entity.prevY, entity.getY());
            double ez = MathHelper.lerp(td, entity.prevZ, entity.getZ());
            double cy = ey + entity.getHeight() * 0.5D;
            double dx = ex - lightX;
            double dy = ey - lightY;
            double dcy = cy - lightY;
            double dz = ez - lightZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            double centerDistSq = dx * dx + dcy * dcy + dz * dz;

            if (distSq <= rangeSq || centerDistSq <= candReachSq)
            {
                double margin = Math.max(entity.getWidth(), entity.getHeight()) + 0.5D;

                LIGHT_ENTITIES.add(new EntityEntry(entity, ex, ey, ez, cy, margin, distSq, centerDistSq));
            }
        }

        LIGHT_ACTORS.clear();

        for (ActorEntry actor : FRAME_ACTORS)
        {
            if (groupFiltered && !ActorCategories.allowed(light.groups, actor.category))
            {
                continue;
            }

            double dx = actor.tx - lightX;
            double dy = actor.ty - lightY;
            double dz = actor.tz - lightZ;
            double reach = range + actor.margin;
            double d2 = dx * dx + dy * dy + dz * dz;

            if (d2 <= reach * reach)
            {
                LIGHT_ACTORS.add(actor);
            }
        }

        LIGHT_MODEL_BLOCKS.clear();

        int minChunkX = ((int) Math.floor(lightX - range)) >> 4;
        int maxChunkX = ((int) Math.floor(lightX + range)) >> 4;
        int minChunkZ = ((int) Math.floor(lightZ - range)) >> 4;
        int maxChunkZ = ((int) Math.floor(lightZ + range)) >> 4;

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++)
        {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++)
            {
                for (ModelBlockEntry entry : modelBlocksInChunk(world, chunkX, chunkZ))
                {
                    double dx = entry.x - lightX;
                    double dy = entry.y - lightY;
                    double dz = entry.z - lightZ;
                    Transform t = entry.props.getTransform();
                    double maxScale = Math.max(Math.abs(t.scale.x),
                        Math.max(Math.abs(t.scale.y), Math.abs(t.scale.z)));
                    double blockMargin = Math.max(2D, maxScale * 2.5D);
                    double reach = range + blockMargin;

                    if (dx * dx + dy * dy + dz * dz <= reach * reach)
                    {
                        LIGHT_MODEL_BLOCKS.add(entry);
                    }
                }
            }
        }
    }


    private static List<double[]> nearestActors(Light light, Persisted saved)
    {
        double candReach = light.range + 1.2D;
        double candReachSq = candReach * candReach;
        List<double[]> result = new ArrayList<>(Light.ACTOR_SLOTS + 1);

        for (EntityEntry entity : LIGHT_ENTITIES)
        {
            if (entity.centerDistSq > 0.02D && entity.centerDistSq <= candReachSq)
            {
                insertCandidate(result, entity.x, entity.centerY, entity.z,
                    entity.centerDistSq, 1D, orderKey(saved, entity.centerDistSq, entity.x, entity.centerY, entity.z));
            }
        }

        for (ActorEntry actor : LIGHT_ACTORS)
        {
            double dx = actor.tx - light.x;
            double dy = actor.ty - light.y;
            double dz = actor.tz - light.z;
            double d2 = dx * dx + dy * dy + dz * dz;

            if (d2 > 0.02D && d2 <= candReachSq)
            {
                insertCandidate(result, actor.tx, actor.ty, actor.tz,
                    d2, 0D, orderKey(saved, d2, actor.tx, actor.ty, actor.tz));
            }
        }

        for (ModelBlockEntry entry : LIGHT_MODEL_BLOCKS)
        {
            BlockPos pos = entry.block.getPos();

            if (pos.equals(light.sourceBlock) || entry.props.getForm() instanceof LightForm)
            {
                continue;
            }

            double ey = entry.y + 0.4D;
            double dx = entry.x - light.x;
            double dy = ey - light.y;
            double dz = entry.z - light.z;
            double d2 = dx * dx + dy * dy + dz * dz;

            if (d2 > 0.02D && d2 <= candReachSq)
            {
                insertCandidate(result, entry.x, ey, entry.z,
                    d2, 0D, orderKey(saved, d2, entry.x, ey, entry.z));
            }
        }

        return result;
    }


    private static void insertCandidate(List<double[]> list, double x, double y, double z,
        double d2, double cls, double orderD2)
    {
        int i = 0;

        while (i < list.size() && (list.get(i)[4] < cls || (list.get(i)[4] == cls && list.get(i)[5] <= orderD2)))
        {
            i++;
        }

        if (i < Light.ACTOR_SLOTS)
        {
            list.add(i, new double[] {x, y, z, d2, cls, orderD2});

            if (list.size() > Light.ACTOR_SLOTS)
            {
                list.remove(list.size() - 1);
            }
        }
    }


    private static double orderKey(Persisted saved, double d2, double x, double y, double z)
    {
        if (saved != null)
        {
            for (int s = 0; s < Light.ACTOR_SLOTS; s++)
            {
                if (!saved.hasTarget[s])
                {
                    continue;
                }

                double dx = x - saved.targetX[s];
                double dy = y - saved.targetY[s];
                double dz = z - saved.targetZ[s];

                if (dx * dx + dy * dy + dz * dz <= 0.5625D)
                {
                    return d2 * 0.8D;
                }
            }
        }

        return d2;
    }


    private static void assignActorTargets(Persisted saved, List<double[]> actors, int[] out)
    {
        Arrays.fill(out, -1);

        for (int s = 0; s < Light.ACTOR_SLOTS; s++)
        {
            if (!saved.hasTarget[s])
            {
                continue;
            }

            for (int c = 0; c < actors.size(); c++)
            {
                boolean taken = false;

                for (int earlier = 0; earlier < s; earlier++)
                {
                    if (out[earlier] == c)
                    {
                        taken = true;

                        break;
                    }
                }

                if (taken)
                {
                    continue;
                }

                double[] candidate = actors.get(c);
                double dx = candidate[0] - saved.targetX[s];
                double dy = candidate[1] - saved.targetY[s];
                double dz = candidate[2] - saved.targetZ[s];

                if (dx * dx + dy * dy + dz * dz <= 0.5625D)
                {
                    out[s] = c;
                    saved.targetX[s] = candidate[0];
                    saved.targetY[s] = candidate[1];
                    saved.targetZ[s] = candidate[2];

                    break;
                }
            }
        }

        for (int c = 0; c < actors.size(); c++)
        {
            boolean claimed = false;

            for (int s = 0; s < Light.ACTOR_SLOTS; s++)
            {
                if (out[s] == c)
                {
                    claimed = true;

                    break;
                }
            }

            if (claimed)
            {
                continue;
            }

            int slot = -1;

            for (int s = 0; s < Light.ACTOR_SLOTS; s++)
            {
                if (out[s] == -1)
                {
                    slot = s;

                    break;
                }
            }

            if (slot < 0)
            {
                break;
            }

            double[] candidate = actors.get(c);

            out[slot] = c;
            saved.hasTarget[slot] = true;
            saved.targetX[slot] = candidate[0];
            saved.targetY[slot] = candidate[1];
            saved.targetZ[slot] = candidate[2];
            saved.snapValid[slot] = false;
        }

        for (int s = 0; s < Light.ACTOR_SLOTS; s++)
        {
            if (out[s] == -1)
            {
                saved.hasTarget[s] = false;
                saved.snapValid[s] = false;
            }
        }
    }


    private static void renderActorTile(ClientWorld world, OccluderCache.Entry occluders,
        ShaderProgram shader, Light light, Persisted saved, int slot, double ax, double ay, double az,
        int tile)
    {
        double dx = ax - light.x;
        double dy = ay - light.y;
        double dz = az - light.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (dist < ACTOR_FIT_RADIUS * 0.1F)
        {
            return;
        }

        float fit = ACTOR_FIT_RADIUS * LezyLightAPI.actorFitScale();

        if (!saved.snapValid[slot])
        {
            saved.snapX[slot] = ax;
            saved.snapY[slot] = ay;
            saved.snapZ[slot] = az;
            saved.snapDist[slot] = dist;
            saved.snapValid[slot] = true;
        }
        else
        {
            double hx = ax - saved.snapX[slot];
            double hy = ay - saved.snapY[slot];
            double hz = az - saved.snapZ[slot];
            double drift = Math.sqrt(hx * hx + hy * hy + hz * hz);
            double deadzone = 0.25D * fit;

            if (drift > deadzone)
            {
                double pull = (drift - deadzone) / drift;

                saved.snapX[slot] += hx * pull;
                saved.snapY[slot] += hy * pull;
                saved.snapZ[slot] += hz * pull;
            }

            double dDist = dist - saved.snapDist[slot];
            double distDeadzone = 0.15D * fit;

            if (Math.abs(dDist) > distDeadzone)
            {
                saved.snapDist[slot] += Math.signum(dDist) * (Math.abs(dDist) - distDeadzone);
            }
        }

        double distQ = saved.snapDist[slot];
        float near = Math.max(0.3F, (float) distQ - fit * 1.5F);
        float far = Math.max((float) distQ + fit * 2F, Math.min(light.range, (float) distQ + fit * 8F));
        float half = (float) Math.atan(fit / distQ) * 1.25F;

        half = Math.max((float) Math.toRadians(5D), Math.min((float) Math.toRadians(85D), half));

        double qx = saved.snapX[slot];
        double qy = saved.snapY[slot];
        double qz = saved.snapZ[slot];

        Matrix4f projection = new Matrix4f().perspective(half * 2F, 1F, near, far);
        Vector3f dir = new Vector3f((float) (qx - light.x), (float) (qy - light.y), (float) (qz - light.z)).normalize();
        Vector3f up = Math.abs(dir.y) > 0.99F ? new Vector3f(0F, 0F, 1F) : new Vector3f(0F, 1F, 0F);
        float lx = (float) (light.x - occluders.originX);
        float ly = (float) (light.y - occluders.originY);
        float lz = (float) (light.z - occluders.originZ);
        Matrix4f view = new Matrix4f().lookAt(
            lx, ly, lz,
            lx + dir.x, ly + dir.y, lz + dir.z,
            up.x, up.y, up.z);

        ShadowAtlas.setSubRect(null);
        ShadowAtlas.beginTile(tile);

        if (ACTOR_STATIC)
        {
            drawOccluders(occluders, view, projection, shader);
        }

        suppressActorOffset = true;

        try
        {
            renderEntities(view, projection, tile,
                occluders.originX, occluders.originY, occluders.originZ,
                light, light.range, tickDelta(), null);
        }
        finally
        {
            suppressActorOffset = false;
            applyActorDepthOffset();
        }

        reassertPassState(tile);

        light.actorTile[slot] = tile;
        light.actorNear[slot] = near;
        light.actorFar[slot] = far;
        light.actorTan[slot] = (float) Math.tan(half);
        light.actorMatrix[slot].set(projection).mul(view).translate(
            -occluders.originX, -occluders.originY, -occluders.originZ);

        if (ACTOR_DEBUG)
        {
            LOG.info("[lezylight] actordbg f={} slot={} tile={} dist={} distQ={}",
                frame, slot, tile, String.format("%.3f", dist), String.format("%.3f", distQ));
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


    private static void recordCaster(double x, double y, double z, double margin)
    {
        if (casterCount >= MAX_CASTERS)
        {
            casterOverflow = true;

            return;
        }

        CASTERS[casterCount][0] = x;
        CASTERS[casterCount][1] = y;
        CASTERS[casterCount][2] = z;
        CASTERS[casterCount][3] = margin;
        casterCount++;
    }


    private static int[] computeDynRects(Matrix4f[] views, Matrix4f[] projections,
        OccluderCache.Entry occluders, int baseTiles)
    {
        if (NO_PARTIAL || casterOverflow || casterCount == 0)
        {
            return null;
        }

        int[] rects = new int[24];
        int tile = ShadowAtlas.TILE_SIZE;

        for (int f = 0; f < 6; f++)
        {
            rects[f * 4 + 2] = tile;
            rects[f * 4 + 3] = tile;
        }

        for (int f = 0; f < baseTiles; f++)
        {
            float minU = tile;
            float minV = tile;
            float maxU = 0F;
            float maxV = 0F;
            boolean full = false;

            for (int c = 0; c < casterCount && !full; c++)
            {
                double cx = CASTERS[c][0] - occluders.originX;
                double cy = CASTERS[c][1] - occluders.originY;
                double cz = CASTERS[c][2] - occluders.originZ;
                double r = CASTERS[c][3];

                for (int corner = 0; corner < 8; corner++)
                {
                    RECT_CORNER.set(
                        (float) (cx + ((corner & 1) == 0 ? -r : r)),
                        (float) (cy + ((corner & 2) == 0 ? -r : r)),
                        (float) (cz + ((corner & 4) == 0 ? -r : r)),
                        1F);
                    views[f].transform(RECT_CORNER);
                    projections[f].transform(RECT_CORNER);

                    if (RECT_CORNER.w < 0.001F)
                    {
                        full = true;

                        break;
                    }

                    float u = (RECT_CORNER.x / RECT_CORNER.w * 0.5F + 0.5F) * tile;
                    float v = (RECT_CORNER.y / RECT_CORNER.w * 0.5F + 0.5F) * tile;

                    minU = Math.min(minU, u);
                    minV = Math.min(minV, v);
                    maxU = Math.max(maxU, u);
                    maxV = Math.max(maxV, v);
                }
            }

            if (!full)
            {
                int x0 = Math.max(0, (int) Math.floor(minU) - RECT_PAD);
                int y0 = Math.max(0, (int) Math.floor(minV) - RECT_PAD);
                int x1 = Math.min(tile, (int) Math.ceil(maxU) + RECT_PAD);
                int y1 = Math.min(tile, (int) Math.ceil(maxV) + RECT_PAD);

                if (x1 <= x0 || y1 <= y0)
                {
                    rects[f * 4] = 0;
                    rects[f * 4 + 1] = 0;
                    rects[f * 4 + 2] = 0;
                    rects[f * 4 + 3] = 0;
                }
                else if ((long) (x1 - x0) * (y1 - y0) < (long) tile * tile * 15L / 16L)
                {
                    rects[f * 4] = x0;
                    rects[f * 4 + 1] = y0;
                    rects[f * 4 + 2] = x1;
                    rects[f * 4 + 3] = y1;
                }
            }
        }

        return rects;
    }


    private static int[] mergeRectsWithTile(int[] cur, int curMask, int[] saved, int savedMask,
        int baseTiles, int tile)
    {
        if (cur == null)
        {
            return null;
        }

        int[] out = new int[24];

        for (int f = 0; f < 6; f++)
        {
            out[f * 4 + 2] = tile;
            out[f * 4 + 3] = tile;
        }

        for (int f = 0; f < baseTiles; f++)
        {
            boolean hasCur = (curMask & (1 << f)) != 0;
            boolean hasSaved = saved != null && (savedMask & (1 << f)) != 0;

            if (hasCur && hasSaved)
            {
                out[f * 4] = Math.min(cur[f * 4], saved[f * 4]);
                out[f * 4 + 1] = Math.min(cur[f * 4 + 1], saved[f * 4 + 1]);
                out[f * 4 + 2] = Math.max(cur[f * 4 + 2], saved[f * 4 + 2]);
                out[f * 4 + 3] = Math.max(cur[f * 4 + 3], saved[f * 4 + 3]);
            }
            else if (hasCur)
            {
                System.arraycopy(cur, f * 4, out, f * 4, 4);
            }
            else if (hasSaved)
            {
                System.arraycopy(saved, f * 4, out, f * 4, 4);
            }
        }

        return out;
    }


    private static int dynamicFaceMask(Light light)
    {
        double lightX = light.x;
        double lightY = light.y;
        double lightZ = light.z;
        float range = light.range;
        double rangeSq = (double) range * range;
        int mask = 0;

        casterCount = 0;
        casterOverflow = false;

        for (EntityEntry entity : LIGHT_ENTITIES)
        {
            if (entity.distSq <= rangeSq)
            {
                mask |= faceBits(entity.x - lightX, entity.y - lightY, entity.z - lightZ, entity.margin);
                recordCaster(entity.x, entity.y, entity.z, entity.margin);
            }
        }

        for (ActorEntry actor : LIGHT_ACTORS)
        {
            double dx = actor.tx - lightX;
            double dy = actor.ty - lightY;
            double dz = actor.tz - lightZ;
            double actorReach = range + actor.margin;

            if (dx * dx + dy * dy + dz * dz <= actorReach * actorReach)
            {
                mask |= faceBits(dx, dy, dz, actor.margin);
                recordCaster(actor.tx, actor.ty, actor.tz, actor.margin);
            }
        }

        double glassReach = range + 2D;
        double glassReachSq = glassReach * glassReach;

        for (GlassFormCollector.GlassBox box : GlassFormCollector.getBoxes())
        {
            double dx = box.matrix.m30() - lightX;
            double dy = box.matrix.m31() - lightY;
            double dz = box.matrix.m32() - lightZ;
            double glassMargin = 2D;

            if (dx * dx + dy * dy + dz * dz <= glassReachSq)
            {
                mask |= faceBits(dx, dy, dz, glassMargin);
                recordCaster(box.matrix.m30(), box.matrix.m31(), box.matrix.m32(), glassMargin);
            }
        }

        for (ModelBlockEntry entry : LIGHT_MODEL_BLOCKS)
        {
            double dx = entry.x - lightX;
            double dy = entry.y - lightY;
            double dz = entry.z - lightZ;
            Transform blockTransform = entry.props.getTransform();
            double maxScale = Math.max(Math.abs(blockTransform.scale.x),
                Math.max(Math.abs(blockTransform.scale.y), Math.abs(blockTransform.scale.z)));
            double blockMargin = Math.max(2D, maxScale * 2.5D);
            double blockReach = range + blockMargin;

            if (dx * dx + dy * dy + dz * dz <= blockReach * blockReach)
            {
                mask |= faceBits(dx, dy, dz, blockMargin);
                recordCaster(entry.x, entry.y, entry.z, blockMargin);
            }
        }

        return mask;
    }


    private static int faceBits(double dx, double dy, double dz, double margin)
    {
        int bits = 0;

        for (int f = 0; f < 6; f++)
        {
            Vector3f dir = FACE_DIR[f];

            if (dx * dir.x + dy * dir.y + dz * dir.z > -margin)
            {
                bits |= 1 << f;
            }
        }

        return bits;
    }


    private static boolean facesDir(double dx, double dy, double dz, double margin, Vector3f dir)
    {
        return dir == null || dx * dir.x + dy * dir.y + dz * dir.z > -margin;
    }


    private static List<ModelBlockEntry> modelBlocksInChunk(ClientWorld world, int chunkX, int chunkZ)
    {
        if (mbCacheFrame != frame)
        {
            MB_CACHE.clear();
            mbCacheFrame = frame;
        }

        long key = ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);

        return MB_CACHE.computeIfAbsent(key, (k) -> scanModelBlocks(world, chunkX, chunkZ));
    }


    private static List<ModelBlockEntry> scanModelBlocks(ClientWorld world, int chunkX, int chunkZ)
    {
        WorldChunk chunk = world.getChunkManager().getWorldChunk(chunkX, chunkZ, false);

        if (chunk == null)
        {
            return Collections.emptyList();
        }

        List<ModelBlockEntry> out = new ArrayList<>();

        for (BlockEntity blockEntity : chunk.getBlockEntities().values())
        {
            if (!(blockEntity instanceof ModelBlockEntity modelBlock))
            {
                continue;
            }

            ModelProperties properties = modelBlock.getProperties();

            if (properties == null || properties.getForm() == null || !properties.isEnabled())
            {
                continue;
            }

            BlockPos pos = modelBlock.getPos();
            Transform t = properties.getTransform();

            out.add(new ModelBlockEntry(modelBlock, properties,
                pos.getX() + 0.5D + t.translate.x, pos.getY() + 0.5D + t.translate.y,
                pos.getZ() + 0.5D + t.translate.z));
        }

        return out;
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


    private static void reassertPassState(int tile)
    {
        reassertPassState(tile, false);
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

        for (EntityEntry entry : LIGHT_ENTITIES)
        {
            if (entry.distSq > rangeSq)
            {
                continue;
            }

            if (!facesDir(entry.x - lightX, entry.y - lightY, entry.z - lightZ, entry.margin, faceDir))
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


    private static Set<Integer> allowedEntityIds(Set<String> groups)
    {
        Set<Integer> ids = new HashSet<>();

        for (BaseFilmController controller : FilmLightTracker.controllers())
        {
            if (controller == null || controller.film == null)
            {
                continue;
            }

            Map<String, Integer> actors = controller.getActors();

            if (actors == null)
            {
                continue;
            }

            for (Map.Entry<String, Integer> entry : actors.entrySet())
            {
                for (Replay replay : controller.film.replays.getList())
                {
                    if (entry.getKey().equals(replay.getId())
                        && ActorCategories.allowed(groups, Replay.normalizeCategory(replay.category.get())))
                    {
                        ids.add(entry.getValue());

                        break;
                    }
                }
            }
        }

        return ids;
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
            reassertPassState(tile);

            for (ActorEntry actor : LIGHT_ACTORS)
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

                if (!facesDir(dx, dy, dz, actorMargin, faceDir))
                {
                    continue;
                }

                try
                {
                    Matrix4f model = FilmMatrices.getMatrixForRenderWithRotation(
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

                reassertPassState(tile);
            }

            for (ModelBlockEntry entry : LIGHT_MODEL_BLOCKS)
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

                if (!facesDir(dx, dy, dz, blockMargin, faceDir))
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

                reassertPassState(tile);
            }

            FormUtilsClient.getProvider().draw();
        }
        finally
        {
            BBSRendering.setIris(previousIris);
            reassertPassState(tile);
        }
    }


    private ShadowMapper()
    {}


    private static final class Persisted
    {
        int tile;
        final Matrix4f matrix = new Matrix4f();
        final int[] actorTile = {-1, -1, -1, -1};
        final float[] actorNear = new float[Light.ACTOR_SLOTS];
        final float[] actorFar = new float[Light.ACTOR_SLOTS];
        final float[] actorTan = new float[Light.ACTOR_SLOTS];
        final Matrix4f[] actorMatrix = {new Matrix4f(), new Matrix4f(), new Matrix4f(), new Matrix4f()};
        final boolean[] hasTarget = new boolean[Light.ACTOR_SLOTS];
        final double[] targetX = new double[Light.ACTOR_SLOTS];
        final double[] targetY = new double[Light.ACTOR_SLOTS];
        final double[] targetZ = new double[Light.ACTOR_SLOTS];
        final boolean[] snapValid = new boolean[Light.ACTOR_SLOTS];
        final double[] snapX = new double[Light.ACTOR_SLOTS];
        final double[] snapY = new double[Light.ACTOR_SLOTS];
        final double[] snapZ = new double[Light.ACTOR_SLOTS];
        final double[] snapDist = new double[Light.ACTOR_SLOTS];

        final int[] lastDynRects = new int[24];
        boolean valid;
        boolean staticValid;
        boolean hadDynamic;
        int lastDynMask;
        int tiles;
        double x;
        double y;
        double z;
        float dirX;
        float dirY;
        float dirZ;
        float range;
        float cosOuter;
        boolean dispersed;
        boolean groupFilter;
        int groupsHash;
        int occludersFrame = -1;
        int lastActorCount = -1;


        boolean sameState(Light light, int tileCount)
        {
            return this.tiles == tileCount
                && Math.abs(this.x - light.x) < 1e-4D
                && Math.abs(this.y - light.y) < 1e-4D
                && Math.abs(this.z - light.z) < 1e-4D
                && Math.abs(this.dirX - light.dirX) < 1e-4F
                && Math.abs(this.dirY - light.dirY) < 1e-4F
                && Math.abs(this.dirZ - light.dirZ) < 1e-4F
                && Math.abs(this.range - light.range) < 1e-4F
                && Math.abs(this.cosOuter - light.cosOuter) < 1e-4F
                && this.dispersed == (light.dispersion > 0.001F)
                && this.groupFilter == light.groupFilter
                && this.groupsHash == light.groups.hashCode();
        }


        void record(Light light, int tileCount, boolean dynamic, int dynMask, int[] dynRects)
        {
            this.valid = true;
            this.recordDynamic(dynamic, dynMask, dynRects);
            this.tiles = tileCount;
            this.x = light.x;
            this.y = light.y;
            this.z = light.z;
            this.dirX = light.dirX;
            this.dirY = light.dirY;
            this.dirZ = light.dirZ;
            this.range = light.range;
            this.cosOuter = light.cosOuter;
            this.dispersed = light.dispersion > 0.001F;
            this.groupFilter = light.groupFilter;
            this.groupsHash = light.groups.hashCode();
        }


        void recordDynamic(boolean dynamic, int dynMask, int[] dynRects)
        {
            this.hadDynamic = dynamic;
            this.lastDynMask = dynMask;

            if (dynamic)
            {
                if (dynRects != null)
                {
                    System.arraycopy(dynRects, 0, this.lastDynRects, 0, 24);
                }
                else
                {
                    for (int f = 0; f < 6; f++)
                    {
                        this.lastDynRects[f * 4] = 0;
                        this.lastDynRects[f * 4 + 1] = 0;
                        this.lastDynRects[f * 4 + 2] = ShadowAtlas.TILE_SIZE;
                        this.lastDynRects[f * 4 + 3] = ShadowAtlas.TILE_SIZE;
                    }
                }
            }
        }
    }


    private static final class EntityEntry
    {
        final Entity entity;
        final double x;
        final double y;
        final double z;
        final double centerY;
        final double margin;
        final double distSq;
        final double centerDistSq;


        EntityEntry(Entity entity, double x, double y, double z, double centerY,
            double margin, double distSq, double centerDistSq)
        {
            this.entity = entity;
            this.x = x;
            this.y = y;
            this.z = z;
            this.centerY = centerY;
            this.margin = margin;
            this.distSq = distSq;
            this.centerDistSq = centerDistSq;
        }
    }


    private static final class ActorEntry
    {
        final BaseFilmController controller;
        final IEntity actor;
        final Form form;
        final String category;
        final float transition;
        final double x;
        final double y;
        final double z;
        final double tx;
        final double ty;
        final double tz;
        final double margin;


        ActorEntry(BaseFilmController controller, IEntity actor, Form form, String category,
            float transition, double x, double y, double z,
            double tx, double ty, double tz, double margin)
        {
            this.controller = controller;
            this.actor = actor;
            this.form = form;
            this.category = category;
            this.transition = transition;
            this.x = x;
            this.y = y;
            this.z = z;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.margin = margin;
        }
    }


    private static final class ModelBlockEntry
    {
        final ModelBlockEntity block;
        final ModelProperties props;
        final double x;
        final double y;
        final double z;


        ModelBlockEntry(ModelBlockEntity block, ModelProperties props, double x, double y, double z)
        {
            this.block = block;
            this.props = props;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
