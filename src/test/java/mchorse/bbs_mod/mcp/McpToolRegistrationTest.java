package mchorse.bbs_mod.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePosition;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.PlacementBrush;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.lipsync.mcp.BbsLipSyncMcpTools;
import mchorse.bbs_mod.mcp.tools.BbsAnimationMcpTools;
import mchorse.bbs_mod.mcp.tools.BbsCameraVfxMcpTools;
import mchorse.bbs_mod.mcp.tools.BbsClientExtraTools;
import mchorse.bbs_mod.mcp.tools.BbsClientTools;
import mchorse.bbs_mod.mcp.tools.BbsCommonTools;
import mchorse.bbs_mod.mcp.tools.BbsDirectorClientTools;
import mchorse.bbs_mod.mcp.tools.BbsRigMorphMcpTools;
import mchorse.bbs_mod.mcp.tools.BbsSceneMcpTools;
import mchorse.bbs_mod.mcp.tools.McpAiPlayerTools;
import mchorse.bbs_mod.mcp.tools.McpAiVisionTools;
import mchorse.bbs_mod.mcp.tools.McpAiWorkspaceTools;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.mcp.tools.MinecraftClientTools;
import mchorse.bbs_mod.mcp.tools.MinecraftServerTools;
import mchorse.bbs_mod.mcp.tools.MinecraftWorldMcpTools;
import mchorse.bbs_mod.physics.chain.FormChain;
import mchorse.bbs_mod.physics.forms.FormBody;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.ragdoll.FormRagdoll;
import mchorse.bbs_mod.physics.structure.StructureDestruction;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.SettingsManager;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueStableList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.misc.ValueVector4f;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import org.joml.Vector4f;

import java.util.Set;

public class McpToolRegistrationTest
{
    public static void main(String[] args) throws Exception
    {
        McpToolRegistry registry = new McpToolRegistry();
        MinecraftServerTools.register(registry);
        McpAiPlayerTools.register(registry);
        MinecraftClientTools.register(registry);
        BbsCommonTools.register(registry);
        BbsRigMorphMcpTools.register(registry);
        BbsClientTools.register(registry);
        McpAiVisionTools.register(registry);
        McpAiWorkspaceTools.register(registry);

        assertAllRegisteredTools(registry);

        if (!BbsCommonTools.isProtectedMcpPath("mcp") || !BbsCommonTools.isProtectedMcpPath("mcp.token/"))
        {
            throw new AssertionError("Expected mcp and mcp.token/ to be protected");
        }

        CharacterKeyframes keyframes = new CharacterKeyframes("test");
        KeyframeChannel slotChannel = (KeyframeChannel) keyframes.get("selected_slot");
        int idx = BbsCommonTools.insertKeyframeValue(slotChannel, 10F, new JsonPrimitive(3));

        if (idx < 0 || !Integer.valueOf(3).equals(slotChannel.get(idx).getValue()))
        {
            throw new AssertionError("Expected Integer keyframe value 3 on selected_slot");
        }

        ValueStableList<ValueString> stableList = new ValueStableList<>("replays")
        {
            @Override
            protected ValueString create(String id)
            {
                return new ValueString(id, "");
            }
        };
        ValueString added = new ValueString("", "actor");
        stableList.add(added);

        if (added.getId() == null || added.getId().length() != 8)
        {
            throw new AssertionError("Expected 8-hex stable replayId, got: " + added.getId());
        }

        Clips camera = new Clips("camera", null);
        IdleClip clip = new IdleClip();
        clip.tick.set(0);
        clip.duration.set(240);
        camera.addClip(clip);

        if (camera.calculateDuration() != 240)
        {
            throw new AssertionError("Expected camera duration 240, got: " + camera.calculateDuration());
        }

        McpToolHelpers.setFilmBridge(null);
        McpToolHelpers.setClientAssetSupplier(null);
        McpToolHelpers.setClientModelBridge(null);
        McpToolHelpers.setClientBakeBridge(null);
        McpToolHelpers.setClientPhysicsBridge(null);
        McpToolHelpers.setClientRecordBridge(null);
        McpToolHelpers.setClientFormPreviewBridge(null);

        assertGuideCoverage(registry);
        assertNewToolBehaviors();
        assertUnifiedFilmBridgeResolution();

        System.out.println("McpToolRegistrationTest PASSED (25 consolidated tools)");
    }


