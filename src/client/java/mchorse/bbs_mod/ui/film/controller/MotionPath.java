package mchorse.bbs_mod.ui.film.controller;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.ik.IKControls;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmMatrices;
import mchorse.bbs_mod.film.FilmTarget;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.MotionPathValue;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.tracks.AnchorResolver;
import mchorse.bbs_mod.film.replays.tracks.TrackBehaviours;
import mchorse.bbs_mod.film.replays.tracks.TrackContext;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.film.replays.tracks.TrackKind;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.ValueMotionPath;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The selected replay's (or bone's) world trajectory drawn into the film viewport —
 * Blender's motion paths: a sampled curve with a dot per tick, a marker per keyframe and a
 * highlight on the current frame, all configured through {@link ValueMotionPath}.
 *
 * <p>The root path comes straight from the position channels. The BONE path is the expensive
 * one: a bone's world position must be simulated tick by tick, so it runs on a scratch entity
 * (never the on-screen model) into a cached point list, recomputed only when the animation
 * changes — a cheap structural signature plus a divergence check against one live sample.
 * Procedural limb motion and physics are approximate there; keyframed pose and IK are exact.
 *
 * <p>Drawn in the 3D pass (camera-relative, depth disabled): the curve is a camera-facing
 * ribbon, the dots are small axis-aligned cubes.
 */
public class MotionPath
{
    /** The colours paths are handed in turn; a new path takes the first one no path of the replay has. */
    public static final int[] PALETTE = {0x00c8ff, 0xff3da6, 0x3dff5a, 0xffe600, 0xa45cff, 0xff7a1a, 0x1affd5, 0xff2e2e};

    public static final String ROOT = "root";
    public static final String ANCHOR = "anchor";
    private static final String BONE = "bone:";

    private static final float[] COLOR_A = new float[3];
    private static final float[] COLOR_B = new float[3];
    private static final float[] DOT_COLOR = new float[3];
    private static final float[] SCRATCH = new float[3];

    private static final Vector3d POINT_A = new Vector3d();
    private static final Vector3d POINT_B = new Vector3d();

    /* Bone path cache (one editor at a time) plus per-replay saved paths cache. */
    private static String boneCacheSignature;
    private static BoneTrajectory boneCache;
    private static String trackedCacheSignature;
    private static List<BoneTrajectory> trackedCache;
    private static final Map<String, SavedReplayPaths> SAVED_CACHE = new HashMap<>();
    private static final Vector3d LIVE = new Vector3d();
    private static final Vector3f TEMP = new Vector3f();

    /* Scratch entities reused across recomputes (re-posed per tick), keyed by the live form's
     * identity so a recompute — which happens every frame while a bone is being dragged — does
     * not pay a deep form copy each time; entries are only rebuilt when a form itself changes. */
    private static final Map<Form, StubEntity> SCRATCH_POOL = new IdentityHashMap<>();
    private static World scratchWorld;

    /* The animator's action slots (mirrors Animator#setup) — emptied on the scratch form so the
     * always-applied actions don't perturb the sampled bone path. */
    private static final String[] ACTION_KEYS = {
        "idle", "running", "sprinting", "crouching", "crouching_idle", "dying", "falling",
        "swimming", "swimming_idle", "riding", "riding_idle", "flying", "flying_idle",
        "swipe", "jump", "jump_alt", "hurt", "land", "shoot", "consume", "base_pre", "base_post"
    };

    /* Saved motion path list helpers (bbs-fs dev) */

    /** How a target is written down in {@link MotionPathValue#target}; null for nothing to follow. */
    public static String key(FilmTarget target)
    {
        if (target == null || target.isNone())
        {
            return null;
        }

        return switch (target.kind())
        {
            case ROOT -> ROOT;
            case ANCHOR -> ANCHOR;
            case BONE -> BONE + target.bone();
            default -> null;
        };
    }

    public static FilmTarget target(String key)
    {
        if (ANCHOR.equals(key))
        {
            return FilmTarget.anchor(null);
        }

        if (key != null && key.startsWith(BONE))
        {
            return FilmTarget.bone(key.substring(BONE.length()), null);
        }

        return FilmTarget.root(null);
    }

    /** The bone or anchor a path follows, short; empty for the root. */
    public static String shortName(String key)
    {
        if (key == null || ROOT.equals(key))
        {
            return "";
        }

        String name = key.startsWith(BONE) ? key.substring(BONE.length()) : key;
        int dot = name.lastIndexOf('.');

        return dot >= 0 ? name.substring(dot + 1) : name;
    }

    /** M: put the path of what's selected on screen, or take it off if it's there already. */
    public static void toggle(Replay replay, FilmTarget target)
    {
        String key = key(target);

        if (replay == null || key == null)
        {
            return;
        }

        MotionPathValue existing = replay.motionPaths.find(key);

        if (existing != null)
        {
            remove(replay, existing);
        }
        else
        {
            add(replay, key);
        }
    }

    public static void add(Replay replay, String key)
    {
        if (replay == null || key == null || key.isEmpty() || replay.motionPaths.find(key) != null)
        {
            return;
        }

        MotionPathValue path = new MotionPathValue("");

        path.target.set(key);
        path.color.set(nextColor(replay));

        BaseValue.edit(replay.motionPaths, (v) ->
        {
            replay.motionPaths.add(path);
            replay.motionPaths.sync();
        });
    }

    public static void remove(Replay replay, MotionPathValue path)
    {
        if (replay == null || path == null)
        {
            return;
        }

        BaseValue.edit(replay.motionPaths, (v) ->
        {
            replay.motionPaths.getAllTyped().remove(path);
            replay.motionPaths.sync();
        });
    }

    public static void clear(Replay replay)
    {
        if (replay == null)
        {
            return;
        }

        BaseValue.edit(replay.motionPaths, (v) ->
        {
            replay.motionPaths.getAllTyped().clear();
            replay.motionPaths.sync();
        });
    }

    public static int nextColor(Replay replay)
    {
        return nextColor(replay == null ? List.of() : replay.motionPaths.getAllTyped());
    }

    /** Pure overload for headless tests. */
    public static int nextColor(List<MotionPathValue> paths)
    {
        Set<Integer> used = new HashSet<>();

        for (MotionPathValue path : paths)
        {
            used.add(path.color.get());
        }

        for (int color : PALETTE)
        {
            if (!used.contains(color))
            {
                return color;
            }
        }

        return PALETTE[used.size() % PALETTE.length];
    }

