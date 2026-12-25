package mchorse.bbs_mod.mcp.workspace;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpSightQuery;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.physics.client.scene.ProjectScenes;
import mchorse.bbs_mod.physics.client.scene.SceneStatus;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Isolated client-side AI BBS workspace holding AI's active film, cursor, virtual camera, and controller.
 */
public class McpWorkspace
{
    private static final McpWorkspace DEFAULT = new McpWorkspace();

    private String activeFilmId = "";
    private Project activeFilm;
    private McpProjectController controller;
    private int cursor = 0;
    private float subTick = 0F;
    private boolean playing = false;

    private String cameraMode = "film_camera";
    private double freeX = 0D;
    private double freeY = 66D;
    private double freeZ = 0D;
    private float freeYaw = 0F;
    private float freePitch = 0F;
    private float freeRoll = 0F;
    private float freeFov = McpCameraPose.DEFAULT_FOV;

    private double orbitTargetX = 0D;
    private double orbitTargetY = 65D;
    private double orbitTargetZ = 0D;
    private float orbitYaw = 0F;
    private float orbitPitch = 20F;
    private double orbitDistance = 6D;
    private float orbitFov = McpCameraPose.DEFAULT_FOV;


    public static McpWorkspace getDefault()
    {
        return DEFAULT;
    }


    public static void installHooks()
    {
        McpVisionRenderer.setAiFilmRenderHook(DEFAULT::renderActiveFilm);
        McpVisionRenderer.setPoseResolverHook(DEFAULT::resolvePose);
        McpSightQuery.setExtraEntrySupplier(DEFAULT::collectSightEntries);
    }


    public static void assertUserUiAllowed(String featureName, boolean allowUserControl)
    {
        if (!allowUserControl)
        {
            throw new IllegalStateException(featureName + " targeting user UI/screen is disabled by default (enable mcpAllowUserControl in settings)");
        }
    }


    public static McpCameraPose evaluateFilmCameraPose(
        Project film,
        int tick,
        float transition,
        int width,
        int height,
        boolean renderAiFilm,
        boolean hideAiAvatar
    )
    {
        return evaluateFilmCameraPose(film, tick, transition, width, height, renderAiFilm, hideAiAvatar, null);
    }


    public static McpCameraPose evaluateFilmCameraPose(
        Project film,
        int tick,
        float transition,
        int width,
        int height,
        boolean renderAiFilm,
        boolean hideAiAvatar,
        Map<String, IEntity> entities
    )
    {
        if (film == null)
        {
            throw new IllegalStateException("No film provided for film_camera evaluation");
        }

        int clampedTick = Math.max(0, tick);

        if (film.camera.getClips(clampedTick).isEmpty() && !film.replays.getList().isEmpty())
        {
            Character first = film.replays.getList().get(0);
            double rx = first.keyframes.x.interpolate(clampedTick);
            double ry = first.keyframes.y.interpolate(clampedTick) + 1.6D;
            double rz = first.keyframes.z.interpolate(clampedTick);

            return new McpCameraPose(
                rx, ry, rz + 4D,
                180F, 10F, 0F, McpCameraPose.DEFAULT_FOV,
                width, height,
                "film_camera",
                film.getId(),
                clampedTick,
                renderAiFilm,
                hideAiAvatar,
                true
            );
        }

        return evaluateCameraClipsPose(film.camera, film.getId(), clampedTick, transition, width, height, renderAiFilm, hideAiAvatar, entities);
    }


    public static McpCameraPose evaluateCameraClipsPose(
        Clips camera,
        String filmId,
        int tick,
        float transition,
        int width,
        int height,
        boolean renderAiFilm,
        boolean hideAiAvatar,
        Map<String, IEntity> entities
    )
    {
        int clampedTick = Math.max(0, tick);
        CameraClipContext ctx = new CameraClipContext();
        ctx.clips = camera;

        if (entities != null)
        {
            ctx.entities.putAll(entities);
        }

        Position pos = new Position();
        pos.angle.fov = McpCameraPose.DEFAULT_FOV;
        List<Clip> clips = camera == null ? List.of() : camera.getClips(clampedTick);

        if (!clips.isEmpty())
        {
            ctx.setup(clampedTick, transition);

            for (Clip clip : clips)
            {
                ctx.apply(clip, pos);
            }

            ctx.currentLayer = 0;
        }

        return new McpCameraPose(
            pos.point.x,
            pos.point.y,
            pos.point.z,
            pos.angle.yaw,
            pos.angle.pitch,
            pos.angle.roll,
            pos.angle.fov,
            width,
            height,
            "film_camera",
            filmId,
            clampedTick,
            renderAiFilm,
            hideAiAvatar,
            true
        );
    }


