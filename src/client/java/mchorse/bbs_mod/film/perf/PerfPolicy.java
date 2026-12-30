package mchorse.bbs_mod.film.perf;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.client.events.ProjectEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.lod.LodEngine;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3d;

import java.util.HashSet;
import java.util.WeakHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * State bridge connecting BBS film controllers and entities to the pure {@link PerfDecision}
 * evaluation budget.
 *
 * <p>Every entry point fails open: a throw at any point means the caller must simply run the
 * replay normally, because a stutter is bad but a replay that stops moving is worse.</p>
 */
public final class PerfPolicy
{
    private static final Map<BaseProjectController, ControllerState> states = new WeakHashMap<>();
    private static final TrackId VISIBLE_TRACK_ID = TrackId.property("", "visible");

    /**
     * Subscribes the per-controller caches to the film lifecycle. Called once from the client
     * initializer.
     */
    public static void register()
    {
        ProjectEvents.SHUTDOWN.register(PerfPolicy::onShutdown);
    }

    /**
     * Whether this replay's tick evaluation may be skipped this tick. A skip leaves the entity at
     * its last evaluated pose; the renderer keeps interpolating toward it.
     */
    public static boolean shouldSkipTick(BaseProjectController controller, Character replay, IEntity entity, int replayTicks)
    {
        return skip(controller, replay, entity, replayTicks, false);
    }

    /**
     * Whether this replay may be left out of the per-frame property pass. Only the far/outside
     * frustum bucket counts here, so a throttled replay keeps its interpolated pose.
     */
    public static boolean shouldSkipFrame(BaseProjectController controller, Character replay, IEntity entity, int replayTicks)
    {
        return skip(controller, replay, entity, replayTicks, true);
    }

    /**
     * Drops the cached state of a controller that is going away.
     */
    public static void onShutdown(BaseProjectController controller)
    {
        states.remove(controller);
    }

    /**
     * Evaluates whether {@code form} is hidden at {@code tick}. When a root {@code visible}
     * property track is present and non-empty, its value at {@code tick} wins over the static
     * checkbox so a keyframed {@code false -> true} transition always wakes the character up.
     */
    public static boolean isFormHiddenAtTick(Character replay, Form form, float tick)
    {
        if (replay != null)
        {
            KeyframeChannel visibleTrack = replay.properties.get(VISIBLE_TRACK_ID);

            if (visibleTrack != null && !visibleTrack.isEmpty())
            {
                Object value = visibleTrack.interpolate(tick);

                if (value instanceof Boolean visible)
                {
                    return !visible;
                }
            }
        }

        return form != null && Boolean.FALSE.equals(form.visible.getOriginalValue());
    }


