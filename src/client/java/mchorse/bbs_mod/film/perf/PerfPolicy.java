package mchorse.bbs_mod.film.perf;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.lod.LodEngine;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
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
    private static final Map<BaseFilmController, ControllerState> states = new WeakHashMap<>();

    /**
     * Subscribes the per-controller caches to the film lifecycle. Called once from the client
     * initializer.
     */
    public static void register()
    {
        FilmEvents.SHUTDOWN.register(PerfPolicy::onShutdown);
    }

    /**
     * Whether this replay's tick evaluation may be skipped this tick. A skip leaves the entity at
     * its last evaluated pose; the renderer keeps interpolating toward it.
     */
    public static boolean shouldSkipTick(BaseFilmController controller, Replay replay, IEntity entity, int replayTicks)
    {
        return skip(controller, replay, entity, replayTicks, false);
    }

    /**
     * Whether this replay may be left out of the per-frame property pass. Only the far/outside
     * frustum bucket counts here, so a throttled replay keeps its interpolated pose.
     */
    public static boolean shouldSkipFrame(BaseFilmController controller, Replay replay, IEntity entity, int replayTicks)
    {
        return skip(controller, replay, entity, replayTicks, true);
    }

    /**
     * Drops the cached state of a controller that is going away.
     */
    public static void onShutdown(BaseFilmController controller)
    {
        states.remove(controller);
    }

    private static boolean skip(BaseFilmController controller, Replay replay, IEntity entity, int replayTicks, boolean frame)
    {
        try
        {
            if (!enabled() || controller == null || controller.film == null || controller.exception >= 0)
            {
                return false;
            }

            if (controller.protectsFromEvaluationBudget(replay, entity))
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

            /* The live form is the clone the renderer draws and the one LodEngine culls, so the
             * identity lookup has to read it from the entity, not from the replay's template. */
            Form form = entity == null ? null : entity.getForm();
            double ex = entity == null ? camPos.x : entity.getX();
            double ey = entity == null ? camPos.y : entity.getY();
            double ez = entity == null ? camPos.z : entity.getZ();

            if (replay != null && replay.relative.get())
            {
                Vector3d origin = replay.getRelativeOrigin();

                if (origin != null)
                {
                    ex += origin.x;
                    ey += origin.y;
                    ez += origin.z;
                }
            }

            double dx = ex - camPos.x;
            double dy = ey - camPos.y;
            double dz = ez - camPos.z;
            double distSq = dx * dx + dy * dy + dz * dz;

            double throttleDist = BBSSettings.perfThrottleDistance.get();
            double skipDist = BBSSettings.perfSkipDistance.get();

            if (skipDist < throttleDist)
            {
                double temp = skipDist;

                skipDist = throttleDist;
                throttleDist = temp;
            }

            Map<String, Integer> actors = controller.getActors();
            boolean shellActor = replay != null && replay.actor.get() && actors != null && actors.containsKey(replay.getId());
            boolean anchoredByOther = replay != null && anchorTargets(controller).contains(replay.getId());
            boolean cameraLocked = form != null && form.anchor.get().hasTarget();

            PerfDecision.Inputs inputs = new PerfDecision.Inputs(
                distSq,
                form == null || !LodEngine.getCulledForms().contains(form),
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
            t.printStackTrace();

            return false;
        }
    }

    /**
     * Replay ids some other replay is anchored to: those actors have to keep evaluating, or the
     * anchored form resolves against a frozen pose. Rebuilt only when the scene changes, because
     * scanning every form's anchor per replay per tick would be quadratic.
     */
    private static Set<String> anchorTargets(BaseFilmController controller)
    {
        ControllerState state = states.computeIfAbsent(controller, (key) -> new ControllerState());
        List<Replay> replays = controller.film.replays.getList();

        if (state.film == controller.film && state.replayCount == replays.size())
        {
            return state.anchoredTargetIds;
        }

        state.anchoredTargetIds.clear();

        for (Replay replay : replays)
        {
            Form form = replay.form.get();

            if (form == null)
            {
                continue;
            }

            Anchor anchor = form.anchor.get();

            if (anchor != null && anchor.hasTarget() && anchor.replay != null && !anchor.replay.isEmpty())
            {
                state.anchoredTargetIds.add(anchor.replay);
            }
        }

        state.film = controller.film;
        state.replayCount = replays.size();

        return state.anchoredTargetIds;
    }

    private static boolean enabled()
    {
        return Boolean.TRUE.equals(BBSSettings.perfEnabled.get())
            && !BBSRendering.isIrisShadowPass()
            && !BBSModClient.isCapturingFrames();
    }

    private static class ControllerState
    {
        public final Set<String> anchoredTargetIds = new HashSet<>();

        public Film film;
        public int replayCount = -1;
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

    private PerfPolicy()
    {}
}