    public McpWorkspace()
    {}


    public synchronized String getActiveFilmId()
    {
        return this.activeFilmId;
    }


    public synchronized Project getActiveFilm()
    {
        return this.activeFilm;
    }


    public synchronized int getCursor()
    {
        return this.cursor;
    }


    public synchronized float getSubTick()
    {
        return this.subTick;
    }


    public synchronized boolean isPlaying()
    {
        return this.playing;
    }


    public synchronized String getCameraMode()
    {
        return this.cameraMode;
    }


    public synchronized double getFreeX()
    {
        return this.freeX;
    }


    public synchronized double getFreeY()
    {
        return this.freeY;
    }


    public synchronized double getFreeZ()
    {
        return this.freeZ;
    }


    public synchronized float getFreeYaw()
    {
        return this.freeYaw;
    }


    public synchronized float getFreePitch()
    {
        return this.freePitch;
    }


    public synchronized float getFreeRoll()
    {
        return this.freeRoll;
    }


    public synchronized float getFreeFov()
    {
        return this.freeFov;
    }


    public synchronized double getOrbitDistance()
    {
        return this.orbitDistance;
    }


    public synchronized Project openFilm(String filmId)
    {
        Project loaded = McpToolHelpers.loadFilmOrThrow(filmId);

        return this.openFilm(loaded);
    }


    public synchronized Project openFilm(Project film)
    {
        if (film == null)
        {
            throw new IllegalArgumentException("Film may not be null");
        }

        if (film == this.activeFilm && film.getId().equals(this.activeFilmId))
        {
            return this.activeFilm;
        }

        if (this.controller != null)
        {
            this.controller.shutdown();
            this.controller = null;
        }

        this.activeFilm = film;
        this.activeFilmId = film.getId();
        this.cursor = 0;
        this.subTick = 0F;
        this.playing = false;

        if (MinecraftClient.getInstance() != null && MinecraftClient.getInstance().world != null)
        {
            this.controller = new McpProjectController(film);
        }

        return film;
    }


    public synchronized void closeFilm()
    {
        this.playing = false;
        this.cursor = 0;
        this.subTick = 0F;
        this.activeFilmId = "";
        this.activeFilm = null;

        if (this.controller != null)
        {
            this.controller.shutdown();
            this.controller = null;
        }
    }


    public synchronized Project resolveOrOpenFilm(JsonObject args)
    {
        if (args != null && args.has("id") && !args.get("id").isJsonNull() && !args.get("id").getAsString().isEmpty())
        {
            String id = args.get("id").getAsString();
            Project live = McpToolHelpers.loadFilmOrThrow(id);

            return this.openFilm(live);
        }

        if (this.activeFilm != null)
        {
            McpToolHelpers.FilmBridge bridge = McpToolHelpers.getFilmBridge();

            if (bridge != null)
            {
                Project live = bridge.getOpenFilm(this.activeFilmId);

                if (live != null && live != this.activeFilm)
                {
                    return this.syncOpenFilmReference(live);
                }
            }

            return this.activeFilm;
        }

        UIProjectPanel panel = BBSModClient.getDashboardIfCreated() != null
            ? BBSModClient.getDashboardIfCreated().getPanel(UIProjectPanel.class)
            : null;

        if (panel != null && panel.getData() != null)
        {
            return this.openFilm(panel.getData());
        }

        throw new IllegalStateException("No film open (pass id or open a film via bbs_film / editor UI)");
    }


    private Project syncOpenFilmReference(Project live)
    {
        int prevCursor = this.cursor;
        float prevSubTick = this.subTick;
        boolean wasPlaying = this.playing;

        this.openFilm(live);
        this.seek(prevCursor, prevSubTick);

        if (wasPlaying)
        {
            this.play();
        }

        return this.activeFilm;
    }