    private static void assertAllRegisteredTools(McpToolRegistry registry)
    {
        /* Common Minecraft tools (3) */
        assertTool(registry, "mc_world", true);
        assertTool(registry, "mc_entity", true);
        assertTool(registry, "mc_command", true);

        /* AI Player & Recording tools (4) */
        assertTool(registry, "mc_ai", true);
        assertTool(registry, "mc_interact", true);
        assertTool(registry, "mc_inventory", true);
        assertTool(registry, "mc_record", true);

        /* BBS Unified Studio tools (16) */
        assertTool(registry, "bbs_film", true);
        assertTool(registry, "bbs_clip", true);
        assertTool(registry, "bbs_keyframe", true);
        assertTool(registry, "bbs_actor", true);
        assertTool(registry, "bbs_form", true);
        assertTool(registry, "bbs_pose", true);
        assertTool(registry, "bbs_physics", true);
        assertTool(registry, "bbs_light", true);
        assertTool(registry, "bbs_camera", true);
        assertTool(registry, "bbs_render", false);
        assertTool(registry, "bbs_playback", true);
        assertTool(registry, "bbs_export", true);
        assertTool(registry, "bbs_scene", true);
        assertTool(registry, "bbs_ui", true);
        assertTool(registry, "bbs_session", false);
        assertTool(registry, "bbs_batch", true);
        assertTool(registry, "bbs_lipsync", true);
        assertTool(registry, "bbs_model", true);

        if (registry.listTools().size() != 25)
        {
            throw new AssertionError("Expected 25 consolidated MCP tools, got: " + registry.listTools().size());
        }

        JsonObject actorProps = registry.get("bbs_actor").getInputSchema().getAsJsonObject("properties");
        JsonObject uiProps = registry.get("bbs_ui").getInputSchema().getAsJsonObject("properties");
        JsonObject lipsyncProps = registry.get("bbs_lipsync").getInputSchema().getAsJsonObject("properties");
        JsonObject modelProps = registry.get("bbs_model").getInputSchema().getAsJsonObject("properties");
        JsonObject formProps = registry.get("bbs_form").getInputSchema().getAsJsonObject("properties");
        JsonObject renderProps = registry.get("bbs_render").getInputSchema().getAsJsonObject("properties");

        if (!modelProps.has("ops") || !modelProps.getAsJsonObject("action").get("description").getAsString().contains("batch_edit"))
        {
            throw new AssertionError("Expected bbs_model schema to expose batch_edit and ops");
        }

        if (!formProps.has("targetIndices") || !formProps.getAsJsonObject("action").get("description").getAsString().contains("copy_to")
            || !formProps.getAsJsonObject("action").get("description").getAsString().contains("preview"))
        {
            throw new AssertionError("Expected bbs_form schema to expose copy_to, targetIndices, and preview");
        }

        if (!renderProps.getAsJsonObject("action").get("description").getAsString().contains("form_preview")
            || !renderProps.getAsJsonObject("action").get("description").getAsString().contains("model_preview"))
        {
            throw new AssertionError("Expected bbs_render schema to expose form_preview and model_preview");
        }

        if (!actorProps.has("brushMode") || !actorProps.getAsJsonObject("action").get("description").getAsString().contains("place"))
        {
            throw new AssertionError("Expected bbs_actor schema to expose place action and brushMode");
        }

        if (!uiProps.has("brushMode") || !uiProps.getAsJsonObject("action").get("description").getAsString().contains("placement"))
        {
            throw new AssertionError("Expected bbs_ui schema to expose placement action and brushMode");
        }

        JsonObject filmProps = registry.get("bbs_film").getInputSchema().getAsJsonObject("properties");

        if (!filmProps.has("ids") || !filmProps.has("newTab") || !filmProps.has("activeId") || !filmProps.has("replaceTabs"))
        {
            throw new AssertionError("Expected bbs_film schema to expose ids, newTab, activeId, and replaceTabs");
        }

        String uiActions = uiProps.getAsJsonObject("action").get("description").getAsString();

        if (!uiProps.has("ids") || !uiProps.has("index") || !uiActions.contains("tabs_list") || !uiActions.contains("tab_switch") || !uiActions.contains("tab_close"))
        {
            throw new AssertionError("Expected bbs_ui schema to expose ids, index, tabs_list, tab_switch, and tab_close");
        }

        if (!lipsyncProps.has("replayId") || !lipsyncProps.has("audioClip") || !lipsyncProps.has("modelSize")
            || !lipsyncProps.getAsJsonObject("action").get("description").getAsString().contains("generate_audio"))
        {
            throw new AssertionError("Expected bbs_lipsync schema to expose replayId, audioClip, modelSize, and generate_audio");
        }
    }


