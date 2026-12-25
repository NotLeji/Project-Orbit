package mchorse.bbs_mod.ui.film.controller;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.film.ProjectMatrices;
import mchorse.bbs_mod.film.ProjectTarget;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.settings.values.ui.ValueMotionPath;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The selected replay's (or selected bone's) world-space trajectory drawn into
 * the film viewport: a curve sampled over time with optional per-tick dots, a
 * marker on every keyframe and a highlight on the current frame — configured
 * through {@link ValueMotionPath}. Extra tracked bones draw their own paths next
 * to it, each in its own deterministic hue, without the per-tick dots.
 *
 * <p>The root path comes straight from the replay's position channels. Bone and
 * anchor paths are simulated tick by tick on a scratch entity (never touching the
 * on-screen model) into cached world-point lists, recomputed only when the
 * animation changes. All wanted bones are sampled together in one pass per tick.</p>
 *
 * <p>Drawn in the 3D pass (camera-relative, depth disabled): the curves are 1px
 * lines and the dots are camera-facing squares.</p>
 */
public class MotionPath
{
    private static final String ANCHOR_KEY = "\0anchor";

    private static final float[] PRIMARY = new float[3];
    private static final float[] DOT_COLOR = new float[3];
    private static final float[] SCRATCH = new float[3];

    private static final Vector3d POINT_A = new Vector3d();
    private static final Vector3d POINT_B = new Vector3d();
    private static final Vector3d CAMERA_POS = new Vector3d();

    private static final Vector3f TEMP = new Vector3f();
    private static final Vector3f RIGHT = new Vector3f();
    private static final Vector3f UP = new Vector3f();

    /* The animator's action slots (mirrors Animator#setup) — emptied on the scratch form so the
     * always-applied actions don't perturb the sampled bone path. */
    private static final String[] ACTION_KEYS = {
        "idle", "running", "sprinting", "crouching", "crouching_idle", "dying", "falling",
        "swimming", "swimming_idle", "riding", "riding_idle", "flying", "flying_idle",
        "swipe", "jump", "jump_alt", "hurt", "land", "shoot", "consume", "base_pre", "base_post"
    };

    /* Bone path cache (one editor at a time). */
    private static String boneCacheSignature;
    private static Map<String, BoneTrajectory> boneCache;

    /* A scratch entity reused across recomputes (re-posed per tick), so a recompute — which
     * happens every frame while a bone is being dragged — does not pay a deep form copy each
     * time; it is only rebuilt when the form itself changes. */
    private static Form scratchForm;
    private static StubEntity scratchEntity;


    public static void render(WorldRenderContext context, ValueMotionPath config, UIProjectController controller, Character replay, ProjectTarget target, List<String> trackedBones, float currentTick)
    {
        if (replay == null || replay.relative.get())
        {
            return;
        }

        boolean trackAnchor = target != null && target.is(ProjectTarget.Kind.ANCHOR);
        String mainBone = target != null && target.is(ProjectTarget.Kind.BONE) ? target.bone() : null;
        List<String> paths = new ArrayList<>();

        if (mainBone != null && !mainBone.isEmpty())
        {
            paths.add(mainBone);
        }

        if (trackedBones != null)
        {
            for (String bone : trackedBones)
            {
                if (bone != null && !bone.isEmpty() && !paths.contains(bone))
                {
                    paths.add(bone);
                }
            }
        }

        Map<String, BoneTrajectory> sampled = (paths.isEmpty() && !trackAnchor)
            ? Collections.emptyMap()
            : sampledTrajectories(controller, replay, trackAnchor, paths);

        Trajectory main = trackAnchor
            ? sampled.get(ANCHOR_KEY)
            : (mainBone == null ? null : sampled.get(mainBone));

        if (main == null)
        {
            main = rootTrajectory(replay);
        }

        Map<String, Trajectory> extras = new LinkedHashMap<>();

        if (trackedBones != null)
        {
            for (String bone : trackedBones)
            {
                BoneTrajectory trajectory = sampled.get(bone);

                if (trajectory != null && !bone.equals(mainBone))
                {
                    extras.put(bone, trajectory);
                }
            }
        }

        if (main == null && extras.isEmpty())
        {
            return;
        }

        draw(context, config, main, extras, currentTick);
    }


    /* Drawing */