    private static boolean skip(BaseProjectController controller, Character replay, IEntity entity, int replayTicks, boolean frame)
    {
        try
        {
            if (BBSModClient.isCapturingFrames() || McpVisionRenderer.isRendering() || controller == null || controller.film == null || controller.exception >= 0)
            {
                return false;
            }

            boolean characterCapActive = LodEngine.isBudgetActive();
            boolean checkProcessCpu = characterCapActive && replay != null && !replay.processCpu.get();

            if (!checkProcessCpu && !enabled())
            {
                return false;
            }

            /* The live form is the clone the renderer draws and the one LodEngine culls, so the
             * identity lookup has to read it from the entity, not from the replay's template. */
            Form form = entity == null ? null : entity.getForm();
            boolean lodCulled = false;
            boolean hidden = false;

            if (checkProcessCpu)
            {
                lodCulled = LodEngine.isCulledForCpu(controller, form);
                hidden = isFormHiddenAtTick(replay, form, replayTicks);

                if (!enabled() && !lodCulled && !hidden)
                {
                    return false;
                }
            }

            Map<String, Integer> actors = controller.getActors();
            boolean shellActor = replay != null && (replay.fp.get() || (replay.actor.get() && actors != null && actors.containsKey(replay.getId())));
            boolean anchoredByOther = replay != null && anchorTargets(controller).contains(replay.getId());
            boolean cameraLocked = form != null && form.anchor.get().hasTarget();
            boolean protectedActor = controller.protectsFromEvaluationBudget(replay, entity)
                || shellActor
                || anchoredByOther
                || cameraLocked;

            /* Per-character Process CPU opt-out applies while Character Cap is active, even when global perfEnabled is off. */
            if (checkProcessCpu && PerfDecision.shouldSkipInactive(characterCapActive, false, hidden, lodCulled, protectedActor))
            {
                return true;
            }

            if (!enabled() || protectedActor)
            {
                return false;
            }

            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null)
            {
                return false;
            }

            Camera camera = mc.gameRenderer.getCamera();
            Vec3d camPos = camera.getPos();
            Vector3d pos = resolveWorldPosition(replay, entity, replayTicks, new Vector3d());
            double ex = entity == null && replay == null ? camPos.x : pos.x;
            double ey = entity == null && replay == null ? camPos.y : pos.y;
            double ez = entity == null && replay == null ? camPos.z : pos.z;

            double distSq = minDistanceSq(
                ex, ey, ez,
                camPos.x, camPos.y, camPos.z,
                BBSRendering.isDualPreviewActive(),
                BBSRendering.getPreviewCameraPosition(0), BBSRendering.isPreviewCameraValid(0),
                BBSRendering.getPreviewCameraPosition(1), BBSRendering.isPreviewCameraValid(1)
            );

            double throttleDist = BBSSettings.perfThrottleDistance.get();
            double skipDist = BBSSettings.perfSkipDistance.get();

            if (skipDist < throttleDist)
            {
                double temp = skipDist;

                skipDist = throttleDist;
                throttleDist = temp;
            }

            PerfDecision.Inputs inputs = new PerfDecision.Inputs(
                distSq,
                true,
                shellActor,
                anchoredByOther,
                cameraLocked,
                false,
                replayTicks,
                BBSSettings.perfThrottleTicks.get(),
                throttleDist * throttleDist,
                skipDist * skipDist
            );

            PerfDecision.Verdict verdict = frame ? PerfDecision.evaluateFrame(inputs) : PerfDecision.evaluate(inputs);

            return verdict == PerfDecision.Verdict.SKIP;
        }
        catch (Throwable t)
        {
            BBSLog.warnOnce("perf:skip:" + t.getClass().getSimpleName(), "PERF", "SKIP_EVAL_FAIL", "err", t.getClass().getSimpleName(), "errMsg", t.getMessage());

            return false;
        }
    }


    /**
     * Squared distance to the nearest valid camera: in Dual Preview an actor close to either pane
     * must keep evaluating instead of being frozen because the alternating other pane sits far away.
     */
    public static double minDistanceSq(
        double ex, double ey, double ez,
        double fallbackX, double fallbackY, double fallbackZ,
        boolean dualActive,
        Vector3d slot0, boolean valid0,
        Vector3d slot1, boolean valid1
    )
    {
        if (!dualActive)
        {
            double dx = ex - fallbackX;
            double dy = ey - fallbackY;
            double dz = ez - fallbackZ;

            return dx * dx + dy * dy + dz * dz;
        }

        double best = Double.POSITIVE_INFINITY;

        if (valid0 && slot0 != null)
        {
            double dx = ex - slot0.x;
            double dy = ey - slot0.y;
            double dz = ez - slot0.z;

            best = Math.min(best, dx * dx + dy * dy + dz * dz);
        }

        if (valid1 && slot1 != null)
        {
            double dx = ex - slot1.x;
            double dy = ey - slot1.y;
            double dz = ez - slot1.z;

            best = Math.min(best, dx * dx + dy * dy + dz * dz);
        }

        if (best == Double.POSITIVE_INFINITY)
        {
            double dx = ex - fallbackX;
            double dy = ey - fallbackY;
            double dz = ez - fallbackZ;

            return dx * dx + dy * dy + dz * dz;
        }

        return best;
    }

    /**
     * Replay ids some other replay is anchored to: those actors have to keep evaluating, or the
     * anchored form resolves against a frozen pose. Rebuilt only when the scene changes, because
     * scanning every form's anchor per replay per tick would be quadratic.
     */
    private static Set<String> anchorTargets(BaseProjectController controller)
    {
        ControllerState state = states.computeIfAbsent(controller, (key) -> new ControllerState());
        List<Character> replays = controller.film.replays.getList();
        int tick = controller.getTick();
        long epoch = RenderFrame.getEpoch();

        if (state.film == controller.film
            && state.replayCount == replays.size()
            && state.lastTick == tick
            && state.lastEpoch == epoch)
        {
            return state.anchoredTargetIds;
        }

        Set<String> ids = new HashSet<>();

        for (Character replay : replays)
        {
            Form form = replay.form.get();

            if (form == null)
            {
                continue;
            }

            Anchor anchor = form.anchor.get();

            if (anchor != null && anchor.hasTarget() && anchor.replay != null && !anchor.replay.isEmpty())
            {
                ids.add(anchor.replay);
            }
        }

        state.anchoredTargetIds.clear();
        state.anchoredTargetIds.addAll(ids);
        state.film = controller.film;
        state.replayCount = replays.size();
        state.lastTick = tick;
        state.lastEpoch = epoch;

        return state.anchoredTargetIds;
    }

    private static boolean enabled()
    {
        return Boolean.TRUE.equals(BBSSettings.perfEnabled.get())
            && !BBSModClient.isCapturingFrames();
    }

    private static class ControllerState
    {
        public final Set<String> anchoredTargetIds = new HashSet<>();

        public Project film;
        public int replayCount = -1;
        public int lastTick = Integer.MIN_VALUE;
        public long lastEpoch = Long.MIN_VALUE;
    }


    /**
     * Freezes a replay at its last evaluated pose for a skipped tick. The renderer interpolates
     * from the previous values, so leaving them stale would make an actor snap back and re-lerp
     * until its next evaluation instead of standing still.
     */
    public static void holdPose(IEntity entity)
    {
        entity.setPrevX(entity.getX());
        entity.setPrevY(entity.getY());
        entity.setPrevZ(entity.getZ());
        entity.setPrevYaw(entity.getYaw());
        entity.setPrevHeadYaw(entity.getHeadYaw());
        entity.setPrevPitch(entity.getPitch());
        entity.setPrevBodyYaw(entity.getBodyYaw());
    }

    /**
     * Resolves a replay's target world position at {@code replayTicks} from its position keyframes
     * and form transform offsets, falling back to entity coordinates when channels are empty.
     */
    public static Vector3d resolveWorldPosition(Character replay, IEntity entity, int replayTicks, Vector3d out)
    {
        if (replay == null)
        {
            return resolveWorldPosition(null, false, null, entity, replayTicks, out);
        }

        boolean relative = replay.relative.get();
        Vector3d origin = relative ? replay.getRelativeOrigin() : null;

        resolveWorldPosition(replay.keyframes, relative, origin, entity, replayTicks, out);

        Form form = entity != null ? entity.getForm() : replay.form.get();

        addFormTransformOffset(form, entity, out);

        return out;
    }


    public static Vector3d resolveWorldPosition(CharacterKeyframes keyframes, boolean relative, Vector3d origin, IEntity entity, int replayTicks, Vector3d out)
    {
        double x = entity == null ? 0D : entity.getX();
        double y = entity == null ? 0D : entity.getY();
        double z = entity == null ? 0D : entity.getZ();

        if (keyframes != null)
        {
            if (!keyframes.x.isEmpty())
            {
                x = keyframes.x.interpolate(replayTicks);
            }

            if (!keyframes.y.isEmpty())
            {
                y = keyframes.y.interpolate(replayTicks);
            }

            if (!keyframes.z.isEmpty())
            {
                z = keyframes.z.interpolate(replayTicks);
            }
        }

        return Character.applyRelativeOrigin(relative, origin, out.set(x, y, z));
    }


    public static void addFormTransformOffset(Form form, IEntity entity, Vector3d out)
    {
        if (form == null)
        {
            return;
        }

        double lx = form.transform.get().translate.x + form.transformOverlay.get().translate.x;
        double ly = form.transform.get().translate.y + form.transformOverlay.get().translate.y;
        double lz = form.transform.get().translate.z + form.transformOverlay.get().translate.z;

        for (ValueTransform extra : form.additionalTransforms)
        {
            Transform t = extra.get();

            if (t != null)
            {
                lx += t.translate.x;
                ly += t.translate.y;
                lz += t.translate.z;
            }
        }

        if (lx == 0D && ly == 0D && lz == 0D)
        {
            return;
        }

        float bodyYaw = entity == null ? 0F : entity.getBodyYaw();
        double rad = Math.toRadians(-bodyYaw);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        out.x += lx * cos + lz * sin;
        out.y += ly;
        out.z += -lx * sin + lz * cos;
    }


    private PerfPolicy()
    {}
}
