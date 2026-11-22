package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.mcp.tools.BbsClientTools;
import mchorse.bbs_mod.mcp.tools.BbsCommonTools;
import mchorse.bbs_mod.mcp.tools.MinecraftClientTools;
import mchorse.bbs_mod.mcp.tools.MinecraftServerTools;
import mchorse.bbs_mod.settings.values.core.ValueStableList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

public class McpToolRegistrationTest
{
    public static void main(String[] args)
    {
        McpToolRegistry registry = new McpToolRegistry();
        MinecraftServerTools.register(registry);
        MinecraftClientTools.register(registry);
        BbsCommonTools.register(registry);
        BbsClientTools.register(registry);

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

        System.out.println("McpToolRegistrationTest PASSED");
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