    /** Whether the path was asked for and couldn't be sampled (its bone is gone, the form has none). */
    public static boolean isBroken(Replay replay, MotionPathValue path)
    {
        if (replay == null || path == null)
        {
            return false;
        }

        SavedReplayPaths paths = SAVED_CACHE.get(replay.getId());

        return paths != null && paths.failed.contains(path.target.get());
    }

    /**
     * Render every saved motion path in {@link Replay#motionPaths} in its own colour.
     * Samples all listed bone/anchor paths in a single pass per tick over the scratch entity.
     */
    public static void renderSaved(WorldRenderContext context, ValueMotionPath config, UIFilmController controller, Film film, Replay replay, float currentTick)
    {
        if (film != null)
        {
            Set<String> kept = new HashSet<>();

            for (Replay other : film.replays.getList())
            {
                if (!other.motionPaths.getAllTyped().isEmpty())
                {
                    kept.add(other.getId());
                }
            }

            SAVED_CACHE.keySet().retainAll(kept);
        }

        List<MotionPathValue> paths = replay == null ? List.of() : replay.motionPaths.getAllTyped();

        if (paths.isEmpty() || replay.relative.get())
        {
            return;
        }

        SavedReplayPaths cached = sampledSavedPaths(controller, film, replay, paths);

        for (MotionPathValue path : paths)
        {
            String key = path.target.get();
            Trajectory trajectory = ROOT.equals(key)
                ? rootTrajectory(replay)
                : (cached == null ? null : cached.trajectories.get(key));

            if (trajectory != null)
            {
                draw(context, config, trajectory, currentTick, path.color.get());
            }
        }
    }

    public static void render(WorldRenderContext context, ValueMotionPath config, UIFilmController controller, Replay replay, FilmTarget target, float currentTick)
    {
        if (replay == null || replay.relative.get())
        {
            return;
        }

        /* The same target the gizmo is on, so the path is the trajectory of the thing being
         * dragged. Root is the fallback in both senses: the target's own, and what a bone or
         * anchor falls back to when its path cannot be sampled (no form, no world yet). */
        Trajectory trajectory = target == null || target.is(FilmTarget.Kind.ROOT) || target.isNone()
            ? null
            : sampledTrajectory(controller, replay, target);

        if (trajectory == null)
        {
            trajectory = rootTrajectory(replay);
        }

        if (trajectory == null)
        {
            return;
        }

        draw(context, config, trajectory, currentTick);
    }

    /**
     * Render motion paths for all explicitly tracked bones of {@code replay} simultaneously.
     * Samples all tracked bones in a single pass over the scratch entity per tick so multiple
     * limbs/IK targets share one pose + IK solve per tick.
     */
    public static void renderTracked(WorldRenderContext context, ValueMotionPath config, UIFilmController controller, Replay replay, Set<String> trackedBones, float currentTick)
    {
        if (replay == null || replay.relative.get() || trackedBones == null || trackedBones.isEmpty())
        {
            return;
        }

        List<BoneTrajectory> trajectories = sampledTrackedTrajectories(controller, replay, trackedBones);

        if (trajectories == null || trajectories.isEmpty())
        {
            return;
        }

        for (BoneTrajectory trajectory : trajectories)
        {
            draw(context, config, trajectory, currentTick);
        }
    }

    /* Drawing */

    private static void draw(WorldRenderContext context, ValueMotionPath config, Trajectory trajectory, float currentTick)
    {
        draw(context, config, trajectory, currentTick, config.color.get());
    }

