package mchorse.bbs_mod.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.actions.ActionManager;
import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.ik.BoneIKIO;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.mcp.agent.McpActorRecorder;
import mchorse.bbs_mod.mcp.agent.McpAgentConfig;
import mchorse.bbs_mod.mcp.tools.BbsClientTools;
import mchorse.bbs_mod.mcp.tools.BbsRigMorphMcpTools;
import mchorse.bbs_mod.mcp.ui.McpHudBadge;
import mchorse.bbs_mod.mcp.vision.McpOffscreenVideoExporter;

import java.util.Arrays;
import java.util.List;

/**
 * Headless tests for Phase 4 actor recording, IK/constraints/morph tools, offscreen video export, and HUD badge.
 */
public class McpActorRecorderTest
{
    public static void main(String[] args)
    {
        testKeyframeEmission();
        testIkAndConstraintEditing();
        testMorphUserGuard();
        testOffscreenExporterArgs();
        testHudBadgeFormatting();
        testPhase4ToolRegistrations();
        testClientToolSchemasSynced();
        testActionManagerAndSleepFilterHelpers();

        System.out.println("McpActorRecorderTest PASSED");
    }


    private static void testKeyframeEmission()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("test");
        McpActorRecorder.recordSample(keyframes, 10, 5D, 64D, -3D, 45F, -10F, 40F, 0.1D, 0D, -0.1D, true, false, true);

