package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.mcp.workspace.McpFilmController;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.physics.client.scene.FilmScene;
import mchorse.bbs_mod.physics.client.scene.FilmScenes;
import mchorse.bbs_mod.physics.client.scene.PhysicsBake;
import mchorse.bbs_mod.physics.client.scene.SceneStatus;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.DualPreviewLayout;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Client-side director MCP tools for model skeleton introspection,
 * viewport camera control, storyboard previews, and live physics scenes.
 */
public class BbsDirectorClientTools
{
    public static final int MAX_STORYBOARD_FRAMES = 16;


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_model_inspect",
            "Inspect a BBS model's bone hierarchy, rest translations, animations, shape keys, anchor, and materials.",
            false,
            MinecraftServerTools.schema(new String[] {"model"},
                "model", "string", "Model key from bbs_form_list_models / bbs_model_search"),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> inspectModel(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_viewport_camera",
            "Inspect or control the editor viewport/director camera and dual preview without editing film camera clips (get, set_free, frame_replay, orbit_snap, dual_preview).",
            true,
            viewportCameraSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> handleViewportCamera(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_storyboard_preview",
            "Seek across up to 16 ticks, save frame PNGs, and return a stitched contact-sheet PNG to visually inspect an animation arc.",
            false,
            storyboardSchema(),
            BbsDirectorClientTools::captureStoryboard
        ));