    private static void draw(WorldRenderContext context, ValueMotionPath config, Trajectory trajectory, float currentTick, int lineColor)
    {
        float first = trajectory.first();
        float last = trajectory.last();

        /* Limit the drawn part to a window around the current frame. */
        if (config.aroundCurrent.get())
        {
            first = Math.max(first, currentTick - config.before.get());
            last = Math.min(last, currentTick + config.after.get());

            if (first > last)
            {
                return;
            }
        }

        Camera camera = context.camera();
        MatrixStack stack = context.matrixStack();

        double cx = camera.getPos().x;
        double cy = camera.getPos().y;
        double cz = camera.getPos().z;

        Matrix4f matrix = stack.peek().getPositionMatrix();
        float halfWidth = config.width.get() * 0.5F;

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        /* The interpolated curve: a camera-facing ribbon with an optional dot on every
         * tick (so the spacing shows speed), the exact endpoints kept. */
        trajectory.worldAt(first, POINT_A);
        POINT_A.sub(cx, cy, cz);

        gradient(config, lineColor, first, currentTick, first, last, COLOR_A);

        if (config.frames.get())
        {
            dot(builder, stack, POINT_A, config.frameSize.get(), brighten(COLOR_A, DOT_COLOR));
        }

        for (float tick = first; tick < last; )
        {
            tick = Math.min(tick + 1F, last);

            trajectory.worldAt(tick, POINT_B);
            POINT_B.sub(cx, cy, cz);

            gradient(config, lineColor, tick, currentTick, first, last, COLOR_B);
            ribbon(builder, matrix, POINT_A, POINT_B, COLOR_A, COLOR_B, halfWidth);

            if (config.frames.get())
            {
                dot(builder, stack, POINT_B, config.frameSize.get(), brighten(COLOR_B, DOT_COLOR));
            }

            POINT_A.set(POINT_B);
            System.arraycopy(COLOR_B, 0, COLOR_A, 0, 3);
        }

        /* A bigger marker on every keyframe inside the window. */
        if (config.keyframes.get())
        {
            unpack(config.keyframeColor.get(), SCRATCH);

            for (float tick : trajectory.keyframeTicks())
            {
                if (tick >= first && tick <= last)
                {
                    trajectory.worldAt(tick, POINT_B);
                    POINT_B.sub(cx, cy, cz);
                    dot(builder, stack, POINT_B, config.keyframeSize.get(), SCRATCH);
                }
            }
        }

        /* The current frame's place on the path, when it falls inside the window. */
        if (config.current.get() && currentTick >= first && currentTick <= last)
        {
            unpack(config.currentColor.get(), SCRATCH);
            trajectory.worldAt(currentTick, POINT_B);
            POINT_B.sub(cx, cy, cz);
            dot(builder, stack, POINT_B, config.currentSize.get(), SCRATCH);
        }

        { net.minecraft.client.render.BuiltBuffer __bbsBuilt = builder.endNullable(); if (__bbsBuilt != null) BufferRenderer.drawWithGlobalProgram(__bbsBuilt); }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /**
     * The colour for a point at {@code tick}: the line colour at the current
     * frame, fading to {@code pastColor} fully in the past and {@code futureColor}
     * fully in the future. With the gradient off it is just the line colour.
     */
    private static void gradient(ValueMotionPath config, int lineColor, float tick, float current, float first, float last, float[] out)
    {
        unpack(lineColor, out);

        if (!config.gradient.get())
        {
            return;
        }

        float factor;

        if (tick <= current)
        {
            factor = current <= first ? 0F : -(current - tick) / (current - first);
        }
        else
        {
            factor = current >= last ? 0F : (tick - current) / (last - current);
        }

        unpack(factor < 0F ? config.pastColor.get() : config.futureColor.get(), SCRATCH);

        float weight = Math.abs(factor);

        out[0] += (SCRATCH[0] - out[0]) * weight;
        out[1] += (SCRATCH[1] - out[1]) * weight;
        out[2] += (SCRATCH[2] - out[2]) * weight;
    }

    /** Lighten a colour towards white, so the per-frame dots read against the ribbon they sit on. */
    private static float[] brighten(float[] src, float[] out)
    {
        out[0] = src[0] + (1F - src[0]) * 0.45F;
        out[1] = src[1] + (1F - src[1]) * 0.45F;
        out[2] = src[2] + (1F - src[2]) * 0.45F;

        return out;
    }

    private static void dot(BufferBuilder builder, MatrixStack stack, Vector3d point, float radius, float[] color)
    {
        float half = radius * BBSSettings.getScreenSizeScale((float) point.length());

        Draw.fillBox(builder, stack, (float) point.x - half, (float) point.y - half, (float) point.z - half, (float) point.x + half, (float) point.y + half, (float) point.z + half, color[0], color[1], color[2], 1F);
    }

    /**
     * One flat quad from {@code a} to {@code b}, widened along the vector
     * perpendicular to both the segment and the view ray (the segment midpoint,
     * since the coordinates are camera-relative), so the ribbon always faces the
     * camera. Its width is distance-scaled to stay a constant on-screen size.
     */
    private static void ribbon(BufferBuilder builder, Matrix4f matrix, Vector3d a, Vector3d b, float[] colorA, float[] colorB, float halfWidth)
    {
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double dz = b.z - a.z;

        double mx = (a.x + b.x) * 0.5;
        double my = (a.y + b.y) * 0.5;
        double mz = (a.z + b.z) * 0.5;

        /* side = segment x view ray */
        double sx = dy * mz - dz * my;
        double sy = dz * mx - dx * mz;
        double sz = dx * my - dy * mx;
        double length = Math.sqrt(sx * sx + sy * sy + sz * sz);

        if (length < 1.0E-6)
        {
            return;
        }

        double half = halfWidth * BBSSettings.getScreenSizeScale((float) Math.sqrt(mx * mx + my * my + mz * mz)) / length;

        sx *= half;
        sy *= half;
        sz *= half;

        float ax1 = (float) (a.x + sx), ay1 = (float) (a.y + sy), az1 = (float) (a.z + sz);
        float ax2 = (float) (a.x - sx), ay2 = (float) (a.y - sy), az2 = (float) (a.z - sz);
        float bx1 = (float) (b.x + sx), by1 = (float) (b.y + sy), bz1 = (float) (b.z + sz);
        float bx2 = (float) (b.x - sx), by2 = (float) (b.y - sy), bz2 = (float) (b.z - sz);

        builder.vertex(matrix, ax1, ay1, az1).color(colorA[0], colorA[1], colorA[2], 1F);
        builder.vertex(matrix, ax2, ay2, az2).color(colorA[0], colorA[1], colorA[2], 1F);
        builder.vertex(matrix, bx2, by2, bz2).color(colorB[0], colorB[1], colorB[2], 1F);

        builder.vertex(matrix, ax1, ay1, az1).color(colorA[0], colorA[1], colorA[2], 1F);
        builder.vertex(matrix, bx2, by2, bz2).color(colorB[0], colorB[1], colorB[2], 1F);
        builder.vertex(matrix, bx1, by1, bz1).color(colorB[0], colorB[1], colorB[2], 1F);
    }

    private static void unpack(int color, float[] out)
    {
        out[0] = Colors.getR(color);
        out[1] = Colors.getG(color);
        out[2] = Colors.getB(color);
    }

    /* Root trajectory: straight from the position channels (cheap). */

    private static Trajectory rootTrajectory(Replay replay)
    {
        KeyframeChannel<Double> x = replay.keyframes.x;
        KeyframeChannel<Double> y = replay.keyframes.y;
        KeyframeChannel<Double> z = replay.keyframes.z;

        float[] range = range(x, y, z);

        if (range == null)
        {
            return null;
        }

        TreeSet<Float> ticks = new TreeSet<>();

        collectTicks(ticks, x);
        collectTicks(ticks, y);
        collectTicks(ticks, z);

        return new RootTrajectory(replay, range[0], range[1], ticks);
    }

    private record RootTrajectory(Replay replay, float first, float last, TreeSet<Float> keyframeTicks) implements Trajectory
    {
        @Override
        public void worldAt(float tick, Vector3d out)
        {
            out.set(
                this.replay.keyframes.x.interpolate(tick),
                this.replay.keyframes.y.interpolate(tick),
                this.replay.keyframes.z.interpolate(tick)
            );
        }
    }

    /* Bone trajectory: simulated per tick on a scratch entity, cached. */

    /** The trajectory of a bone or of the form's anchor: both are sampled by posing a scratch
     *  entity tick by tick and reading a matrix off it, and differ only in which matrix. */
    private static Trajectory sampledTrajectory(UIFilmController controller, Replay replay, FilmTarget target)
    {
        World world = MinecraftClient.getInstance().world;
        Form form = replay.form.get();
        StubEntity mainScratch = ensureScratch(world, form);

        if (mainScratch == null)
        {
            return null;
        }

        Film film = controller.panel.getData();
        List<Replay> referenced = collectReferencedReplays(film, replay);
        Map<String, IEntity> liveEntities = controller.getEntities();

        /* Recompute only when the animation data actually changes (a content signature including
         * keyframe values). The previous per-frame "resample and compare" check was both the
         * source of the jitter — it re-posed the shared scratch entity, corrupting the IK warm-up
         * seed so each recompute drifted ~1cm — and self-triggering (a single off-sequence sample
         * never matches the in-sequence cached value). Without it the cached path is stable while
         * idle and only rebuilt on a real edit. */
        String signature = signature(replay, target, referenced);

        if (boneCache == null || !signature.equals(boneCacheSignature))
        {
            boneCache = computeSampledTrajectory(world, liveEntities, replay, mainScratch, referenced, target);
            boneCacheSignature = signature;
        }

        return boneCache;
    }

    private static SavedReplayPaths sampledSavedPaths(UIFilmController controller, Film film, Replay replay, List<MotionPathValue> paths)
    {
        List<String> sampledKeys = new ArrayList<>();

        for (MotionPathValue path : paths)
        {
            String key = path.target.get();

            if (key != null && !key.isEmpty() && !ROOT.equals(key))
            {
                sampledKeys.add(key);
            }
        }

        if (sampledKeys.isEmpty())
        {
            return null;
        }

        World world = MinecraftClient.getInstance().world;
        StubEntity mainScratch = ensureScratch(world, replay.form.get());

        if (mainScratch == null)
        {
            SavedReplayPaths broken = new SavedReplayPaths("", Map.of(), new HashSet<>(sampledKeys));

            SAVED_CACHE.put(replay.getId(), broken);

            return broken;
        }

        List<Replay> referenced = collectReferencedReplays(film, replay);
        String sig = savedSignature(replay, sampledKeys, referenced);
        SavedReplayPaths existing = SAVED_CACHE.get(replay.getId());

        if (existing != null && sig.equals(existing.signature))
        {
            return existing;
        }

        SavedReplayPaths computed = computeSavedPaths(world, controller.getEntities(), replay, mainScratch, referenced, sampledKeys, sig);

        SAVED_CACHE.put(replay.getId(), computed);

        return computed;
    }

    private static SavedReplayPaths computeSavedPaths(World world, Map<String, IEntity> liveEntities, Replay replay, StubEntity mainScratch, List<Replay> referenced, List<String> keys, String sig)
    {
        float[] range = range(replay, referenced);

        if (range == null)
        {
            return new SavedReplayPaths(sig, Map.of(), new HashSet<>(keys));
        }

        Map<String, IEntity> sampleEntities = new HashMap<>(liveEntities);
        List<Replay> activeReferenced = new ArrayList<>(referenced.size());

        sampleEntities.put(replay.getId(), mainScratch);

        for (Replay other : referenced)
        {
            StubEntity otherScratch = ensureScratch(world, other.form.get());

            if (otherScratch != null)
            {
                sampleEntities.put(other.getId(), otherScratch);
                activeReferenced.add(other);
            }
        }

        AnchorResolver anchorResolver = (anchor, transition) -> BaseFilmController.resolveAnchor(sampleEntities, anchor, transition);

        int base = (int) Math.floor(range[0]);
        int end = (int) Math.ceil(range[1]);
        int count = end - base + 1;
        int pathCount = keys.size();
        FilmTarget[] targets = new FilmTarget[pathCount];
        double[][] points = new double[pathCount][count * 3];
        boolean[] valid = new boolean[pathCount];

        Arrays.fill(valid, true);

        for (int p = 0; p < pathCount; p++)
        {
            targets[p] = target(keys.get(p));
        }

        try
        {
            for (int i = 0; i < count; i++)
            {
                poseScratchAtTick(sampleEntities, anchorResolver, replay, mainScratch, activeReferenced, base + i);

                for (int p = 0; p < pathCount; p++)
                {
                    if (!valid[p])
                    {
                        continue;
                    }

                    FilmTarget target = targets[p];
                    Matrix4f matrix = target.is(FilmTarget.Kind.ANCHOR)
                        ? FilmMatrices.getGizmoAnchorCompositeMatrix(sampleEntities, mainScratch, replay, 0D, 0D, 0D, 0F)
                        : FilmMatrices.getBoneCompositeMatrix(sampleEntities, mainScratch, replay, 0D, 0D, 0D, 0F, target.bone(), false);

                    if (matrix == null)
                    {
                        valid[p] = false;
                        continue;
                    }

                    matrix.getTranslation(TEMP);
                    LIVE.set(TEMP.x, TEMP.y, TEMP.z);

                    if (!target.is(FilmTarget.Kind.ANCHOR))
                    {
                        applyTargetOverride(mainScratch.getForm(), target.bone(), LIVE);
                    }

                    points[p][i * 3] = LIVE.x;
                    points[p][i * 3 + 1] = LIVE.y;
                    points[p][i * 3 + 2] = LIVE.z;
                }
            }
        }
        finally
        {
            RenderFrame.invalidate();
        }

        Map<String, Trajectory> trajectories = new HashMap<>(pathCount * 2);
        Set<String> failed = new HashSet<>();

        for (int p = 0; p < pathCount; p++)
        {
            String key = keys.get(p);

            if (!valid[p])
            {
                failed.add(key);
                continue;
            }

            TreeSet<Float> ticks = collectKeyframeTicks(replay, targets[p]);

            trajectories.put(key, new BoneTrajectory(base, count, points[p], range[0], range[1], ticks));
        }

        return new SavedReplayPaths(sig, trajectories, failed);
    }

    private static String savedSignature(Replay replay, List<String> keys, List<Replay> referenced)
    {
        StringBuilder builder = new StringBuilder(replay.getId()).append("|SAVED");

        for (String key : keys)
        {
            builder.append(',').append(key);
        }

        appendReplaySignature(builder, replay);

        for (Replay other : referenced)
        {
            builder.append(">>").append(other.getId());
            appendReplaySignature(builder, other);
        }

        return builder.toString();
    }

    private record SavedReplayPaths(String signature, Map<String, Trajectory> trajectories, Set<String> failed)
    {}

    private static List<BoneTrajectory> sampledTrackedTrajectories(UIFilmController controller, Replay replay, Set<String> trackedBones)
    {
        World world = MinecraftClient.getInstance().world;
        Form form = replay.form.get();
        StubEntity mainScratch = ensureScratch(world, form);

        if (mainScratch == null)
        {
            return null;
        }

        Film film = controller.panel.getData();
        List<Replay> referenced = collectReferencedReplays(film, replay);
        Map<String, IEntity> liveEntities = controller.getEntities();
        String signature = trackedSignature(replay, trackedBones, referenced);

        if (trackedCache == null || !signature.equals(trackedCacheSignature))
        {
            trackedCache = computeTrackedTrajectories(world, liveEntities, replay, mainScratch, referenced, trackedBones);
            trackedCacheSignature = signature;
        }

        return trackedCache;
    }

    private static List<BoneTrajectory> computeTrackedTrajectories(World world, Map<String, IEntity> liveEntities, Replay replay, StubEntity mainScratch, List<Replay> referenced, Set<String> trackedBones)
    {
        float[] range = range(replay, referenced);

        if (range == null)
        {
            return null;
        }

        Map<String, IEntity> sampleEntities = new HashMap<>(liveEntities);
        List<Replay> activeReferenced = new ArrayList<>(referenced.size());

        sampleEntities.put(replay.getId(), mainScratch);

        for (Replay other : referenced)
        {
            StubEntity otherScratch = ensureScratch(world, other.form.get());

            if (otherScratch != null)
            {
                sampleEntities.put(other.getId(), otherScratch);
                activeReferenced.add(other);
            }
        }

        AnchorResolver anchorResolver = (anchor, transition) -> BaseFilmController.resolveAnchor(sampleEntities, anchor, transition);

        int base = (int) Math.floor(range[0]);
        int end = (int) Math.ceil(range[1]);
        int count = end - base + 1;

        List<String> bones = new ArrayList<>(trackedBones);
        int boneCount = bones.size();
        double[][] points = new double[boneCount][count * 3];
        boolean[] valid = new boolean[boneCount];

        Arrays.fill(valid, true);

        try
        {
            for (int i = 0; i < count; i++)
            {
                int tick = base + i;

                poseScratchAtTick(sampleEntities, anchorResolver, replay, mainScratch, activeReferenced, tick);

                for (int b = 0; b < boneCount; b++)
                {
                    if (!valid[b])
                    {
                        continue;
                    }

                    String bonePath = bones.get(b);
                    Matrix4f matrix = FilmMatrices.getBoneCompositeMatrix(sampleEntities, mainScratch, replay, 0D, 0D, 0D, 0F, bonePath, false);

                    if (matrix == null)
                    {
                        valid[b] = false;
                        continue;
                    }

                    matrix.getTranslation(TEMP);
                    LIVE.set(TEMP.x, TEMP.y, TEMP.z);
                    applyTargetOverride(mainScratch.getForm(), bonePath, LIVE);

                    points[b][i * 3] = LIVE.x;
                    points[b][i * 3 + 1] = LIVE.y;
                    points[b][i * 3 + 2] = LIVE.z;
                }
            }
        }
        finally
        {
            RenderFrame.invalidate();
        }

        List<BoneTrajectory> result = new ArrayList<>(boneCount);

        for (int b = 0; b < boneCount; b++)
        {
            if (!valid[b])
            {
                continue;
            }

            String bonePath = bones.get(b);
            TreeSet<Float> ticks = collectKeyframeTicks(replay, FilmTarget.bone(bonePath, null));

            result.add(new BoneTrajectory(base, count, points[b], range[0], range[1], ticks));
        }

        return result;
    }

    private static void poseScratchAtTick(Map<String, IEntity> entities, AnchorResolver anchorResolver, Replay replay, StubEntity mainScratch, List<Replay> referenced, int tick)
    {
        for (Replay other : referenced)
        {
            IEntity otherEntity = entities.get(other.getId());

            if (otherEntity == null || otherEntity.getForm() == null)
            {
                continue;
            }

            int otherTick = other.getTick(tick);

            other.keyframes.apply(otherTick, otherEntity);
            otherEntity.update();
            otherEntity.getForm().update(otherEntity);
            TrackBehaviours.clearOverrides(otherEntity.getForm());
            other.properties.apply(TrackContext.frame(otherEntity.getForm(), 0F, anchorResolver), otherTick, 1F);
        }

        replay.keyframes.apply(tick, mainScratch);
        mainScratch.update();
        mainScratch.getForm().update(mainScratch);
        TrackBehaviours.clearOverrides(mainScratch.getForm());
        replay.properties.apply(TrackContext.frame(mainScratch.getForm(), 0F, anchorResolver), tick, 1F);

        RenderFrame.invalidate();
    }

    /**
     * Rebuild a scratch entity when its form changes. Its actions (the always-applied
     * idle/walk animations) are disabled: the renderer's animator switches and rewinds them per
     * tick from the entity's movement, which made the sampled bone path jitter. The path is meant
     * to show the authored motion (keyframes + IK), so the procedural overlay is dropped.
     */
    private static StubEntity ensureScratch(World world, Form form)
    {
        if (world == null || form == null)
        {
            return null;
        }

        if (scratchWorld != world || SCRATCH_POOL.size() > 32)
        {
            SCRATCH_POOL.clear();
            scratchWorld = world;
        }

        StubEntity entity = SCRATCH_POOL.get(form);

        if (entity == null)
        {
            Form copy = FormUtils.copy(form);

            if (copy == null)
            {
                return null;
            }

            disableActions(copy);

            entity = new StubEntity(world);
            entity.setForm(copy);
            SCRATCH_POOL.put(form, entity);
        }

        return entity;
    }

    private static BoneTrajectory computeSampledTrajectory(World world, Map<String, IEntity> liveEntities, Replay replay, StubEntity mainScratch, List<Replay> referenced, FilmTarget target)
    {
        float[] range = range(replay, referenced);

        if (range == null)
        {
            return null;
        }

        Map<String, IEntity> sampleEntities = new HashMap<>(liveEntities);
        List<Replay> activeReferenced = new ArrayList<>(referenced.size());

        sampleEntities.put(replay.getId(), mainScratch);

        for (Replay other : referenced)
        {
            StubEntity otherScratch = ensureScratch(world, other.form.get());

            if (otherScratch != null)
            {
                sampleEntities.put(other.getId(), otherScratch);
                activeReferenced.add(other);
            }
        }

        AnchorResolver anchorResolver = (anchor, transition) -> BaseFilmController.resolveAnchor(sampleEntities, anchor, transition);

        int base = (int) Math.floor(range[0]);
        int end = (int) Math.ceil(range[1]);
        int count = end - base + 1;

        double[] points = new double[count * 3];

        try
        {
            for (int i = 0; i < count; i++)
            {
                if (!sampleTargetWorld(sampleEntities, anchorResolver, replay, mainScratch, activeReferenced, target, base + i, LIVE))
                {
                    return null;
                }

                points[i * 3] = LIVE.x;
                points[i * 3 + 1] = LIVE.y;
                points[i * 3 + 2] = LIVE.z;
            }
        }
        finally
        {
            RenderFrame.invalidate();
        }

        TreeSet<Float> ticks = collectKeyframeTicks(replay, target);

        return new BoneTrajectory(base, count, points, range[0], range[1], ticks);
    }

    /** Collect the keyframe ticks that place markers along the sampled path, including IK drivers. */
    public static TreeSet<Float> collectKeyframeTicks(Replay replay, FilmTarget target)
    {
        IModel model = null;

        if (target.is(FilmTarget.Kind.BONE) && replay.form.get() != null)
        {
            String[] parts = splitBonePath(target.bone());

            if (parts != null && FormUtils.getForm(replay.form.get(), parts[0]) instanceof ModelForm modelForm)
            {
                if (FormUtilsClient.getRenderer(modelForm) instanceof ModelFormRenderer renderer)
                {
                    ModelInstance instance = renderer.getModel();

                    model = instance == null ? null : instance.model;
                }
            }
        }

        return collectKeyframeTicks(replay, target, model);
    }

    /** Testable overload that accepts an explicit model for IK chain bone resolution. */
    public static TreeSet<Float> collectKeyframeTicks(Replay replay, FilmTarget target, IModel model)
    {
        return collectKeyframeTicks(replay.form.get(), replay.properties, target, model);
    }

    /** Pure form+properties overload so headless tests can verify IK keyframe collection without booting Minecraft. */
    public static TreeSet<Float> collectKeyframeTicks(Form form, FormProperties properties, FilmTarget target, IModel model)
    {
        if (target.is(FilmTarget.Kind.BONE))
        {
            return collectBoneKeyframeTicks(form, properties, target.bone(), model);
        }

        TreeSet<Float> ticks = new TreeSet<>();
        String marker = trackMarker(target);

        for (KeyframeChannel<?> channel : properties.tracks.values())
        {
            if (channel.getId() != null && channel.getId().contains(marker))
            {
                collectTicks(ticks, channel);
            }
        }

        return ticks;
    }

    /** Collect keyframe ticks affecting a bone path, including its IK target, pole target and {@code ik_controls} drivers. */
    public static TreeSet<Float> collectBoneKeyframeTicks(Form form, FormProperties properties, String bonePath, IModel model)
    {
        TreeSet<Float> ticks = new TreeSet<>();
        String marker = bonePath.contains(".") ? bonePath.substring(bonePath.lastIndexOf('.') + 1) : bonePath;

        for (KeyframeChannel<?> channel : properties.tracks.values())
        {
            if (channel.getId() != null && channel.getId().contains(marker))
            {
                collectTicks(ticks, channel);
            }
        }

        if (form != null)
        {
            collectIKKeyframeTicks(ticks, form, properties, bonePath, model);
        }

        return ticks;
    }

    private static void collectIKKeyframeTicks(TreeSet<Float> ticks, Form form, FormProperties properties, String bonePath, IModel model)
    {
        String[] parts = splitBonePath(bonePath);

        if (parts == null)
        {
            return;
        }

        String formPath = parts[0];
        String boneName = parts[1];

        if (!(FormUtils.getForm(form, formPath) instanceof ModelForm modelForm))
        {
            return;
        }

        /* Target / pole override tracks directly targeting this bone. */
        collectChannelTicks(ticks, properties, TrackId.bone(formPath, boneName));
        collectChannelTicks(ticks, properties, TrackId.ikTarget(formPath, boneName));
        collectChannelTicks(ticks, properties, TrackId.poleTarget(formPath, boneName));

        /* If this bone belongs to an IK chain, also mark its target, pole and ik_controls keys. */
        for (BaseValue value : modelForm.bones.getAll())
        {
            if (!(value instanceof FormBone formBone) || !formBone.hasChain())
            {
                continue;
            }

            String tip = formBone.getId();
            boolean inChain = boneName.equals(tip)
                || (model != null && ModelIKRuntime.chainBones(model, tip, formBone.ikChainLength.get()).contains(boneName));

            if (!inChain)
            {
                continue;
            }

            String ikTarget = formBone.ikTarget.get();
            String poleTarget = formBone.ikPoleTarget.get();

            if (!ikTarget.isEmpty())
            {
                collectChannelTicks(ticks, properties, TrackId.bone(formPath, ikTarget));
                collectChannelTicks(ticks, properties, TrackId.ikTarget(formPath, ikTarget));
            }

            if (!poleTarget.isEmpty())
            {
                collectChannelTicks(ticks, properties, TrackId.bone(formPath, poleTarget));
                collectChannelTicks(ticks, properties, TrackId.poleTarget(formPath, poleTarget));
            }

            collectIKControlTicks(ticks, properties, formPath, tip);
        }
    }

    private static void collectChannelTicks(TreeSet<Float> ticks, FormProperties properties, TrackId id)
    {
        KeyframeChannel<?> channel = properties.get(id);

        if (channel != null)
        {
            collectTicks(ticks, channel);
        }
    }

    private static void collectIKControlTicks(TreeSet<Float> ticks, FormProperties properties, String formPath, String tip)
    {
        KeyframeChannel<?> channel = properties.get(TrackId.ikControls(formPath));

        if (channel == null)
        {
            return;
        }

        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            if (keyframe.getValue() instanceof IKControls controls && controls.controls.containsKey(tip))
            {
                ticks.add(keyframe.getTick());
            }
        }
    }