    private static void assertGuideCoverage(McpToolRegistry registry) throws Exception
    {
        McpTool sessionTool = registry.get("bbs_session");
        JsonObject guideReq = new JsonObject();
        guideReq.addProperty("action", "guide");
        JsonObject defaultRes = sessionTool.getHandler().handle(guideReq);
        String overview = defaultRes.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();

        if (!overview.contains("Mandatory 5-Phase Workflow"))
        {
            throw new AssertionError("Expected bbs_session guide default overview content");
        }

        StringBuilder allGuides = new StringBuilder();

        for (McpGuide.GuideEntry entry : McpGuide.getGuides())
        {
            JsonObject topicArgs = new JsonObject();
            topicArgs.addProperty("action", "guide");
            topicArgs.addProperty("topic", entry.id());
            String md = sessionTool.getHandler().handle(topicArgs)
                .getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();
            allGuides.append(md).append('\n');
        }

        String corpus = allGuides.toString();

        for (McpTool tool : registry.listTools())
        {
            if (!corpus.contains("`" + tool.getName() + "`"))
            {
                throw new AssertionError("Registered MCP tool missing from bundled McpGuide docs: " + tool.getName());
            }
        }

        boolean threw = false;

        try
        {
            JsonObject badArgs = new JsonObject();
            badArgs.addProperty("action", "guide");
            badArgs.addProperty("topic", "nonexistent_topic");
            sessionTool.getHandler().handle(badArgs);
        }
        catch (IllegalArgumentException expected)
        {
            threw = true;
        }

        if (!threw)
        {
            throw new AssertionError("Expected IllegalArgumentException for unknown bbs_session guide topic");
        }
    }