    private static void draw(WorldRenderContext context, ValueMotionPath config, Trajectory main, Map<String, Trajectory> extras, float currentTick)
    {
        Camera camera = context.camera();
        MatrixStack stack = context.matrixStack();

        CAMERA_POS.set(camera.getPos().x, camera.getPos().y, camera.getPos().z);

        Matrix4f matrix = stack.peek().getPositionMatrix();

        RIGHT.set(matrix.m00(), matrix.m10(), matrix.m20()).normalize();
        UP.set(matrix.m01(), matrix.m11(), matrix.m21()).normalize();

        unpack(BBSSettings.primaryColor.get(), PRIMARY);

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();

        BufferBuilder lineBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);

        if (main != null)
        {
            lines(lineBuilder, matrix, CAMERA_POS, config, main, currentTick, PRIMARY);
        }

        for (Map.Entry<String, Trajectory> entry : extras.entrySet())
        {
            lines(lineBuilder, matrix, CAMERA_POS, config, entry.getValue(), currentTick, hue(entry.getKey()));
        }

        flush(lineBuilder);

        BufferBuilder dotBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        if (main != null)
        {
            markers(dotBuilder, matrix, CAMERA_POS, config, main, currentTick, PRIMARY, true);
        }

        for (Map.Entry<String, Trajectory> entry : extras.entrySet())
        {
            markers(dotBuilder, matrix, CAMERA_POS, config, entry.getValue(), currentTick, hue(entry.getKey()), false);
        }