    /** Which property tracks put a keyframe dot on the path: the ones naming this target. */
    private static String trackMarker(FilmTarget target)
    {
        if (target.is(FilmTarget.Kind.ANCHOR))
        {
            return "anchor";
        }

        String bonePath = target.bone();

        return bonePath.contains(".") ? bonePath.substring(bonePath.lastIndexOf('.') + 1) : bonePath;
    }

    /** Pose the scratch entities at {@code tick} and read the target's world position (camera at origin). */
    private static boolean sampleTargetWorld(Map<String, IEntity> entities, AnchorResolver anchorResolver, Replay replay, StubEntity mainScratch, List<Replay> referenced, FilmTarget target, int tick, Vector3d out)
    {
        poseScratchAtTick(entities, anchorResolver, replay, mainScratch, referenced, tick);

        Matrix4f matrix = target.is(FilmTarget.Kind.ANCHOR)
            ? FilmMatrices.getGizmoAnchorCompositeMatrix(entities, mainScratch, replay, 0D, 0D, 0D, 0F)
            : FilmMatrices.getBoneCompositeMatrix(entities, mainScratch, replay, 0D, 0D, 0D, 0F, target.bone(), false);

        if (matrix == null)
        {
            return false;
        }

        matrix.getTranslation(TEMP);
        out.set(TEMP.x, TEMP.y, TEMP.z);

        if (!target.is(FilmTarget.Kind.ANCHOR))
        {
            applyTargetOverride(mainScratch.getForm(), target.bone(), out);
        }

        return true;
    }