        if (Math.abs(keyframes.x.interpolate(10) - 5D) > 1e-4
            || Math.abs(keyframes.y.interpolate(10) - 64D) > 1e-4
            || Math.abs(keyframes.z.interpolate(10) + 3D) > 1e-4
            || Math.abs(keyframes.yaw.interpolate(10) - 45D) > 1e-4
            || Math.abs(keyframes.sneaking.interpolate(10) - 1D) > 1e-4
            || Math.abs(keyframes.sprinting.interpolate(10)) > 1e-4
            || Math.abs(keyframes.grounded.interpolate(10) - 1D) > 1e-4)
        {
            throw new AssertionError("Unexpected recorded keyframe values at tick 10");
        }
    }


    private static void testIkAndConstraintEditing()
    {
        ModelForm mf = new ModelForm();
        mf.model.set("steve");

        JsonObject ikArgs = new JsonObject();
        ikArgs.addProperty("bone", "right_arm");
        ikArgs.addProperty("target", "target_hand");
        ikArgs.addProperty("chainLength", 2);
        ikArgs.addProperty("weight", 0.8D);
        BbsRigMorphMcpTools.applyIkSet(mf, ikArgs);

        MapType ikData = BoneIKIO.write(mf.bones);

        if (!ikData.has("chains") || !ikData.getMap("chains").has("right_arm"))
        {
            throw new AssertionError("Expected IK chain on right_arm");
        }

        BbsRigMorphMcpTools.applyIkRemove(mf, "right_arm");
        MapType clearedIk = BoneIKIO.write(mf.bones);

        if (clearedIk.has("chains") && clearedIk.getMap("chains").has("right_arm"))
        {
            throw new AssertionError("Expected IK chain removed from right_arm");
        }

        JsonObject cArgs = new JsonObject();
        cArgs.addProperty("bone", "head");
        JsonArray min = new JsonArray();
        min.add(-30F);
        min.add(-45F);
        min.add(-15F);
        JsonArray max = new JsonArray();
        max.add(30F);
        max.add(45F);
        max.add(15F);
        cArgs.add("min", min);
        cArgs.add("max", max);
        BbsRigMorphMcpTools.applyConstraintSet(mf, cArgs);

        BoneConstraint c = mf.bones.getOrCreate("head").constraints.get();

        if (!c.isActive() || Math.abs(c.maxY - 45F) > 1e-4)
        {
            throw new AssertionError("Expected active constraint on head with maxY=45");
        }

        BbsRigMorphMcpTools.applyConstraintRemove(mf, "head");

        if (mf.bones.getOrCreate("head").constraints.get().isActive())
        {
            throw new AssertionError("Expected constraint cleared on head");
        }
    }


    private static void testMorphUserGuard()
    {
        boolean rejected = false;

        try
        {
            BbsRigMorphMcpTools.assertMorphTargetAllowed("user", false);
        }
        catch (IllegalStateException expected)
        {
            rejected = expected.getMessage().contains("mcpAllowUserControl");
        }

        if (!rejected)
        {
            throw new AssertionError("Expected user morph target to be rejected when mcpAllowUserControl=false");
        }

        BbsRigMorphMcpTools.assertMorphTargetAllowed("ai", false);
        BbsRigMorphMcpTools.assertMorphTargetAllowed("user", true);
    }


    private static void testOffscreenExporterArgs()
    {
        List<String> args = McpOffscreenVideoExporter.buildFfmpegArgs(
            "ffmpeg",
            "-f rawvideo -pix_fmt rgb24 -s %WIDTH%x%HEIGHT% -r %FPS% -i - -vf %FILTERS% %NAME%.mp4",
            1280,
            720,
            60F,
            "ai_take"
        );

        if (!"ffmpeg".equals(args.get(0)) || !args.contains("1280x720") || !args.contains("60.0") || !args.contains("ai_take.mp4") || !args.contains("null"))
        {
            throw new AssertionError("Unexpected FFmpeg arguments: " + args);
        }
    }


    private static void testHudBadgeFormatting()
    {
        String active = McpHudBadge.formatBadgeText("[BBS AI]", false, false, 0F, true, "intro", "mc_ai_vision");
        String paused = McpHudBadge.formatBadgeText("[BBS AI]", true, false, 0F, false, "", "");
        String exporting = McpHudBadge.formatBadgeText("[BBS AI]", false, true, 0.42F, true, "intro", "");

        if (!active.contains("ACTIVE") || !active.contains("intro") || !active.contains("mc_ai_vision"))
        {
            throw new AssertionError("Unexpected active badge text: " + active);
        }

        if (!paused.contains("PAUSED"))
        {
            throw new AssertionError("Unexpected paused badge text: " + paused);
        }

        if (!exporting.contains("EXPORTING 42%"))
        {
            throw new AssertionError("Unexpected exporting badge text: " + exporting);
        }
    }


    private static void testPhase4ToolRegistrations()
    {
        McpToolRegistry registry = new McpToolRegistry();
        BbsRigMorphMcpTools.register(registry);

        for (String name : new String[] {"bbs_ik_constraints", "bbs_morph"})
        {
            McpTool tool = registry.get(name);

            if (tool == null || !tool.isMutating() || tool.getInputSchema() == null)
            {
                throw new AssertionError("Invalid registration for " + name);
            }
        }
    }


    private static void testClientToolSchemasSynced()
    {
        McpToolRegistry registry = new McpToolRegistry();
        BbsClientTools.register(registry);

        JsonObject storyboardProps = registry.get("bbs_storyboard_preview").getInputSchema().getAsJsonObject("properties");

        if (storyboardProps.has("settleMs"))
        {
            throw new AssertionError("bbs_storyboard_preview schema still advertises removed settleMs parameter");
        }

        for (String name : new String[] {"bbs_viewport_camera", "bbs_camera_set_mode", "bbs_film_export", "bbs_film_playback", "bbs_film_export_queue"})
        {
            JsonObject props = registry.get(name).getInputSchema().getAsJsonObject("properties");

            if (!props.has("target"))
            {
                throw new AssertionError(name + " schema must expose target parameter");
            }
        }

        for (String name : new String[] {"bbs_viewport_camera", "bbs_form_inspect", "bbs_form_set_property", "bbs_form_set", "bbs_form_duplicate", "bbs_replay_bake", "bbs_physics_scene"})
        {
            JsonObject props = registry.get(name).getInputSchema().getAsJsonObject("properties");

            if (!props.has("id"))
            {
                throw new AssertionError(name + " schema must expose optional id parameter");
            }
        }
    }


    private static void testActionManagerAndSleepFilterHelpers()
    {
        if (ActionManager.isReplayAttackSource(null) || ActionManager.isRecordablePlayer(null))
        {
            throw new AssertionError("Null attack source and null entity must return false");
        }

        ActionManager manager = new ActionManager();
        manager.tick();

        List<String> players = Arrays.asList("Steve", "[BBS AI]", "Alex");
        List<String> filtered = McpAgentConfig.filterOut(players, "[BBS AI]"::equals);

        if (!Arrays.asList("Steve", "Alex").equals(filtered))
        {
            throw new AssertionError("Expected [Steve, Alex], got: " + filtered);
        }

        List<String> noAgent = Arrays.asList("Steve", "Alex");

        if (McpAgentConfig.filterOut(noAgent, "[BBS AI]"::equals) != noAgent)
        {
            throw new AssertionError("Expected zero-copy identity return when no agent present");
        }
    }
}