    private static void assertNewToolBehaviors()
    {
        /* ModelForm + PoseTransform + bone track (headless, no Bootstrap required) */
        ModelForm mf = new ModelForm();
        mf.model.set("steve");

        FormProperties props = new FormProperties("properties");
        KeyframeChannel boneTrack = props.getOrCreate(mf, TrackId.bone("", "right_arm"));
        PoseTransform pt = new PoseTransform();
        JsonObject poseJson = new JsonObject();
        JsonArray rot = new JsonArray();
        rot.add(90);
        rot.add(0);
        rot.add(0);
        poseJson.add("rotate", rot);
        BbsAnimationMcpTools.applyPoseTransform(pt, poseJson, true);
        boneTrack.insert(10F, pt);

        if (boneTrack.getKeyframes().size() != 1 || Math.abs(pt.rotate.x - (float) (Math.PI / 2D)) > 0.001F)
        {
            throw new AssertionError("Expected 1 bone track keyframe with 90deg -> pi/2 rad");
        }

        KeyframeChannel poseTrack = props.getOrCreate(mf, TrackId.property("", "pose"));
        Pose fullPose = new Pose();
        fullPose.getOrCreate("head").rotate.set(0.2F, 0F, 0F);
        poseTrack.insert(5F, fullPose);

        if (poseTrack.getKeyframes().size() != 1)
        {
            throw new AssertionError("Expected 1 full pose track keyframe");
        }

        /* Keyframe curve Bezier handles + shift */
        JsonObject curveArgs = new JsonObject();
        curveArgs.addProperty("interp", "bezier");
        curveArgs.addProperty("lx", 3F);
        curveArgs.addProperty("rx", 7F);
        BbsCameraVfxMcpTools.applyCurveInterpArgs(boneTrack.get(0), curveArgs);
        boneTrack.moveX(5F);

        if (!"bezier".equals(boneTrack.get(0).getInterpolation().getKey()) || boneTrack.get(0).lx != 3F || boneTrack.get(0).getTick() != 15F)
        {
            throw new AssertionError("Expected Bezier curve handles and shifted tick 15");
        }

        /* PathClip + Envelope */
        PathClip pathClip = new PathClip();
        pathClip.points.add(new Position(1F, 2F, 3F, 10F, 20F));
        pathClip.points.add(new Position(4F, 5F, 6F, 30F, 40F));
        pathClip.points.remove(1);
        JsonObject envArgs = new JsonObject();
        envArgs.addProperty("enabled", true);
        envArgs.addProperty("fadeIn", 15F);
        BbsCameraVfxMcpTools.applyEnvelopeArgs(pathClip.envelope, envArgs);

        if (!pathClip.envelope.enabled.get() || pathClip.envelope.fadeIn.get() != 15F || pathClip.points.size() != 1)
        {
            throw new AssertionError("Expected PathClip point and envelope updates");
        }

        /* SpotLightForm + PointLightForm + AreaLightForm + LightAir + LightToon */
        SpotLightForm light = new SpotLightForm();
        JsonObject lightArgs = new JsonObject();
        lightArgs.addProperty("intensity", 4.5F);
        lightArgs.addProperty("angle", 60F);
        JsonObject airObj = new JsonObject();
        airObj.addProperty("beam", 2F);
        lightArgs.add("air", airObj);
        JsonObject toonObj = new JsonObject();
        toonObj.addProperty("enabled", true);
        lightArgs.add("toon", toonObj);
        BbsSceneMcpTools.applyLightFormArgs(light, lightArgs);

        PointLightForm pointLight = new PointLightForm();
        JsonObject plArgs = new JsonObject();
        plArgs.addProperty("sourceRadius", 1.5F);
        BbsSceneMcpTools.applyLightFormArgs(pointLight, plArgs);

        AreaLightForm areaLight = new AreaLightForm();
        JsonObject alArgs = new JsonObject();
        alArgs.addProperty("width", 4F);
        alArgs.addProperty("height", 2F);
        BbsSceneMcpTools.applyLightFormArgs(areaLight, alArgs);

        if (light.intensity.get() != 4.5F || light.angle.get() != 60F || light.air.get().beam != 2F || !light.toon.get().enabled
            || pointLight.sourceRadius.get() != 1.5F || areaLight.width.get() != 4F)
        {
            throw new AssertionError("Expected LightForm / air / toon updates");
        }

        /* Physics form modifiers: FormBody, FormRagdoll, FormChain, StructureDestruction */
        PhysicsForms.setBody(mf, FormBody.added());
        FormRagdoll ragdoll = FormRagdoll.EMPTY.withEnabled(true);
        FormChain chain = new FormChain(true, Set.of("cape"), 0.5F, 0.2F, 1F, 1F, false, 0F, 45F);
        StructureForm sf = new StructureForm();
        StructureDestruction.setStrength(sf, 3.5F);

        if (!PhysicsForms.isSimulated(mf) || !ragdoll.enabled() || !chain.enabled() || StructureDestruction.strength(sf) != 3.5F)
        {
            throw new AssertionError("Expected physics FormBody, FormRagdoll, FormChain, and StructureDestruction updates");
        }

        /* Safety cap checks */
        boolean caughtBuildCap = false;

        try
        {
            MinecraftWorldMcpTools.validateBoxVolume(0, 0, 0, 100, 100, 100, MinecraftWorldMcpTools.MAX_BUILD_BLOCKS);
        }
        catch (IllegalArgumentException expected)
        {
            caughtBuildCap = true;
        }

        if (!caughtBuildCap)
        {
            throw new AssertionError("Expected volume cap rejection");
        }

        boolean caughtStoryboardCap = false;

        try
        {
            JsonObject sbArgs = new JsonObject();
            sbArgs.addProperty("start", 0);
            sbArgs.addProperty("end", 100);
            sbArgs.addProperty("step", 1);
            BbsDirectorClientTools.resolveStoryboardTicks(sbArgs);
        }
        catch (IllegalArgumentException expected)
        {
            caughtStoryboardCap = true;
        }

        if (!caughtStoryboardCap)
        {
            throw new AssertionError("Expected storyboard 16-frame cap rejection");
        }

        /* Dual preview / POV camera mode parsing */
        if (!"pov".equals(BbsClientExtraTools.povName(UIProjectController.CAMERA_MODE_POV))
            || BbsClientExtraTools.parseCameraMode(new JsonPrimitive("pov")) != UIProjectController.CAMERA_MODE_POV
            || BbsClientExtraTools.parseCameraMode(new JsonPrimitive(2)) != UIProjectController.CAMERA_MODE_ORBIT)
        {
            throw new AssertionError("Expected CAMERA_MODE_POV and numeric mode parsing support in BbsClientExtraTools");
        }

        /* Lip-sync model size parsing */
        if (BbsLipSyncMcpTools.parseModelSize(new JsonPrimitive("tiny")) != 0
            || BbsLipSyncMcpTools.parseModelSize(new JsonPrimitive("large-v3-turbo")) != 4
            || BbsLipSyncMcpTools.parseModelSize(new JsonPrimitive(2)) != 2)
        {
            throw new AssertionError("Expected BbsLipSyncMcpTools.parseModelSize to resolve string and numeric model sizes");
        }

        /* Multi-module MCP settings access for ClipsPanelSettings */
        SettingsManager settingsManager = new SettingsManager();
        settingsManager.modules.put("bbs", new Settings(Icons.SETTINGS, "bbs", null));

        ClipFactory clipFactory = new ClipFactory();
        clipFactory.register(Link.bbs("idle"), IdleClip.class, new ClipFactoryData(Icons.FRUSTUM, 0x159e64));
        clipFactory.register(Link.bbs("pov"), PovClip.class, new ClipFactoryData(Icons.VISIBLE, 0x55AAFF));
        SettingsBuilder clipsBuilder = new SettingsBuilder(Icons.FILM, ClipsPanelSettings.ID, null);
        ClipsPanelSettings.register(clipsBuilder, clipFactory);
        settingsManager.modules.put(ClipsPanelSettings.ID, clipsBuilder.getConfig());

        JsonObject setReq = new JsonObject();
        setReq.addProperty("path", "clips_panel.pov.fov");
        setReq.addProperty("value", "88.0");
        BbsCommonTools.setSettings(settingsManager, setReq);

        JsonObject getReq = new JsonObject();
        getReq.addProperty("path", "clips_panel.pov.fov");
        JsonObject getRes = BbsCommonTools.getSettings(settingsManager, getReq);

        if (!"clips_panel".equals(getRes.get("module").getAsString())
            || ((ValueFloat) clipsBuilder.getConfig().get("pov", "fov")).get() != 88.0F)
        {
            throw new AssertionError("Expected bbs_settings_set/get to update clips_panel.pov.fov");
        }

        JsonObject linkReq = new JsonObject();
        linkReq.addProperty("path", "clips_panel.pov.cursor_texture");
        linkReq.addProperty("value", "assets:textures/cursor.png");
        BbsCommonTools.setSettings(settingsManager, linkReq);

        if (!Link.assets("textures/cursor.png").equals(((ValueLink) clipsBuilder.getConfig().get("pov", "cursor_texture")).get()))
        {
            throw new AssertionError("Expected bbs_settings_set to update clips_panel.pov.cursor_texture");
        }

        linkReq.addProperty("value", "null");
        BbsCommonTools.setSettings(settingsManager, linkReq);

        if (((ValueLink) clipsBuilder.getConfig().get("pov", "cursor_texture")).get() != null)
        {
            throw new AssertionError("Expected bbs_settings_set null to clear ValueLink setting");
        }

        JsonObject cropReq = new JsonObject();
        cropReq.addProperty("path", "clips_panel.pov.cursor_crop");
        cropReq.addProperty("value", "[1f,2f,3f,4f]");
        BbsCommonTools.setSettings(settingsManager, cropReq);

        if (!new Vector4f(1F, 2F, 3F, 4F).equals(((ValueVector4f) clipsBuilder.getConfig().get("pov", "cursor_crop")).get()))
        {
            throw new AssertionError("Expected bbs_settings_set to update ValueVector4f crop");
        }

        JsonObject posReq = new JsonObject();
        posReq.addProperty("path", "clips_panel.idle.position");
        posReq.addProperty("value", "{point:{x:4d,y:68d,z:-2d},angle:{yaw:30f,pitch:10f,roll:0f,fov:60f}}");
        BbsCommonTools.setSettings(settingsManager, posReq);

        Position updatedIdlePos = ((ValuePosition) clipsBuilder.getConfig().get("idle", "position")).get();

        if (updatedIdlePos.point.x != 4D || updatedIdlePos.angle.yaw != 30F || updatedIdlePos.angle.fov != 60F)
        {
            throw new AssertionError("Expected bbs_settings_set to update clips_panel.idle.position ValuePosition");
        }

        if (PlacementBrush.Shape.fromName("circle") != PlacementBrush.Shape.CIRCLE
            || PlacementBrush.Shape.fromName("arc") != PlacementBrush.Shape.ARC
            || PlacementBrush.Shape.fromName("square") != PlacementBrush.Shape.SQUARE
            || PlacementBrush.Shape.fromName("spiral") != PlacementBrush.Shape.SPIRAL)
        {
            throw new AssertionError("Expected PlacementBrush.Shape.fromName to parse new brush shapes");
        }

        boolean badBrushThrew = false;

        try
        {
            PlacementBrush.Shape.fromName("invalid_brush");
        }
        catch (IllegalArgumentException expected)
        {
            badBrushThrew = true;
        }

        if (!badBrushThrew)
        {
            throw new AssertionError("Expected IllegalArgumentException for unknown PlacementBrush shape");
        }
    }


