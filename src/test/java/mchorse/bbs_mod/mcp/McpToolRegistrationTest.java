package mchorse.bbs_mod.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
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
import mchorse.bbs_mod.settings.values.core.ValueStableList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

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

        ReplayKeyframes keyframes = new ReplayKeyframes("test");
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

        BbsCommonTools.setFilmBridge(null);
        BbsSceneMcpTools.setClientAssetSupplier(null);

        assertGuideCoverage(registry);
        assertNewToolBehaviors();

        System.out.println("McpToolRegistrationTest PASSED (94 tools)");
    }


    private static void assertAllRegisteredTools(McpToolRegistry registry)
    {
        assertTool(registry, "mc_get_status", false);
        assertTool(registry, "mc_run_command", true);
        assertTool(registry, "mc_get_block", false);
        assertTool(registry, "mc_set_block", true);
        assertTool(registry, "mc_list_entities", false);
        assertTool(registry, "mc_spawn_entity", true);
        assertTool(registry, "mc_modify_entity", true);
        assertTool(registry, "mc_teleport_player", true);
        assertTool(registry, "mc_get_logs", false);
        assertTool(registry, "mc_set_time", true);
        assertTool(registry, "mc_set_weather", true);
        assertTool(registry, "mc_player_hide", true);

        assertTool(registry, "bbs_film_list", false);
        assertTool(registry, "bbs_film_get", false);
        assertTool(registry, "bbs_film_create", true);
        assertTool(registry, "bbs_film_save", true);
        assertTool(registry, "bbs_film_delete", true);
        assertTool(registry, "bbs_film_duplicate", true);
        assertTool(registry, "bbs_film_rename", true);
        assertTool(registry, "bbs_film_playback", true);
        assertTool(registry, "bbs_film_export", true);
        assertTool(registry, "bbs_film_export_status", false);
        assertTool(registry, "bbs_export_cancel", true);
        assertTool(registry, "bbs_film_export_queue", true);
        assertTool(registry, "bbs_camera_get", false);
        assertTool(registry, "bbs_camera_set_mode", true);
        assertTool(registry, "bbs_camera_preview", true);
        assertTool(registry, "bbs_camera_set_clip", true);
        assertTool(registry, "bbs_camera_add_clip", true);
        assertTool(registry, "bbs_camera_remove_clip", true);
        assertTool(registry, "bbs_camera_clip_keyframe", true);
        assertTool(registry, "bbs_replay_list", false);
        assertTool(registry, "bbs_replay_add", true);
        assertTool(registry, "bbs_replay_remove", true);
        assertTool(registry, "bbs_replay_duplicate", true);
        assertTool(registry, "bbs_replay_set", true);
        assertTool(registry, "bbs_replay_actions", true);
        assertTool(registry, "bbs_pov_actions", true);
        assertTool(registry, "bbs_replay_add_keyframe", true);
        assertTool(registry, "bbs_keyframes_add_bulk", true);
        assertTool(registry, "bbs_keyframe_list", false);
        assertTool(registry, "bbs_keyframe_delete", true);
        assertTool(registry, "bbs_replay_bake", true);
        assertTool(registry, "bbs_form_list_models", false);
        assertTool(registry, "bbs_model_search", false);
        assertTool(registry, "bbs_form_inspect", false);
        assertTool(registry, "bbs_form_set_property", true);
        assertTool(registry, "bbs_form_set", true);
        assertTool(registry, "bbs_form_duplicate", true);
        assertTool(registry, "bbs_audio_list", false);
        assertTool(registry, "bbs_audio_add", true);
        assertTool(registry, "bbs_audio_remove", true);
        assertTool(registry, "bbs_lezylight_list", false);
        assertTool(registry, "bbs_lezylight_set", true);
        assertTool(registry, "bbs_physics_action", true);
        assertTool(registry, "bbs_settings_get", false);
        assertTool(registry, "bbs_settings_set", true);
        assertTool(registry, "bbs_screenshot", false);
        assertTool(registry, "bbs_ui_state", false);
        assertTool(registry, "bbs_ui_open_dashboard", true);
        assertTool(registry, "bbs_session_status", false);
        assertTool(registry, "bbs_batch", true);
        assertTool(registry, "bbs_script", true);

        /* Phase 1: animation, pose, body parts, model inspect */
        assertTool(registry, "bbs_film_summary", false);
        assertTool(registry, "bbs_form_types", false);
        assertTool(registry, "bbs_pose", true);
        assertTool(registry, "bbs_form_property_keyframe", true);
        assertTool(registry, "bbs_body_parts", true);
        assertTool(registry, "bbs_model_inspect", false);

        /* Phase 2: camera paths, curves, screen VFX, viewport, storyboard */
        assertTool(registry, "bbs_camera_clip_types", false);
        assertTool(registry, "bbs_camera_path", true);
        assertTool(registry, "bbs_clip_envelope", true);
        assertTool(registry, "bbs_keyframe_curve", true);
        assertTool(registry, "bbs_screen_fx", true);
        assertTool(registry, "bbs_viewport_camera", true);
        assertTool(registry, "bbs_storyboard_preview", false);

        /* Phase 3: LezyLight scene, physics form & scene */
        assertTool(registry, "bbs_light_scene", true);
        assertTool(registry, "bbs_physics_form", true);
        assertTool(registry, "bbs_physics_scene", true);

        /* Phase 4: world build/scan, ModelBlocks, structures */
        assertTool(registry, "mc_world_build", true);
        assertTool(registry, "mc_world_scan", false);
        assertTool(registry, "bbs_model_block", true);
        assertTool(registry, "bbs_structure", true);

        /* Phase 5: asset discovery, video export settings */
        assertTool(registry, "bbs_assets_list", false);
        assertTool(registry, "bbs_video_settings", true);

        /* Phase 1 & 2 AI player + vision tools */
        assertTool(registry, "mc_ai_player", true);
        assertTool(registry, "mc_ai_interact", true);
        assertTool(registry, "mc_ai_inventory", true);
        assertTool(registry, "mc_ai_vision", false);
        assertTool(registry, "mc_ai_sight", false);
        assertTool(registry, "bbs_ai_workspace", true);
        assertTool(registry, "bbs_ik_constraints", true);
        assertTool(registry, "bbs_morph", true);
        assertTool(registry, "bbs_guide", false);

        if (registry.listTools().size() != 94)
        {
            throw new AssertionError("Expected 94 registered MCP tools, got: " + registry.listTools().size());
        }
    }


    private static void assertGuideCoverage(McpToolRegistry registry) throws Exception
    {
        McpTool guideTool = registry.get("bbs_guide");
        JsonObject defaultRes = guideTool.getHandler().handle(new JsonObject());
        String overview = defaultRes.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();

        if (!overview.contains("Mandatory 5-Phase Workflow"))
        {
            throw new AssertionError("Expected bbs_guide default overview content");
        }

        StringBuilder allGuides = new StringBuilder();

        for (McpGuide.GuideEntry entry : McpGuide.getGuides())
        {
            JsonObject topicArgs = new JsonObject();
            topicArgs.addProperty("topic", entry.id());
            String md = guideTool.getHandler().handle(topicArgs)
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
            badArgs.addProperty("topic", "nonexistent_topic");
            guideTool.getHandler().handle(badArgs);
        }
        catch (IllegalArgumentException expected)
        {
            threw = true;
        }

        if (!threw)
        {
            throw new AssertionError("Expected IllegalArgumentException for unknown bbs_guide topic");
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
        if (!"pov".equals(BbsClientExtraTools.povName(UIFilmController.CAMERA_MODE_POV))
            || BbsClientExtraTools.parseCameraMode(new JsonPrimitive("pov")) != UIFilmController.CAMERA_MODE_POV
            || BbsClientExtraTools.parseCameraMode(new JsonPrimitive(2)) != UIFilmController.CAMERA_MODE_ORBIT)
        {
            throw new AssertionError("Expected CAMERA_MODE_POV and numeric mode parsing support in BbsClientExtraTools");
        }

        /* Multi-module MCP settings access for ClipsPanelSettings */
        SettingsManager settingsManager = new SettingsManager();
        settingsManager.modules.put("bbs", new Settings(Icons.SETTINGS, "bbs", null));

        ClipFactory clipFactory = new ClipFactory();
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