    /**
     * When the sampled bone is an IK or pole controller currently driven by an anchor override track
     * ({@code ik_targets} / {@code pole_targets}), blend the sampled bone position towards the
     * override world position using the same fade weight as {@code ModelIKApplier}.
     */
    public static void applyTargetOverride(Form rootForm, String bonePath, Vector3d out)
    {
        if (rootForm == null || bonePath == null || out == null)
        {
            return;
        }

        String[] parts = splitBonePath(bonePath);

        if (parts == null)
        {
            return;
        }

        if (!(FormUtils.getForm(rootForm, parts[0]) instanceof ModelForm modelForm))
        {
            return;
        }

        String boneName = parts[1];
        Vector3f override = modelForm.ikTargetOverrides.get(boneName);

        if (override != null)
        {
            blendOverride(out, override, modelForm.ikTargetWeights.getOrDefault(boneName, 1F));
            return;
        }

        Vector3f poleOverride = modelForm.poleTargetOverrides.get(boneName);

        if (poleOverride != null)
        {
            blendOverride(out, poleOverride, modelForm.poleTargetWeights.getOrDefault(boneName, 1F));
        }
    }

    private static void blendOverride(Vector3d out, Vector3f target, float weight)
    {
        float w = Math.max(0F, Math.min(1F, weight));

        out.set(
            out.x + (target.x - out.x) * w,
            out.y + (target.y - out.y) * w,
            out.z + (target.z - out.z) * w
        );
    }