    public synchronized McpProjectController ensureController()
    {
        if (this.activeFilm == null)
        {
            this.resolveOrOpenFilm(null);
        }

        if (this.controller == null && this.activeFilm != null)
        {
            this.controller = new McpProjectController(this.activeFilm);
            this.controller.seek(this.cursor, this.subTick);
        }

        return this.controller;
    }


    public synchronized McpProjectController getController()
    {
        return this.controller;
    }


    public synchronized void seek(int tick)
    {
        this.seek(tick, 0F);
    }


    public synchronized void seek(int tick, float subTick)
    {
        this.cursor = Math.max(0, tick);
        this.subTick = Math.max(0F, Math.min(1F, subTick));

        if (this.controller != null)
        {
            this.controller.seek(this.cursor, this.subTick);
        }
    }


    public synchronized void play()
    {
        this.playing = true;

        if (this.controller != null)
        {
            this.controller.setPaused(false);
        }
    }


    public synchronized void pause()
    {
        this.playing = false;

        if (this.controller != null)
        {
            this.controller.setPaused(true);
        }
    }


    public synchronized void tick()
    {
        if (!this.playing || this.activeFilm == null)
        {
            return;
        }

        int duration = Math.max(1, this.activeFilm.calculateDuration());
        int next = this.cursor + 1;

        if (next > duration)
        {
            next = 0;
        }

        this.seek(next, 0F);
    }


    public synchronized void setCameraMode(String mode)
    {
        if (mode == null || mode.isEmpty())
        {
            return;
        }

        this.cameraMode = mode.toLowerCase();
    }


    public synchronized void setFreeCamera(double x, double y, double z, float yaw, float pitch, float roll, float fov)
    {
        this.cameraMode = "free";
        this.freeX = x;
        this.freeY = y;
        this.freeZ = z;
        this.freeYaw = yaw;
        this.freePitch = Math.max(-90F, Math.min(90F, pitch));
        this.freeRoll = roll;
        this.freeFov = McpCameraPose.clampFov(fov);
    }


    public synchronized void setOrbitCamera(double targetX, double targetY, double targetZ, float yaw, float pitch, double distance)
    {
        this.cameraMode = "orbit";
        this.orbitTargetX = targetX;
        this.orbitTargetY = targetY;
        this.orbitTargetZ = targetZ;
        this.orbitYaw = yaw;
        this.orbitPitch = Math.max(-89F, Math.min(89F, pitch));
        this.orbitDistance = Math.max(0.5D, Math.min(128D, distance));
    }


    public synchronized void frameReplay(int replayIndex)
    {
        Project film = this.resolveOrOpenFilm(null);
        List<Character> replays = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= replays.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        Character replay = replays.get(replayIndex);
        double x = replay.keyframes.x.interpolate(this.cursor);
        double y = replay.keyframes.y.interpolate(this.cursor) + 1D;
        double z = replay.keyframes.z.interpolate(this.cursor);

        this.setOrbitCamera(x, y, z, this.orbitYaw, this.orbitPitch, this.orbitDistance);
    }


    public synchronized void snapOrbitAxis(String axis, Double zoomDelta)
    {
        this.cameraMode = "orbit";

        if (axis != null && !axis.isEmpty())
        {
            switch (axis.toLowerCase())
            {
                case "front" ->
                {
                    this.orbitYaw = 180F;
                    this.orbitPitch = 0F;
                }
                case "back" ->
                {
                    this.orbitYaw = 0F;
                    this.orbitPitch = 0F;
                }
                case "left" ->
                {
                    this.orbitYaw = 90F;
                    this.orbitPitch = 0F;
                }
                case "right" ->
                {
                    this.orbitYaw = -90F;
                    this.orbitPitch = 0F;
                }
                case "top" ->
                {
                    this.orbitYaw = 0F;
                    this.orbitPitch = 89F;
                }
                case "bottom" ->
                {
                    this.orbitYaw = 0F;
                    this.orbitPitch = -89F;
                }
                default -> throw new IllegalArgumentException("Unknown orbit axis: " + axis);
            }
        }

        if (zoomDelta != null)
        {
            this.orbitDistance = Math.max(0.5D, Math.min(128D, this.orbitDistance + zoomDelta));
        }
    }