    private static void assertUnifiedFilmBridgeResolution()
    {
        boolean missingThrew = false;

        try
        {
            McpToolHelpers.loadFilmOrThrow("");
        }
        catch (IllegalArgumentException expected)
        {
            missingThrew = expected.getMessage().contains("Missing required film id");
        }

        if (!missingThrew)
        {
            throw new AssertionError("Expected loadFilmOrThrow(\"\") without bridge to throw Missing required film id");
        }

        String[] lastOpenedId = new String[] {""};

        McpToolHelpers.setFilmBridge(new McpToolHelpers.FilmBridge()
        {
            @Override
            public String getActiveFilmId()
            {
                return "live_sync_film";
            }


            @Override
            public Project getOpenFilm(String id)
            {
                lastOpenedId[0] = id;

                return null;
            }


            @Override
            public void onFilmMutated(String id, Project film)
            {}


            @Override
            public void onFilmOpened(String id, Project film, boolean openUi)
            {}


            @Override
            public void onFilmClosed(String id)
            {}


            @Override
            public void onFilmDeleted(String id)
            {}


            @Override
            public void onFilmRenamed(String oldId, String newId)
            {}
        });

        try
        {
            String active = McpToolHelpers.getFilmBridge().getActiveFilmId();
            McpToolHelpers.getFilmBridge().getOpenFilm(active);

            if (!"live_sync_film".equals(active) || !"live_sync_film".equals(lastOpenedId[0]))
            {
                throw new AssertionError("Expected FilmBridge active film routing to propagate live_sync_film");
            }
        }
        finally
        {
            McpToolHelpers.setFilmBridge(null);
        }
    }


    private static void assertTool(McpToolRegistry registry, String name, boolean expectedMutating)
    {
        McpTool tool = registry.get(name);

        if (tool == null)
        {
            throw new AssertionError("Missing tool: " + name);
        }

        if (tool.getDescription() == null || tool.getDescription().isEmpty())
        {
            throw new AssertionError("Empty description for tool: " + name);
        }

        if (tool.isMutating() != expectedMutating)
        {
            throw new AssertionError("Expected mutating=" + expectedMutating + " for " + name);
        }

        JsonObject schema = tool.getInputSchema();

        if (schema == null || !"object".equals(schema.get("type").getAsString()))
        {
            throw new AssertionError("Invalid schema for tool: " + name);
        }
    }
}