    /** Split a bone path ({@code "0/1/head"} or {@code "pose.bones.head"}) into {@code {formPath, boneName}}. */
    public static String[] splitBonePath(String bonePath)
    {
        if (bonePath == null || bonePath.isEmpty())
        {
            return null;
        }

        TrackId parsed = TrackId.parse(bonePath);
        String key = parsed != null && parsed.is(TrackKind.BONE) ? parsed.subjectPath() : bonePath;

        if (key.isEmpty())
        {
            return null;
        }

        int slash = key.lastIndexOf(FormUtils.PATH_SEPARATOR);

        if (slash < 0)
        {
            return new String[] {"", key};
        }

        return new String[] {key.substring(0, slash), key.substring(slash + 1)};
    }

    /** Collect other replays referenced by this replay's anchors or IK/pole target tracks (transitively up to depth 5). */
    public static List<Replay> collectReferencedReplays(Film film, Replay replay)
    {
        return film == null ? List.of() : collectReferencedReplays(film.replays.getList(), replay);
    }

    /** Collect other replays referenced by {@code replay} from the given replay list (transitively up to depth 5). */
    public static List<Replay> collectReferencedReplays(List<Replay> replays, Replay replay)
    {
        if (replays == null || replays.isEmpty() || replay == null)
        {
            return List.of();
        }

        Map<String, Replay> byId = new HashMap<>();

        for (Replay candidate : replays)
        {
            if (candidate.enabled.get())
            {
                byId.put(candidate.getId(), candidate);
            }
        }

        Set<String> visited = new HashSet<>();
        Set<String> ordered = new LinkedHashSet<>();

        visited.add(replay.getId());
        collectReferencedIds(replay, byId, visited, ordered, 0);

        if (ordered.isEmpty())
        {
            return List.of();
        }

        List<Replay> result = new ArrayList<>(ordered.size());

        for (String id : ordered)
        {
            Replay other = byId.get(id);

            if (other != null)
            {
                result.add(other);
            }
        }

        return result;
    }