    public synchronized McpCameraPose getCurrentCameraPose(int width, int height)
    {
        String mode = this.cameraMode;

        if ("film_camera".equals(mode) && this.activeFilm != null)
        {
            return evaluateFilmCameraPose(
                this.activeFilm,
                this.cursor,
                this.subTick,
                width,
                height,
                true,
                false,
                this.controller != null ? this.controller.getEntities() : null
            );
        }

        if ("orbit".equals(mode))
        {
            return this.buildOrbitPose(width, height, true, false);
        }

        if ("free".equals(mode))
        {
            return new McpCameraPose(
                this.freeX, this.freeY, this.freeZ,
                this.freeYaw, this.freePitch, this.freeRoll, this.freeFov,
                width, height, "free", this.activeFilmId, this.cursor, true, false, true
            );
        }

        McpAgentPlayer agent = McpAgentManager.getInstance().getAgentIfPresent();

        if (agent != null)
        {
            return new McpCameraPose(
                agent.getX(), agent.getEyeY(), agent.getZ(),
                agent.getYaw(), agent.getPitch(), 0F, McpCameraPose.DEFAULT_FOV,
                width, height, "ai_eye", this.activeFilmId, this.cursor, true, true, true
            );
        }

        return new McpCameraPose(
            this.freeX, this.freeY, this.freeZ,
            this.freeYaw, this.freePitch, this.freeRoll, this.freeFov,
            width, height, "free", this.activeFilmId, this.cursor, true, false, true
        );
    }


    public synchronized McpCameraPose resolvePose(McpCameraPose basePose)
    {
        if (basePose == null)
        {
            return this.getCurrentCameraPose(McpCameraPose.DEFAULT_WIDTH, McpCameraPose.DEFAULT_HEIGHT);
        }

        if (basePose.isRenderAiFilm())
        {
            String requestedFilmId = basePose.getFilmId();

            if (requestedFilmId != null && !requestedFilmId.isEmpty()
                && (this.activeFilm == null || !requestedFilmId.equals(this.activeFilmId)))
            {
                Project loaded = McpToolHelpers.loadFilmOrThrow(requestedFilmId);

                if (loaded != null)
                {
                    this.openFilm(loaded);
                }
            }
            else if (this.controller == null)
            {
                Project fallback = this.findOpenUserFilm();

                if (fallback != null)
                {
                    this.openFilm(fallback);
                }
            }

            if (this.controller != null && basePose.getTick() >= 0)
            {
                this.seek(basePose.getTick(), this.subTick);
            }
        }

        String mode = basePose.getMode();

        if ("film_camera".equals(mode))
        {
            Project targetFilm = this.activeFilm;
            int targetTick = basePose.getTick() >= 0 ? basePose.getTick() : this.cursor;

            if (!basePose.getFilmId().isEmpty() && (targetFilm == null || !basePose.getFilmId().equals(targetFilm.getId())))
            {
                targetFilm = McpToolHelpers.loadFilmOrThrow(basePose.getFilmId());
            }

            if (targetFilm != null)
            {
                Map<String, IEntity> ents = (this.controller != null && this.controller.film == targetFilm)
                    ? this.controller.getEntities()
                    : null;

                return evaluateFilmCameraPose(
                    targetFilm,
                    targetTick,
                    targetFilm == this.activeFilm ? this.subTick : 0F,
                    basePose.getWidth(),
                    basePose.getHeight(),
                    basePose.isRenderAiFilm(),
                    basePose.isHideAiAvatar(),
                    ents
                );
            }
        }
        else if ("orbit".equals(mode))
        {
            return this.buildOrbitPose(basePose.getWidth(), basePose.getHeight(), basePose.isRenderAiFilm(), basePose.isHideAiAvatar());
        }

        return basePose;
    }


