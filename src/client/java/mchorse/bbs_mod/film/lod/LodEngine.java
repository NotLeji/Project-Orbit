package mchorse.bbs_mod.film.lod;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.client.events.ProjectEvents;
import mchorse.bbs_mod.api.client.events.FormRenderEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.perf.PerfPolicy;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.ui.film.DualPreviewLayout;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.WeakHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Caps how many of a scene's forms get drawn per frame with focus-distance support.
 *
 * <p>Ranks actors by camera look-direction (frustum weighting) so that actors in the camera's
 * field of view are prioritized over actors behind the camera, eliminating ghost renders and
 * missing replays. Re-ranking is skipped while the camera is completely stationary, with a
 * sensitive deadband for smooth, responsive movement. The model of a selected replay obeys LOD
 * and focus culling rules, while its transform gizmo remains visible in the editor.</p>
 */
public class LodEngine
{
    /* Forms whose visible runtime value was set to false this frame, restored on the next clear. */
    private static final Set<Form> touched = Collections.newSetFromMap(new IdentityHashMap<>());

    /* Union of every live controller's culled forms. The render hook has no controller, so it reads this. */
    private static final Set<Form> culled = Collections.newSetFromMap(new IdentityHashMap<>());

    /* Per-controller ranking state. A single shared state thrashes when two controllers render one frame. */
    /* ponytail: identity semantics without a leak - the editor replaces its controller without
     * shutting the old one down, so a strong map would pin every replaced controller. */
    private static final Map<BaseProjectController, ControllerState> states = new WeakHashMap<>();

    private static boolean budgetValid = false;
    private static int activeSlot = 0;

    /* Movement deadband: ~0.1 blocks. */
    private static final double MOVE_THRESHOLD_SQ = 0.01D;

    /* Rotation deadband: 0.5 degrees. */
    private static final float ROTATION_THRESHOLD = 0.5F;

    /**
     * Subscribes the engine to the film and form rendering lifecycles. Called once from the
     * client initializer.
     */
    public static void register()
    {
        FormRenderEvents.BEFORE.register(LodEngine::before);
        ProjectEvents.CREATED.register(LodEngine::onCreated);
        ProjectEvents.TICK_AFTER.register(LodEngine::onTickAfter);
        ProjectEvents.SHUTDOWN.register(LodEngine::onShutdown);
    }

    /**
     * Intercepts form rendering: if this form was ranked as culled for the current frame,
     * sets its visible runtime value to false so its model, shadow and name tag are skipped.
     *
     * <p>The editor gizmo does not check {@code form.visible}, so the transform gizmo remains
     * visible on selected replays even when the model is culled.</p>
     */
    private static void before(Form form, FormRenderingContext context)
    {
        if (context.ui || context.isPicking() || BBSRendering.isIrisShadowPass() || !budgetValid || !enabled() || !form.visible.get())
        {
            return;
        }

        if (culled.contains(form))
        {
            form.visible.setRuntimeValue(Boolean.FALSE);
            touched.add(form);
        }
    }

    /**
     * Read-only view of the forms culled for the current frame, for the performance policy.
     */
    public static Set<Form> getCulledForms()
    {
        return culled;
    }

    /**
     * Seeds the budget the moment a film's scene is built, before the first tick and the first
     * frame; otherwise world playback draws everything once before ranking exists.
     */
    private static void onCreated(BaseProjectController controller)
    {
        rankFromGameCamera(controller, true);
    }

    /**
     * Re-ranks every tick from the live game camera in single-pane playback; dual preview ranks
     * per slot right before each pane renders so panes never overwrite each other's phase.
     */
    private static void onTickAfter(BaseProjectController controller, int ticks)
    {
        if (BBSRendering.isDualPreviewActive())
        {
            return;
        }

        rankFromGameCamera(controller, false);
    }

    /**
     * Ranks this controller's forms for the active render camera immediately before its replay draw
     * loop runs, avoiding 1-frame phase lag across alternating Dual Preview panes.
     */
    public static void prepareFrame(BaseProjectController controller, WorldRenderContext context)
    {
        if (BBSRendering.isIrisShadowPass() || controller == null || context == null || context.camera() == null)
        {
            return;
        }

        Camera camera = context.camera();
        Vec3d camPos = camera.getPos();

        prepareFrameForSlot(controller, BBSRendering.getActivePreviewSlot(), camPos.x, camPos.y, camPos.z, camera.getYaw(), camera.getPitch());
    }


    public static void prepareFrameForSlot(BaseProjectController controller, int slot, double camX, double camY, double camZ, float yaw, float pitch)
    {
        clearOverrides();

        if (!refreshBudget())
        {
            return;
        }

        rank(controller, DualPreviewLayout.clampSlot(slot), camX, camY, camZ, yaw, pitch, false);
    }


    public static void finishFrame()
    {
        clearOverrides();
    }