    private static void collectReferencedIds(Replay replay, Map<String, Replay> byId, Set<String> visited, Set<String> ordered, int depth)
    {
        if (depth > 5)
        {
            return;
        }

        Set<String> direct = collectDirectReferencedIds(replay.form.get(), replay.properties);

        for (String refId : direct)
        {
            if (!visited.add(refId))
            {
                continue;
            }

            Replay other = byId.get(refId);

            if (other != null)
            {
                collectReferencedIds(other, byId, visited, ordered, depth + 1);
                ordered.add(refId);
            }
        }
    }

    /** Collect replay ids directly referenced by a form's anchor or IK/pole target tracks. */
    public static Set<String> collectDirectReferencedIds(Form form, FormProperties properties)
    {
        Set<String> direct = new LinkedHashSet<>();

        if (form != null)
        {
            addAnchorReplay(direct, form.anchor.get());
        }

        if (properties != null)
        {
            for (Map.Entry<TrackId, KeyframeChannel> entry : properties.tracks.entrySet())
            {
                TrackId id = entry.getKey();

                if (!id.is(TrackKind.IK_TARGET) && !id.is(TrackKind.POLE_TARGET) && !(id.is(TrackKind.PROPERTY) && "anchor".equals(id.subject())))
                {
                    continue;
                }

                for (Object raw : entry.getValue().getKeyframes())
                {
                    if (raw instanceof Keyframe<?> keyframe && keyframe.getValue() instanceof Anchor anchor)
                    {
                        addAnchorReplay(direct, anchor);
                    }
                }
            }
        }

        return direct;
    }

    private static void addAnchorReplay(Set<String> out, Anchor anchor)
    {
        if (anchor != null && anchor.replay != null && !anchor.replay.isEmpty() && !Anchor.NO_ATTACHMENT.equals(anchor.replay))
        {
            out.add(anchor.replay);
        }
    }