        registry.register(new McpTool(
            "bbs_physics_scene",
            "Inspect, invalidate, rebuild, step, or bake the live client Jolt physics scene for the open film (status, invalidate, rebuild, step_to, bake).",
            true,
            physicsSceneSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> handlePhysicsScene(args)).toString())
        ));

        BbsSceneMcpTools.setClientAssetSupplier(BbsDirectorClientTools::supplyClientAssets);
    }


    private static List<String> supplyClientAssets(String type)
    {
        if ("models".equals(type))
        {
            return new ArrayList<>(BBSModClient.getModels().getAvailableKeys());
        }

        if ("particles".equals(type))
        {
            return new ArrayList<>(BBSModClient.getParticles().getKeys());
        }

        if ("structures".equals(type))
        {
            return new ArrayList<>(StructureManager.getStructureIds());
        }

        if ("skins".equals(type))
        {
            List<String> skins = new ArrayList<>();

            for (Link link : BBSMod.getProvider().getLinksFromPath(new Link("player", ""), true))
            {
                skins.add(link.toString());
            }

            for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("models"), true))
            {
                if (link.path.toLowerCase().endsWith(".png"))
                {
                    skins.add(link.toString());
                }
            }

            return skins;
        }

        return null;
    }


    private static JsonObject inspectModel(JsonObject args)
    {
        String key = MinecraftServerTools.requireString(args, "model");
        ModelInstance inst = BBSModClient.getModels().getModel(key);

        if (inst == null)
        {
            inst = BBSModClient.getModels().loadModel(key);
        }

        if (inst == null || inst.getModel() == null)
        {
            throw new IllegalArgumentException("Model not found or failed to load: " + key);
        }

        IModel model = inst.getModel();
        JsonObject out = new JsonObject();
        out.addProperty("model", key);
        out.addProperty("modelClass", model.getClass().getSimpleName());
        out.addProperty("anchor", inst.getAnchor());

        if (inst.baseTexture != null)
        {
            out.addProperty("baseTexture", inst.baseTexture.toString());
        }

        JsonArray bonesArr = new JsonArray();

        for (String boneName : model.getGroupKeysInHierarchyOrder())
        {
            JsonObject b = new JsonObject();
            b.addProperty("name", boneName);

            String parent = model.getParentGroupKey(boneName);

            if (parent != null)
            {
                b.addProperty("parent", parent);
            }

            Collection<String> children = model.getDirectChildrenKeys(boneName);

            if (children != null && !children.isEmpty())
            {
                JsonArray chArr = new JsonArray();

                for (String c : children)
                {
                    chArr.add(c);
                }

                b.add("children", chArr);
            }

            RigBone rigBone = model.getBone(boneName);

            if (rigBone != null)
            {
                Vector3f rest = rigBone.getRestTranslation();

                if (rest != null)
                {
                    JsonArray restArr = new JsonArray();
                    restArr.add(rest.x);
                    restArr.add(rest.y);
                    restArr.add(rest.z);
                    b.add("restTranslation", restArr);
                }

                b.addProperty("rotationInDegrees", rigBone.isRotationInDegrees());
            }

            bonesArr.add(b);
        }

        out.addProperty("boneCount", bonesArr.size());
        out.add("bones", bonesArr);

        JsonArray animsArr = new JsonArray();

        if (inst.getAnimations() != null)
        {
            for (Map.Entry<String, Animation> entry : inst.getAnimations().animations.entrySet())
            {
                JsonObject a = new JsonObject();
                a.addProperty("id", entry.getKey());
                a.addProperty("length", entry.getValue().getLength());
                animsArr.add(a);
            }
        }

        out.add("animations", animsArr);

        JsonArray shapeKeysArr = new JsonArray();

        for (String sk : model.getShapeKeys())
        {
            shapeKeysArr.add(sk);
        }

        out.add("shapeKeys", shapeKeysArr);

        JsonArray matsArr = new JsonArray();

        if (inst.materials != null)
        {
            for (String m : inst.materials)
            {
                matsArr.add(m);
            }
        }

        out.add("materials", matsArr);

        JsonArray defaultPoseBones = new JsonArray();

        if (inst.getDefaultPose() != null)
        {
            for (String bone : inst.getDefaultPose().transforms.keySet())
            {
                defaultPoseBones.add(bone);
            }
        }

        out.add("defaultPoseBones", defaultPoseBones);

        JsonArray sneakingPoseBones = new JsonArray();

        if (inst.getSneakingPose() != null)
        {
            for (String bone : inst.getSneakingPose().transforms.keySet())
            {
                sneakingPoseBones.add(bone);
            }
        }

        out.add("sneakingPoseBones", sneakingPoseBones);

        return out;
    }


    private static JsonObject handleViewportCamera(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action");
        String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai_workspace";

        if ("user_ui".equalsIgnoreCase(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_viewport_camera", McpAgentManager.isUserControlAllowed());

            return handleUserUiViewportCamera(action, args);
        }

        McpWorkspace ws = McpWorkspace.getDefault();

        if ("get".equals(action))
        {
            return ws.buildStatusJson();
        }

        if ("set_free".equals(action))
        {
            McpCameraPose cur = ws.getCurrentCameraPose(McpCameraPose.DEFAULT_WIDTH, McpCameraPose.DEFAULT_HEIGHT);
            double x = args.has("x") && !args.get("x").isJsonNull() ? args.get("x").getAsDouble() : cur.getX();
            double y = args.has("y") && !args.get("y").isJsonNull() ? args.get("y").getAsDouble() : cur.getY();
            double z = args.has("z") && !args.get("z").isJsonNull() ? args.get("z").getAsDouble() : cur.getZ();
            float yaw = args.has("yaw") && !args.get("yaw").isJsonNull() ? args.get("yaw").getAsFloat() : cur.getYaw();
            float pitch = args.has("pitch") && !args.get("pitch").isJsonNull() ? args.get("pitch").getAsFloat() : cur.getPitch();
            float roll = args.has("roll") && !args.get("roll").isJsonNull() ? args.get("roll").getAsFloat() : cur.getRoll();
            float fov = args.has("fov") && !args.get("fov").isJsonNull() ? args.get("fov").getAsFloat() : cur.getFov();

            ws.setFreeCamera(x, y, z, yaw, pitch, roll, fov);

            return ws.buildStatusJson();
        }

        if ("frame_replay".equals(action))
        {
            int idx = args.has("replayIndex") && !args.get("replayIndex").isJsonNull() ? args.get("replayIndex").getAsInt() : 0;
            ws.frameReplay(idx);

            return ws.buildStatusJson();
        }

        if ("orbit_snap".equals(action))
        {
            String axis = BbsAnimationMcpTools.optionalString(args, "axis");
            Double zoomDelta = args.has("zoom") && !args.get("zoom").isJsonNull() ? args.get("zoom").getAsDouble() : null;
            ws.snapOrbitAxis(axis, zoomDelta);

            return ws.buildStatusJson();
        }

        if ("dual_preview".equals(action))
        {
            Film film = ws.resolveOrOpenFilm(args);
            applyDualPreviewFilmData(args, film);
            BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

            return ws.buildStatusJson();
        }

        throw new IllegalArgumentException("Unsupported viewport_camera action: " + action);
    }


    private static JsonObject handleUserUiViewportCamera(String action, JsonObject args)
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel panel = BbsClientTools.requireOpenPanel();
        UIFilmController controller = panel.getController();

        if (controller == null)
        {
            throw new IllegalStateException("UIFilmPanel has no active controller");
        }

        if ("get".equals(action))
        {
            return serializeViewportState(panel, controller);
        }

        if ("set_free".equals(action))
        {
            Camera cam = panel.getWorldCamera();
            Position pos = new Position();
            pos.point.set(cam.position.x, cam.position.y, cam.position.z);
            pos.angle.set(
                (float) Math.toDegrees(cam.rotation.y),
                (float) Math.toDegrees(cam.rotation.x),
                (float) Math.toDegrees(cam.rotation.z),
                (float) Math.toDegrees(cam.fov)
            );

            if (args.has("x") && !args.get("x").isJsonNull())
            {
                pos.point.x = args.get("x").getAsDouble();
            }

            if (args.has("y") && !args.get("y").isJsonNull())
            {
                pos.point.y = args.get("y").getAsDouble();
            }

            if (args.has("z") && !args.get("z").isJsonNull())
            {
                pos.point.z = args.get("z").getAsDouble();
            }

            if (args.has("yaw") && !args.get("yaw").isJsonNull())
            {
                pos.angle.yaw = args.get("yaw").getAsFloat();
            }

            if (args.has("pitch") && !args.get("pitch").isJsonNull())
            {
                pos.angle.pitch = args.get("pitch").getAsFloat();
            }

            if (args.has("roll") && !args.get("roll").isJsonNull())
            {
                pos.angle.roll = args.get("roll").getAsFloat();
            }

            if (args.has("fov") && !args.get("fov").isJsonNull())
            {
                pos.angle.fov = args.get("fov").getAsFloat();
            }

            controller.setPov(UIFilmController.CAMERA_MODE_FREE);
            panel.getRunner().setManual(pos);
            dashboard.orbit.from(pos);
            pos.apply(cam);

            return serializeViewportState(panel, controller);
        }

        if ("frame_replay".equals(action))
        {
            if (args.has("replayIndex") && !args.get("replayIndex").isJsonNull())
            {
                int idx = args.get("replayIndex").getAsInt();
                Replay replay = BbsClientTools.requireReplay(panel.getData(), idx);
                panel.replayEditor.setReplay(replay);
            }

            controller.setPov(UIFilmController.CAMERA_MODE_ORBIT);
            controller.teleportOrbitPivotToReplay();

            return serializeViewportState(panel, controller);
        }

        if ("orbit_snap".equals(action))
        {
            controller.setPov(UIFilmController.CAMERA_MODE_ORBIT);
            String axis = BbsAnimationMcpTools.optionalString(args, "axis");

            if ("front".equals(axis))
            {
                controller.orbit.snapToAxis(0, 0, 1);
            }
            else if ("back".equals(axis))
            {
                controller.orbit.snapToAxis(0, 0, -1);
            }
            else if ("left".equals(axis))
            {
                controller.orbit.snapToAxis(-1, 0, 0);
            }
            else if ("right".equals(axis))
            {
                controller.orbit.snapToAxis(1, 0, 0);
            }
            else if ("top".equals(axis))
            {
                controller.orbit.snapToAxis(0, 1, 0);
            }
            else if ("bottom".equals(axis))
            {
                controller.orbit.snapToAxis(0, -1, 0);
            }

            if (args.has("zoom") && !args.get("zoom").isJsonNull())
            {
                controller.orbit.zoom(args.get("zoom").getAsDouble());
            }

            if (BbsAnimationMcpTools.optionalBool(args, "toggleOrtho", false))
            {
                controller.orbit.toggleOrtho();
            }

            if (BbsAnimationMcpTools.optionalBool(args, "reset", false))
            {
                controller.orbit.reset();
            }

            return serializeViewportState(panel, controller);
        }

        if ("dual_preview".equals(action))
        {
            return handleDualPreviewAction(args, panel, controller);
        }

        throw new IllegalArgumentException("Unsupported viewport_camera action for user_ui: " + action);
    }


    private static void applyDualPreviewFilmData(JsonObject args, Film film)
    {
        if (args.has("enabled") && !args.get("enabled").isJsonNull())
        {
            film.dualPreview.set(args.get("enabled").getAsBoolean());
        }

        if (args.has("vertical") && !args.get("vertical").isJsonNull())
        {
            film.dualPreviewVertical.set(args.get("vertical").getAsBoolean());
        }

        if (args.has("split") && !args.get("split").isJsonNull())
        {
            film.dualPreviewSplit.set(DualPreviewLayout.clampSplit(args.get("split").getAsFloat()));
        }

        if (args.has("pane2Mode") && !args.get("pane2Mode").isJsonNull())
        {
            JsonElement el = args.get("pane2Mode");

            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString() && "auto".equalsIgnoreCase(el.getAsString()))
            {
                film.dualPreviewSecondaryMode.set(-1);
            }
            else if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber() && el.getAsInt() < 0)
            {
                film.dualPreviewSecondaryMode.set(-1);
            }
            else
            {
                film.dualPreviewSecondaryMode.set(Math.floorMod(BbsClientExtraTools.parseCameraMode(el), UIFilmController.MODE_COUNT));
            }
        }
    }


    private static JsonObject handleDualPreviewAction(JsonObject args, UIFilmPanel panel, UIFilmController controller)
    {
        Film film = panel.getData();
        applyDualPreviewFilmData(args, film);
        panel.preview.syncFromFilm(film);

        if (args.has("pane1Mode") && !args.get("pane1Mode").isJsonNull())
        {
            controller.setPaneMode(0, BbsClientExtraTools.parseCameraMode(args.get("pane1Mode")));
        }

        if (args.has("focusedPane") && !args.get("focusedPane").isJsonNull())
        {
            controller.setFocusedPane(args.get("focusedPane").getAsInt());
        }

        BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

        return serializeViewportState(panel, controller);
    }


    private static JsonObject serializeViewportState(UIFilmPanel panel, UIFilmController controller)
    {
        CameraController cc = BBSModClient.getCameraController();
        Vector3d pos = cc.getPosition();
        Vector3d orbitCenter = controller.orbit.getOrbitCenter(0F);
        JsonObject out = new JsonObject();
        out.addProperty("povMode", controller.getPovMode());
        out.addProperty("povModeName", BbsClientExtraTools.povName(controller.getPovMode()));
        out.addProperty("flying", panel.isFlying());
        out.addProperty("ortho", controller.orbit.isOrtho());
        out.addProperty("x", pos.x);
        out.addProperty("y", pos.y);
        out.addProperty("z", pos.z);
        out.addProperty("yaw", cc.getYaw());
        out.addProperty("pitch", cc.getPitch());
        out.addProperty("roll", cc.getRoll());
        out.addProperty("fov", cc.getFOV());

        if (orbitCenter != null)
        {
            JsonArray oc = new JsonArray();
            oc.add(orbitCenter.x);
            oc.add(orbitCenter.y);
            oc.add(orbitCenter.z);
            out.add("orbitCenter", oc);
        }

        Film film = panel.getData();
        int pane1Mode = controller.getPaneMode(0);
        int pane2Mode = controller.getPaneMode(1);
        JsonObject dual = new JsonObject();
        dual.addProperty("enabled", BBSRendering.isDualPreviewEnabled());
        dual.addProperty("active", BBSRendering.isDualPreviewActive());
        dual.addProperty("focusedPane", controller.getFocusedPane());
        dual.addProperty("pane1Mode", pane1Mode);
        dual.addProperty("pane1ModeName", BbsClientExtraTools.povName(pane1Mode));
        dual.addProperty("pane2Mode", pane2Mode);
        dual.addProperty("pane2ModeName", BbsClientExtraTools.povName(pane2Mode));

        if (film != null)
        {
            dual.addProperty("vertical", film.dualPreviewVertical.get());
            dual.addProperty("split", film.dualPreviewSplit.get());
            dual.addProperty("secondaryModePersisted", film.dualPreviewSecondaryMode.get());
        }

        out.add("dualPreview", dual);

        return out;
    }


    private static JsonObject captureStoryboard(JsonObject args)
    {
        List<Integer> ticks = resolveStoryboardTicks(args);
        boolean forceCamera = BbsAnimationMcpTools.optionalBool(args, "cameraPov", true);
        int cellWidth = args.has("cellWidth") && !args.get("cellWidth").isJsonNull()
            ? Math.max(120, Math.min(640, args.get("cellWidth").getAsInt()))
            : 320;
        int capWidth = Math.max(McpCameraPose.MIN_WIDTH, cellWidth * 2);
        int capHeight = Math.max(McpCameraPose.MIN_HEIGHT, Math.round(capWidth * 9F / 16F));

        File outDir = new File(BBSMod.getSettingsFolder(), "screenshots/mcp_storyboard_" + System.currentTimeMillis());
        outDir.mkdirs();

        List<NativeImage> frames = new ArrayList<>();
        JsonArray savedFiles = new JsonArray();

        try
        {
            Film targetFilm = McpDispatcher.runOnClient(() -> McpWorkspace.getDefault().resolveOrOpenFilm(args));

            for (int i = 0; i < ticks.size(); i++)
            {
                int tick = ticks.get(i);
                McpCameraPose pose = McpDispatcher.runOnClient(() ->
                {
                    McpWorkspace ws = McpWorkspace.getDefault();
                    ws.seek(tick);

                    if (forceCamera)
                    {
                        return McpWorkspace.evaluateFilmCameraPose(
                            targetFilm, tick, 0F, capWidth, capHeight, true, false,
                            ws.getController() != null ? ws.getController().getEntities() : null
                        );
                    }

                    return ws.getCurrentCameraPose(capWidth, capHeight);
                });

                McpVisionRenderer.CaptureResult capture = McpVisionRenderer.requestCapture(pose);
                NativeImage img = NativeImage.read(capture.pngBytes());
                File frameFile = new File(outDir, String.format("frame_%02d_t%d.png", i, tick));
                img.writeTo(frameFile);
                savedFiles.add(frameFile.getAbsolutePath());
                frames.add(img);
            }

            if (frames.isEmpty())
            {
                throw new IllegalStateException("No storyboard frames captured");
            }

            int count = frames.size();
            int cols = (int) Math.ceil(Math.sqrt(count));
            int rows = (int) Math.ceil((double) count / cols);
            NativeImage first = frames.get(0);
            int cellHeight = Math.max(68, Math.round(cellWidth * (float) first.getHeight() / Math.max(1, first.getWidth())));

            try (NativeImage sheet = new NativeImage(cols * cellWidth, rows * cellHeight, false))
            {
                for (int i = 0; i < count; i++)
                {
                    NativeImage src = frames.get(i);
                    int col = i % cols;
                    int row = i / cols;
                    blitScaled(src, sheet, col * cellWidth, row * cellHeight, cellWidth, cellHeight);
                }

                File sheetFile = new File(outDir, "storyboard.png");
                sheet.writeTo(sheetFile);
                String b64 = Base64.getEncoder().encodeToString(sheet.getBytes());

                JsonObject result = McpProtocol.imageResult(b64, "image/png");
                JsonObject meta = new JsonObject();
                meta.addProperty("sheetPath", sheetFile.getAbsolutePath());
                meta.addProperty("frameCount", count);
                meta.addProperty("grid", cols + "x" + rows);
                meta.add("frames", savedFiles);

                JsonObject textBlock = new JsonObject();
                textBlock.addProperty("type", "text");
                textBlock.addProperty("text", meta.toString());
                result.getAsJsonArray("content").add(textBlock);

                return result;
            }
        }
        catch (IOException e)
        {
            throw new RuntimeException("Failed to write storyboard PNG: " + e.getMessage(), e);
        }
        finally
        {
            for (NativeImage img : frames)
            {
                img.close();
            }
        }
    }


    private static void blitScaled(NativeImage src, NativeImage dst, int dx, int dy, int dw, int dh)
    {
        int sw = src.getWidth();
        int sh = src.getHeight();

        for (int y = 0; y < dh; y++)
        {
            int sy = Math.min(sh - 1, (y * sh) / dh);

            for (int x = 0; x < dw; x++)
            {
                int sx = Math.min(sw - 1, (x * sw) / dw);
                dst.setColor(dx + x, dy + y, src.getColor(sx, sy));
            }
        }
    }


    public static List<Integer> resolveStoryboardTicks(JsonObject args)
    {
        List<Integer> ticks = new ArrayList<>();

        if (args.has("ticks") && args.get("ticks").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("ticks"))
            {
                ticks.add(el.getAsInt());
            }
        }
        else
        {
            int start = args.has("start") && !args.get("start").isJsonNull() ? args.get("start").getAsInt() : 0;
            int end = args.has("end") && !args.get("end").isJsonNull() ? args.get("end").getAsInt() : 60;
            int step = args.has("step") && !args.get("step").isJsonNull() ? Math.max(1, args.get("step").getAsInt()) : 15;

            for (int t = start; t <= end; t += step)
            {
                ticks.add(t);

                if (ticks.size() > MAX_STORYBOARD_FRAMES)
                {
                    break;
                }
            }
        }

        if (ticks.isEmpty())
        {
            throw new IllegalArgumentException("Storyboard requires at least 1 tick");
        }

        if (ticks.size() > MAX_STORYBOARD_FRAMES)
        {
            throw new IllegalArgumentException("Storyboard frame limit exceeded (max " + MAX_STORYBOARD_FRAMES + ")");
        }

        return ticks;
    }


    private static JsonObject viewportCameraSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "get | set_free | frame_replay | orbit_snap | dual_preview",
            "id", "string", "Optional film ID (for AI workspace dual_preview)",
            "target", "string", "ai_workspace (default) | user_ui",
            "x", "number", "Free camera X",
            "y", "number", "Free camera Y",
            "z", "number", "Free camera Z",
            "yaw", "number", "Free camera yaw degrees",
            "pitch", "number", "Free camera pitch degrees",
            "roll", "number", "Free camera roll degrees",
            "fov", "number", "Free camera FOV degrees",
            "replayIndex", "integer", "Replay index for frame_replay",
            "axis", "string", "For orbit_snap: front | back | left | right | top | bottom",
            "zoom", "number", "For orbit_snap: zoom delta",
            "toggleOrtho", "boolean", "For orbit_snap: toggle orthographic mode",
            "reset", "boolean", "For orbit_snap: reset orbit camera",
            "enabled", "boolean", "For dual_preview: enable or disable dual camera preview",
            "vertical", "boolean", "For dual_preview: stack panes vertically when true, horizontally when false",
            "split", "number", "For dual_preview: split ratio (0.15..0.85)",
            "pane1Mode", "string", "For dual_preview: Pane 1 camera mode (camera | free | orbit | first_person | third_person_back | third_person_front | pov)",
            "pane2Mode", "string", "For dual_preview: Pane 2 camera mode or auto",
            "focusedPane", "integer", "For dual_preview: focus pane slot (0 = Pane 1, 1 = Pane 2)"
        );
    }


    private static JsonObject storyboardSchema()
    {
        return MinecraftServerTools.schema(new String[] {},
            "id", "string", "Optional film ID to open first",
            "ticks", "array", "Explicit array of tick integers (max 16)",
            "start", "integer", "Start tick when ticks omitted (default 0)",
            "end", "integer", "End tick when ticks omitted (default 60)",
            "step", "integer", "Tick step when ticks omitted (default 15)",
            "cameraPov", "boolean", "Switch to CAMERA POV mode before capturing (default true)",
            "cellWidth", "integer", "Contact sheet cell width in px (120..640, default 320)"
        );
    }


    private static JsonObject handlePhysicsScene(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action");
        McpWorkspace ws = McpWorkspace.getDefault();
        ws.resolveOrOpenFilm(args);
        McpFilmController controller = ws.ensureController();
        Film film = ws.getActiveFilm();

        if ("status".equals(action))
        {
            return serializeSceneStatus(FilmScenes.getStatus(controller));
        }

        if ("invalidate".equals(action))
        {
            FilmScene scene = FilmScenes.get(controller);

            if (scene != null)
            {
                scene.invalidate();
            }

            JsonObject out = serializeSceneStatus(FilmScenes.getStatus(controller));
            out.addProperty("invalidated", scene != null);

            return out;
        }

        if ("rebuild".equals(action))
        {
            FilmScenes.onShutdown(controller);
            FilmScenes.onSetup(controller);
            FilmScenes.onTick(controller, ws.getCursor());

            JsonObject out = serializeSceneStatus(FilmScenes.getStatus(controller));
            out.addProperty("rebuilt", true);

            return out;
        }

        if ("step_to".equals(action))
        {
            int tick = MinecraftServerTools.requireInt(args, "tick");
            ws.seek(tick);

            return serializeSceneStatus(FilmScenes.getStatus(controller));
        }

        if ("bake".equals(action))
        {
            int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
            Replay replay = BbsClientTools.requireReplay(film, replayIndex);
            String formPath = BbsAnimationMcpTools.optionalString(args, "formPath");
            FilmScene scene = FilmScenes.get(controller);

            if (scene == null)
            {
                FilmScenes.onTick(controller, ws.getCursor());
                scene = FilmScenes.get(controller);
            }

            if (scene == null)
            {
                throw new IllegalStateException("No active physics scene for AI workspace film");
            }

            PhysicsBake.Result res = formPath != null && !formPath.isEmpty()
                ? scene.bake(replay, formPath)
                : scene.bake(replay);
            BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

            JsonObject out = new JsonObject();
            out.addProperty("baked", res != null);

            if (res != null)
            {
                out.addProperty("ticks", res.ticks());
                out.addProperty("keys", res.keys());
                out.addProperty("channels", res.channels());
            }

            out.addProperty("saved", true);

            return out;
        }

        throw new IllegalArgumentException("Unsupported physics_scene action: " + action);
    }


    private static JsonObject serializeSceneStatus(SceneStatus status)
    {
        JsonObject out = new JsonObject();
        out.addProperty("sceneCount", FilmScenes.getSceneCount());
        out.addProperty("active", status != null);

        if (status != null)
        {
            out.addProperty("filmTick", status.filmTick());
            out.addProperty("computed", status.computed());
            out.addProperty("end", status.end());
            out.addProperty("ready", status.ready());
            out.addProperty("waiting", status.waiting());
            out.addProperty("full", status.full());
            out.addProperty("lostAt", status.lostAt());
            out.addProperty("bodies", status.bodies());
            out.addProperty("ghosts", status.ghosts());
            out.addProperty("outside", status.outside());
            out.addProperty("lost", status.lost());
        }

        return out;
    }


    private static JsonObject physicsSceneSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "status | invalidate | rebuild | step_to | bake",
            "id", "string", "Optional film ID (defaults to active AI workspace film)",
            "tick", "integer", "Target tick for step_to",
            "replayIndex", "integer", "Replay index for bake",
            "formPath", "string", "Optional nested form path for bake"
        );
    }
}