    private Project findOpenUserFilm()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        return panel != null ? panel.getData() : null;
    }


    public synchronized void renderActiveFilm(WorldRenderContext context)
    {
        if (this.controller != null)
        {
            this.controller.render(context);
        }
    }


    public synchronized List<McpSightQuery.SightEntry> collectSightEntries(McpCameraPose pose)
    {
        List<McpSightQuery.SightEntry> entries = new ArrayList<>();

        if (this.activeFilm == null)
        {
            return entries;
        }

        int tick = this.cursor;

        for (Character replay : this.activeFilm.replays.getList())
        {
            double x = replay.keyframes.x.interpolate(tick);
            double y = replay.keyframes.y.interpolate(tick);
            double z = replay.keyframes.z.interpolate(tick);
            String label = replay.form.get() != null ? replay.form.get().getDisplayName() : replay.getId();

            entries.add(new McpSightQuery.SightEntry("replay", replay.getId(), label, x, y, z));
        }

        return entries;
    }


    public synchronized void onFilmMutated(String id, Project film)
    {
        if (this.activeFilm != null && id.equals(this.activeFilmId))
        {
            if (film != this.activeFilm)
            {
                this.syncOpenFilmReference(film);
            }
            else if (this.controller != null)
            {
                this.controller.createEntities();
                this.controller.seek(this.cursor, this.subTick);
                ProjectScenes.onShutdown(this.controller);
            }
        }
    }


    public synchronized void onFilmDeleted(String id)
    {
        if (this.activeFilm != null && id.equals(this.activeFilmId))
        {
            this.closeFilm();
        }
    }


    public synchronized void onFilmRenamed(String oldId, String newId)
    {
        if (this.activeFilm != null && oldId.equals(this.activeFilmId))
        {
            this.activeFilmId = newId;
            this.activeFilm.setId(newId);
        }
    }


    public synchronized void reset()
    {
        this.closeFilm();
    }


    public synchronized JsonObject buildStatusJson()
    {
        JsonObject out = new JsonObject();
        out.addProperty("activeFilmId", this.activeFilmId);
        out.addProperty("hasFilm", this.activeFilm != null);
        out.addProperty("cursor", this.cursor);
        out.addProperty("playing", this.playing);
        out.addProperty("cameraMode", this.cameraMode);

        McpCameraPose camPose = this.getCurrentCameraPose(McpCameraPose.DEFAULT_WIDTH, McpCameraPose.DEFAULT_HEIGHT);
        JsonObject cam = new JsonObject();
        cam.addProperty("x", camPose.getX());
        cam.addProperty("y", camPose.getY());
        cam.addProperty("z", camPose.getZ());
        cam.addProperty("yaw", camPose.getYaw());
        cam.addProperty("pitch", camPose.getPitch());
        cam.addProperty("roll", camPose.getRoll());
        cam.addProperty("fov", camPose.getFov());
        out.add("camera", cam);

        if (this.activeFilm != null)
        {
            out.addProperty("duration", this.activeFilm.calculateDuration());
            out.addProperty("replayCount", this.activeFilm.replays.getList().size());
        }

        if (this.controller != null)
        {
            SceneStatus physics = ProjectScenes.getStatus(this.controller);
            out.addProperty("physicsActive", physics != null);
        }
        else
        {
            out.addProperty("physicsActive", false);
        }

        return out;
    }


    public synchronized JsonObject buildWorldFilmsListJson()
    {
        JsonArray arr = new JsonArray();

        for (BaseProjectController ctrl : BBSModClient.getFilms().getControllers())
        {
            if (ctrl != null && ctrl.film != null)
            {
                JsonObject item = new JsonObject();
                item.addProperty("id", ctrl.film.getId());
                item.addProperty("tick", ctrl.getTick());
                item.addProperty("paused", ctrl.paused);
                arr.add(item);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", arr.size());
        out.add("worldFilms", arr);

        return out;
    }


    private McpCameraPose buildOrbitPose(int width, int height, boolean renderAiFilm, boolean hideAiAvatar)
    {
        double yawRad = Math.toRadians(this.orbitYaw);
        double pitchRad = Math.toRadians(this.orbitPitch);
        double horiz = this.orbitDistance * Math.cos(pitchRad);
        double camX = this.orbitTargetX + Math.sin(yawRad) * horiz;
        double camY = this.orbitTargetY + Math.sin(pitchRad) * this.orbitDistance;
        double camZ = this.orbitTargetZ - Math.cos(yawRad) * horiz;

        return new McpCameraPose(
            camX, camY, camZ,
            this.orbitYaw, this.orbitPitch, 0F, this.orbitFov,
            width, height, "orbit", this.activeFilmId, this.cursor, renderAiFilm, hideAiAvatar, true
        );
    }
}