        flush(dotBuilder);

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }


    private static void flush(BufferBuilder builder)
    {
        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    /**
     * The drawn part of a trajectory: all of it, or the window around the current frame
     * when that is on. Null when the window misses the trajectory.
     */
    private static float[] window(ValueMotionPath config, Trajectory trajectory, float currentTick)
    {
        float first = trajectory.first();
        float last = trajectory.last();

        if (config.aroundCurrent.get())
        {
            first = Math.max(first, currentTick - config.before.get());
            last = Math.min(last, currentTick + config.after.get());
        }

        return first > last ? null : new float[] {first, last};
    }


    /** The interpolated curve as 1px lines, sampled every tick, the exact endpoints kept. */
    private static void lines(BufferBuilder builder, Matrix4f matrix, Vector3d camera, ValueMotionPath config, Trajectory trajectory, float currentTick, float[] color)
    {
        float[] range = window(config, trajectory, currentTick);

        if (range == null)
        {
            return;
        }

        point(trajectory, range[0], camera);
        POINT_A.set(POINT_B);

        for (float tick = range[0]; tick < range[1]; )
        {
            tick = Math.min(tick + 1F, range[1]);

            point(trajectory, tick, camera);
            builder.vertex(matrix, (float) POINT_A.x, (float) POINT_A.y, (float) POINT_A.z).color(color[0], color[1], color[2], 1F);
            builder.vertex(matrix, (float) POINT_B.x, (float) POINT_B.y, (float) POINT_B.z).color(color[0], color[1], color[2], 1F);
            POINT_A.set(POINT_B);
        }
    }


    /** Frame dots (the spacing shows speed) when {@code frames}, keyframe markers and the current frame. */
    private static void markers(BufferBuilder builder, Matrix4f matrix, Vector3d camera, ValueMotionPath config, Trajectory trajectory, float currentTick, float[] color, boolean frames)
    {
        float[] range = window(config, trajectory, currentTick);

        if (range == null)
        {
            return;
        }

        float first = range[0];
        float last = range[1];

        if (frames && config.frames.get())
        {
            brighten(color, DOT_COLOR);

            for (float tick = first; ; tick = Math.min(tick + 1F, last))
            {
                point(trajectory, tick, camera);
                dot(builder, matrix, POINT_B, config.frameSize.get(), DOT_COLOR);

                if (tick >= last)
                {
                    break;
                }
            }
        }

        if (config.keyframes.get())
        {
            unpack(config.keyframeColor.get(), SCRATCH);

            for (float tick : trajectory.keyframeTicks())
            {
                if (tick >= first && tick <= last)
                {
                    point(trajectory, tick, camera);
                    dot(builder, matrix, POINT_B, config.keyframeSize.get(), SCRATCH);
                }
            }
        }

        if (config.current.get() && currentTick >= first && currentTick <= last)
        {
            unpack(config.currentColor.get(), SCRATCH);
            point(trajectory, currentTick, camera);
            dot(builder, matrix, POINT_B, config.currentSize.get(), SCRATCH);
        }
    }


    /** Camera-relative position at {@code tick}, written into {@link #POINT_B}. */
    private static void point(Trajectory trajectory, float tick, Vector3d camera)
    {
        trajectory.worldAt(tick, POINT_B);
        POINT_B.sub(camera);
    }


    /** A stable hue per tracked bone, so its path keeps its colour across frames and sessions. */
    private static float[] hue(String bonePath)
    {
        float[] color = new float[3];

        unpack(Colors.HSVtoRGB(Math.floorMod(bonePath.hashCode(), 360) / 360F, 1F, 1F).getRGBColor(), color);

        return color;
    }


    /** Lighten a colour towards white, so the per-frame dots read against the line they sit on. */
    private static float[] brighten(float[] src, float[] out)
    {
        out[0] = src[0] + (1F - src[0]) * 0.45F;
        out[1] = src[1] + (1F - src[1]) * 0.45F;
        out[2] = src[2] + (1F - src[2]) * 0.45F;

        return out;
    }


    /** A square around the camera-relative {@code point}, spanned by the camera's right and up axes. */
    private static void dot(BufferBuilder builder, Matrix4f matrix, Vector3d point, float radius, float[] color)
    {
        float half = radius * BBSSettings.getScreenSizeScale((float) point.length());
        float x = (float) point.x;
        float y = (float) point.y;
        float z = (float) point.z;
        float rx = RIGHT.x * half;
        float ry = RIGHT.y * half;
        float rz = RIGHT.z * half;
        float ux = UP.x * half;
        float uy = UP.y * half;
        float uz = UP.z * half;

        vertex(builder, matrix, x - rx - ux, y - ry - uy, z - rz - uz, color);
        vertex(builder, matrix, x + rx - ux, y + ry - uy, z + rz - uz, color);
        vertex(builder, matrix, x + rx + ux, y + ry + uy, z + rz + uz, color);

        vertex(builder, matrix, x - rx - ux, y - ry - uy, z - rz - uz, color);
        vertex(builder, matrix, x + rx + ux, y + ry + uy, z + rz + uz, color);
        vertex(builder, matrix, x - rx + ux, y - ry + uy, z - rz + uz, color);
    }


    private static void vertex(BufferBuilder builder, Matrix4f matrix, float x, float y, float z, float[] color)
    {
        builder.vertex(matrix, x, y, z).color(color[0], color[1], color[2], 1F);
    }


    private static void unpack(int color, float[] out)
    {
        out[0] = Colors.getR(color);
        out[1] = Colors.getG(color);
        out[2] = Colors.getB(color);
    }


    /* Root trajectory: straight from the position channels (cheap). */

    private static Trajectory rootTrajectory(Character replay)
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


    /* Bone & anchor trajectories: simulated per tick on a scratch entity, cached. */

    private static Map<String, BoneTrajectory> sampledTrajectories(UIProjectController controller, Character replay, boolean trackAnchor, List<String> bonePaths)
    {
        World world = MinecraftClient.getInstance().world;
        Form form = replay.form.get();

        if (!ensureScratch(world, form))
        {
            return Collections.emptyMap();
        }

        Map<String, IEntity> entities = controller.getEntities();
        String signature = signature(replay, trackAnchor, bonePaths);

        if (boneCache == null || !signature.equals(boneCacheSignature))
        {
            boneCache = computeSampledTrajectories(entities, replay, trackAnchor, bonePaths);
            boneCacheSignature = signature;
        }

        return boneCache;
    }


    /**
     * Rebuild the scratch entity when the form changes. Its actions (the always-applied
     * idle/walk animations) are disabled: the renderer's animator switches and rewinds them per
     * tick from the entity's movement, which made the sampled bone path jitter. The path is meant
     * to show the authored motion (keyframes + IK), so the procedural overlay is dropped.
     */
    private static boolean ensureScratch(World world, Form form)
    {
        if (world == null || form == null)
        {
            return false;
        }

        if (scratchEntity == null || scratchForm != form)
        {
            Form copy = FormUtils.copy(form);

            if (copy == null)
            {
                scratchEntity = null;
                scratchForm = null;

                return false;
            }

            disableActions(copy);

            scratchEntity = new StubEntity(world);
            scratchEntity.setForm(copy);
            scratchForm = form;
        }

        return true;
    }


    /**
     * Sample every requested bone (and optional anchor) in one pass: the scratch entity is posed
     * and its matrices collected once per tick, then each bone's origin is read off the same cache.
     * A bone that has no matrix (not in this form tree) gets no path.
     */
    private static Map<String, BoneTrajectory> computeSampledTrajectories(Map<String, IEntity> entities, Character replay, boolean trackAnchor, List<String> bonePaths)
    {
        float[] range = range(replay);

        if (range == null)
        {
            return Collections.emptyMap();
        }

        int base = (int) Math.floor(range[0]);
        int end = (int) Math.ceil(range[1]);
        int count = end - base + 1;

        Map<String, double[]> points = new HashMap<>();

        if (trackAnchor)
        {
            points.put(ANCHOR_KEY, new double[count * 3]);
        }

        for (String bonePath : bonePaths)
        {
            points.put(bonePath, new double[count * 3]);
        }

        StubEntity entity = scratchEntity;

        try
        {
            for (int i = 0; i < count; i++)
            {
                int tick = base + i;

                replay.keyframes.apply(tick, entity);
                entity.update();
                entity.getForm().update(entity);
                replay.properties.applyProperties(entity.getForm(), tick);

                RenderFrame.invalidate();

                ProjectMatrices.BoneFrame frame = ProjectMatrices.sampleBoneFrame(entities, entity, replay, 0D, 0D, 0D, 0F);

                if (frame == null)
                {
                    return Collections.emptyMap();
                }

                if (trackAnchor)
                {
                    double[] anchorPts = points.get(ANCHOR_KEY);

                    if (anchorPts != null)
                    {
                        frame.entityMatrix().getTranslation(TEMP);
                        anchorPts[i * 3] = TEMP.x;
                        anchorPts[i * 3 + 1] = TEMP.y;
                        anchorPts[i * 3 + 2] = TEMP.z;
                    }
                }

                for (String bonePath : bonePaths)
                {
                    double[] array = points.get(bonePath);

                    if (array == null)
                    {
                        continue;
                    }

                    MatrixCacheEntry entry = frame.bones().get(ProjectMatrices.resolveBoneKey(bonePath));
                    Matrix4f origin = entry == null ? null : entry.origin();

                    if (origin == null)
                    {
                        points.remove(bonePath);

                        continue;
                    }

                    frame.entityMatrix().transformPosition(origin.getTranslation(TEMP));
                    array[i * 3] = TEMP.x;
                    array[i * 3 + 1] = TEMP.y;
                    array[i * 3 + 2] = TEMP.z;
                }
            }
        }
        finally
        {
            RenderFrame.invalidate();
        }

        Map<String, BoneTrajectory> trajectories = new HashMap<>();

        for (Map.Entry<String, double[]> entry : points.entrySet())
        {
            TreeSet<Float> ticks = keyframeTicks(replay, entry.getKey());

            trajectories.put(entry.getKey(), new BoneTrajectory(base, count, entry.getValue(), range[0], range[1], ticks));
        }

        return trajectories;
    }


    /** Property track keyframe ticks that belong to this target (anchor or bone). */
    private static TreeSet<Float> keyframeTicks(Character replay, String key)
    {
        TreeSet<Float> ticks = new TreeSet<>();
        String marker = trackMarker(key);

        for (KeyframeChannel<?> channel : replay.properties.tracks.values())
        {
            if (channel.getId() != null && channel.getId().contains(marker))
            {
                collectTicks(ticks, channel);
            }
        }

        return ticks;
    }


    private static String trackMarker(String key)
    {
        if (ANCHOR_KEY.equals(key))
        {
            return "anchor";
        }

        int slash = key.lastIndexOf('/');
        int dot = key.lastIndexOf('.');
        int sep = Math.max(slash, dot);

        return sep >= 0 ? key.substring(sep + 1) : key;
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


    /* Shared helpers */

    /** The full animation range over the replay's position channels and every property channel. */
    private static float[] range(Character replay)
    {
        float first = Float.MAX_VALUE;
        float last = -Float.MAX_VALUE;

        for (KeyframeChannel<?> channel : Arrays.asList(replay.keyframes.x, replay.keyframes.y, replay.keyframes.z))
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


    private static String signature(Character replay, boolean trackAnchor, List<String> bonePaths)
    {
        StringBuilder builder = new StringBuilder(replay.getId())
            .append('|').append(trackAnchor ? 'A' : 'B');

        for (String bone : bonePaths)
        {
            builder.append('|').append(bone);
        }

        signature(builder, replay.keyframes.x);
        signature(builder, replay.keyframes.y);
        signature(builder, replay.keyframes.z);

        for (KeyframeChannel<?> channel : replay.properties.tracks.values())
        {
            builder.append('#').append(channel.getId());
            signature(builder, channel);
        }

        return builder.toString();
    }


    private static void signature(StringBuilder builder, KeyframeChannel<?> channel)
    {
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


    private record RootTrajectory(Character replay, float first, float last, TreeSet<Float> keyframeTicks) implements Trajectory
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

            if (i0 < 0)
            {
                i0 = 0;
            }

            if (i0 > this.count - 1)
            {
                i0 = this.count - 1;
            }

            int i1 = Math.min(i0 + 1, this.count - 1);
            float frac = local - i0;

            if (frac < 0F)
            {
                frac = 0F;
            }

            if (frac > 1F)
            {
                frac = 1F;
            }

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
}