    private static void rankFromGameCamera(BaseProjectController controller, boolean force)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null)
        {
            return;
        }

        if (!refreshBudget())
        {
            return;
        }

        Camera camera = mc.gameRenderer.getCamera();
        Vec3d camPos = camera.getPos();

        rank(controller, BBSRendering.getActivePreviewSlot(), camPos.x, camPos.y, camPos.z, camera.getYaw(), camera.getPitch(), force);
    }

    private static boolean refreshBudget()
    {
        boolean lodEnabled = enabled();
        int limit = BBSSettings.lodRenderLimit.get();

        budgetValid = lodEnabled && limit > 0;

        if (!budgetValid && !states.isEmpty())
        {
            states.clear();
            rebuildUnions();
        }

        return budgetValid;
    }

    private static void rank(BaseProjectController controller, int slotIndex, double camX, double camY, double camZ, float yaw, float pitch, boolean force)
    {
        boolean lodEnabled = enabled();
        int limit = BBSSettings.lodRenderLimit.get();
        int clampedSlot = DualPreviewLayout.clampSlot(slotIndex);
        ControllerState controllerState = states.get(controller);

        if (controllerState == null)
        {
            controllerState = new ControllerState();
            states.put(controller, controllerState);
        }

        SlotState state = controllerState.slots[clampedSlot];

        double focus = BBSSettings.lodFocusDistance.get();
        int entityCount = controller.getEntities().size();
        int tick = controller.getTick();
        double dx = camX - state.lastCamX;
        double dy = camY - state.lastCamY;
        double dz = camZ - state.lastCamZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        float dYaw = Math.abs(yaw - state.lastYaw);
        float dPitch = Math.abs(pitch - state.lastPitch);

        boolean tickChanged = tick != state.lastTick;
        boolean settingsChanged = lodEnabled != state.lastEnabled || limit != state.lastLimit || focus != state.lastFocus || entityCount != state.lastEntityCount || tickChanged;
        boolean camMoved = distSq >= MOVE_THRESHOLD_SQ;
        boolean camRotated = dYaw >= ROTATION_THRESHOLD || dPitch >= ROTATION_THRESHOLD;

        /* Skip re-ranking only when this slot's camera is stationary and settings are unchanged. */
        if (!force && !settingsChanged && !camMoved && !camRotated && !state.candidates.isEmpty())
        {
            if (activeSlot != clampedSlot)
            {
                activeSlot = clampedSlot;
                rebuildUnions();
            }

            return;
        }

        activeSlot = clampedSlot;

        state.lastCamX = camX;
        state.lastCamY = camY;
        state.lastCamZ = camZ;
        state.lastYaw = yaw;
        state.lastPitch = pitch;
        state.lastFocus = focus;
        state.lastLimit = limit;
        state.lastEnabled = lodEnabled;
        state.lastEntityCount = entityCount;
        state.lastTick = tick;

        /* Compute the forward gaze direction from camera yaw and pitch */
        float yawRad = (float) Math.toRadians(yaw);
        float pitchRad = (float) Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        double lookX = -Math.sin(yawRad) * cosPitch;
        double lookY = -Math.sin(pitchRad);
        double lookZ = Math.cos(yawRad) * cosPitch;

        Vector3d pos = new Vector3d();
        int count = 0;
        Map<String, Character> replaysById = replaysById(controller);

        for (Map.Entry<String, IEntity> entry : controller.getEntities().entrySet())
        {
            IEntity entity = entry.getValue();
            Form form = entity.getForm();
            Character replay = replaysById == null ? null : replaysById.get(entry.getKey());

            if (form == null || form.anchor.get().hasTarget() || !form.visible.get() || (replay != null && replay.fp.get()))
            {
                continue;
            }

            if (replay != null && !controller.protectsFromEvaluationBudget(replay, entity))
            {
                PerfPolicy.resolveWorldPosition(replay, entity, replay.getTick(tick), pos);
            }
            else
            {
                pos.set(entity.getX(), entity.getY(), entity.getZ());

                if (replay != null)
                {
                    replay.applyRelativeOrigin(pos);
                }

                PerfPolicy.addFormTransformOffset(form, entity, pos);
            }

            double ex = pos.x;
            double ey = pos.y;
            double ez = pos.z;

            double fx = ex - camX;
            double fy = ey - camY;
            double fz = ez - camZ;
            double dist = Math.sqrt(fx * fx + fy * fy + fz * fz);
            double invDist = dist > 0.0001D ? 1.0D / dist : 0.0D;
            double dot = (fx * lookX + fy * lookY + fz * lookZ) * invDist;
            double score = score(dist, dot, focus);

            if (count < state.candidates.size())
            {
                state.candidates.get(count).set(form, score);
            }
            else
            {
                state.candidates.add(new Candidate(form, score));
            }

            count += 1;
        }

        while (state.candidates.size() > count)
        {
            state.candidates.remove(state.candidates.size() - 1);
        }

        state.candidates.sort(null);

        /* Update this controller's culled set for the next frame's BEFORE pass */
        state.culledForms.clear();

        int effectiveLimit = Math.min(limit, count);

        for (int i = effectiveLimit; i < count; i++)
        {
            state.culledForms.add(state.candidates.get(i).form);
        }

        rebuildUnions();
    }

    private static void onShutdown(BaseProjectController controller)
    {
        clearOverrides();
        states.remove(controller);
        rebuildUnions();
    }

    /**
     * ponytail: one map build per re-rank; the replay list scan per entity lookup would be O(n^2).
     */
    private static Map<String, Character> replaysById(BaseProjectController controller)
    {
        if (controller == null || controller.film == null)
        {
            return null;
        }

        Map<String, Character> map = new HashMap<>();

        for (Character replay : controller.film.replays.getList())
        {
            map.put(replay.getId(), replay);
        }

        return map;
    }

    /**
     * Ranking score of one actor: distance error to the focus shell, plus a heavy penalty for
     * actors behind or outside the camera's view so they never steal quota from visible ones.
     */
    public static double score(double dist, double dot, double focus)
    {
        double err = focus > 0D ? Math.abs(dist - focus) : dist;

        if (dot < 0.1D)
        {
            return err + 1000.0D * (0.1D - dot);
        }

        return err + (1.0D - dot) * 0.5D;
    }

    public static boolean isBudgetActive()
    {
        return enabled() && BBSSettings.lodRenderLimit.get() > 0;
    }


    /**
     * Returns whether {@code form} is culled for the active render pass. Matches {@link #before}
     * so callers can short-circuit per-entity render setup before invoking {@code FormUtilsClient}.
     */
    public static boolean isCulledForRender(Form form)
    {
        return form != null
            && !BBSRendering.isIrisShadowPass()
            && budgetValid
            && enabled()
            && culled.contains(form);
    }


    /**
     * Returns whether {@code form} is currently culled by Character Cap for CPU skipping.
     * In Dual Preview a form is only considered culled when both preview slots culled it.
     */
    public static boolean isCulledForCpu(BaseProjectController controller, Form form)
    {
        if (!isBudgetActive() || controller == null || form == null)
        {
            return false;
        }

        if (BBSRendering.isDualPreviewActive())
        {
            return isCulledForCpuDual(controller, form);
        }

        ControllerState state = states.get(controller);

        if (state == null)
        {
            return false;
        }

        return state.slots[0].culledForms.contains(form);
    }


    /**
     * Dual-preview intersection check: true only when both slot 0 and slot 1 culled {@code form}.
     */
    public static boolean isCulledForCpuDual(BaseProjectController controller, Form form)
    {
        if (!isBudgetActive() || controller == null || form == null)
        {
            return false;
        }

        ControllerState state = states.get(controller);

        if (state == null)
        {
            return false;
        }

        return state.slots[0].culledForms.contains(form) && state.slots[1].culledForms.contains(form);
    }


    private static boolean enabled()
    {
        return Boolean.TRUE.equals(BBSSettings.lodEnabled.get()) && !BBSModClient.isCapturingFrames() && !McpVisionRenderer.isRendering();
    }

    /**
     * Clears every runtime override this frame carried.
     */
    private static void clearOverrides()
    {
        for (Form form : touched)
        {
            form.visible.setRuntimeValue(null);
        }

        touched.clear();
    }

    private static void rebuildUnions()
    {
        culled.clear();

        int slot = DualPreviewLayout.clampSlot(activeSlot);

        for (ControllerState state : states.values())
        {
            culled.addAll(state.slots[slot].culledForms);
        }
    }

    private static class ControllerState
    {
        public final SlotState[] slots = new SlotState[] { new SlotState(), new SlotState() };
    }

    private static class SlotState
    {
        public final List<Candidate> candidates = new ArrayList<>();
        public final Set<Form> culledForms = Collections.newSetFromMap(new IdentityHashMap<>());

        public double lastCamX = Double.NaN;
        public double lastCamY = Double.NaN;
        public double lastCamZ = Double.NaN;
        public float lastYaw = Float.NaN;
        public float lastPitch = Float.NaN;
        public double lastFocus = -1D;
        public int lastLimit = -1;
        public boolean lastEnabled = false;
        public int lastEntityCount = -1;
        public int lastTick = -1;
    }

    private static class Candidate implements Comparable<Candidate>
    {
        public Form form;
        public double score;

        public Candidate(Form form, double score)
        {
            this.form = form;
            this.score = score;
        }

        public void set(Form form, double score)
        {
            this.form = form;
            this.score = score;
        }

        @Override
        public int compareTo(Candidate other)
        {
            return Double.compare(this.score, other.score);
        }
    }
}