    /** Empty every action slot on the form tree (names that match no animation) so the animator applies none. */
    private static void disableActions(Form form)
    {
        if (form instanceof ModelForm model)
        {
            ActionsConfig actions = model.actions.get();

            for (String key : ACTION_KEYS)
            {
                actions.actions.put(key, new ActionConfig(""));
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child != null)
            {
                disableActions(child);
            }
        }
    }

    private static final class BoneTrajectory implements Trajectory
    {
        private final int base;
        private final int count;
        private final double[] points;
        private final float first;
        private final float last;
        private final TreeSet<Float> keyframeTicks;

        private BoneTrajectory(int base, int count, double[] points, float first, float last, TreeSet<Float> keyframeTicks)
        {
            this.base = base;
            this.count = count;
            this.points = points;
            this.first = first;
            this.last = last;
            this.keyframeTicks = keyframeTicks;
        }

        @Override
        public float first()
        {
            return this.first;
        }

        @Override
        public float last()
        {
            return this.last;
        }

        @Override
        public TreeSet<Float> keyframeTicks()
        {
            return this.keyframeTicks;
        }

        @Override
        public void worldAt(float tick, Vector3d out)
        {
            float local = tick - this.base;
            int i0 = (int) Math.floor(local);

            if (i0 < 0) i0 = 0;
            if (i0 > this.count - 1) i0 = this.count - 1;

            int i1 = Math.min(i0 + 1, this.count - 1);
            float frac = local - i0;

            if (frac < 0F) frac = 0F;
            if (frac > 1F) frac = 1F;

            int a = i0 * 3;
            int b = i1 * 3;

            out.set(
                this.points[a] + (this.points[b] - this.points[a]) * frac,
                this.points[a + 1] + (this.points[b + 1] - this.points[a + 1]) * frac,
                this.points[a + 2] + (this.points[b + 2] - this.points[a + 2]) * frac
            );
        }
    }

    private interface Trajectory
    {
        float first();

        float last();

        TreeSet<Float> keyframeTicks();

        /** Fill {@code out} with the WORLD position at {@code tick}. */
        void worldAt(float tick, Vector3d out);
    }

    /* Shared helpers */

    /** The full animation range over the replay and any replays referenced by its anchors or IK targets. */
    private static float[] range(Replay replay, List<Replay> referenced)
    {
        float first = Float.MAX_VALUE;
        float last = -Float.MAX_VALUE;

        float[] own = range(replay);

        if (own != null)
        {
            first = Math.min(first, own[0]);
            last = Math.max(last, own[1]);
        }

        for (Replay other : referenced)
        {
            float[] otherRange = range(other);

            if (otherRange != null)
            {
                first = Math.min(first, otherRange[0]);
                last = Math.max(last, otherRange[1]);
            }
        }

        return last < first ? null : new float[] {first, last};
    }

    /** The full animation range over the replay's position channels and every property channel. */
    private static float[] range(Replay replay)
    {
        float first = Float.MAX_VALUE;
        float last = -Float.MAX_VALUE;

        for (KeyframeChannel<?> channel : Arrays.asList(replay.keyframes.x, replay.keyframes.y, replay.keyframes.z, replay.keyframes.bodyYaw))
        {
            first = Math.min(first, firstTick(channel));
            last = Math.max(last, lastTick(channel));
        }

        for (KeyframeChannel<?> channel : replay.properties.tracks.values())
        {
            first = Math.min(first, firstTick(channel));
            last = Math.max(last, lastTick(channel));
        }

        return last < first ? null : new float[] {first, last};
    }

    private static float[] range(KeyframeChannel<?>... channels)
    {
        float first = Float.MAX_VALUE;
        float last = -Float.MAX_VALUE;

        for (KeyframeChannel<?> channel : channels)
        {
            first = Math.min(first, firstTick(channel));
            last = Math.max(last, lastTick(channel));
        }

        return last < first ? null : new float[] {first, last};
    }

    private static float firstTick(KeyframeChannel<?> channel)
    {
        return channel.isEmpty() ? Float.MAX_VALUE : channel.get(0).getTick();
    }

    private static float lastTick(KeyframeChannel<?> channel)
    {
        return channel.isEmpty() ? -Float.MAX_VALUE : (float) channel.getLength();
    }

    private static String trackedSignature(Replay replay, Set<String> trackedBones, List<Replay> referenced)
    {
        StringBuilder builder = new StringBuilder(replay.getId()).append("|TRACKED");

        for (String bone : trackedBones)
        {
            builder.append(',').append(bone);
        }

        appendReplaySignature(builder, replay);

        for (Replay other : referenced)
        {
            builder.append(">>").append(other.getId());
            appendReplaySignature(builder, other);
        }

        return builder.toString();
    }

    private static String signature(Replay replay, FilmTarget target, List<Replay> referenced)
    {
        /* The kind is part of the key, not just the bone path: a null path would make the anchor
         * and "no bone" hash alike and hand one the other's cached path. */
        StringBuilder builder = new StringBuilder(replay.getId())
            .append('|').append(target.kind())
            .append('|').append(target.bone());

        appendReplaySignature(builder, replay);

        for (Replay other : referenced)
        {
            builder.append(">>").append(other.getId());
            appendReplaySignature(builder, other);
        }

        return builder.toString();
    }

    private static void appendReplaySignature(StringBuilder builder, Replay replay)
    {
        Form form = replay.form.get();

        if (form != null)
        {
            builder.append("@v").append(form.getPoseVersion());
        }

        signature(builder, replay.keyframes.x);
        signature(builder, replay.keyframes.y);
        signature(builder, replay.keyframes.z);
        signature(builder, replay.keyframes.bodyYaw);

        for (KeyframeChannel<?> channel : replay.properties.tracks.values())
        {
            builder.append('#').append(channel.getId());
            signature(builder, channel);
        }
    }

    private static void signature(StringBuilder builder, KeyframeChannel<?> channel)
    {
        /* A content hash so the signature changes on value edits (re-posing a bone), not only on
         * add/remove/move — the path follows a gizmo drag without a per-frame resample of the
         * bone. Field mixing, not serialization: the old toData().toString() built the whole
         * data tree and a giant string for every channel every frame. */
        int hash = 1;

        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            hash = 31 * hash + keyframe.contentHash();
        }

        hash = 31 * hash + channel.getLoops().hashCode();
        builder.append(':').append(hash);
    }

    private static void collectTicks(TreeSet<Float> ticks, KeyframeChannel<?> channel)
    {
        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            ticks.add(keyframe.getTick());
        }
    }
}
