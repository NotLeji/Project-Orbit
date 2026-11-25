package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.mcp.tools.BbsClientExtraTools;
import mchorse.bbs_mod.mcp.tools.McpAiWorkspaceTools;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.workspace.McpFilmController;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.utils.clips.Clips;

/**
 * Headless unit tests for Phase 3 isolated AI workspace, camera evaluation, and UI guardrails.
 */
public class McpWorkspaceTest
{
    public static void main(String[] args)
    {
        testWorkspaceStateTransitions();
        testFilmCameraEvaluation();
        testUserUiGuard();
        testPhase3ToolRegistration();
        testQueueExportTargetResolution();
        testPausedControllerSubTickEvaluation();

        System.out.println("McpWorkspaceTest PASSED");
    }


    private static void testWorkspaceStateTransitions()
    {
        McpWorkspace workspace = new McpWorkspace();
        workspace.setFreeCamera(10D, 70D, -20D, 45F, -15F, 5F, 65F);

        if (!"free".equals(workspace.getCameraMode()) || workspace.getFreeX() != 10D || workspace.getFreeYaw() != 45F)
        {
            throw new AssertionError("Expected free camera state on McpWorkspace");
        }

        workspace.seek(25);
        workspace.play();

        if (workspace.getCursor() != 25 || !workspace.isPlaying())
        {
            throw new AssertionError("Expected cursor=25 and playing=true");
        }

        workspace.pause();

        if (workspace.isPlaying())
        {
            throw new AssertionError("Expected playing=false after pause");
        }

        workspace.setOrbitCamera(1D, 2D, 3D, 90F, 30F, 12D);

        if (!"orbit".equals(workspace.getCameraMode()) || workspace.getOrbitDistance() != 12D)
        {
            throw new AssertionError("Expected orbit mode with distance=12");
        }
    }


    private static void testFilmCameraEvaluation()
    {
        Clips camera = new Clips("camera", null);
        IdleClip clip = new IdleClip();
        clip.tick.set(0);
        clip.duration.set(100);
        clip.position.get().point.set(12D, 68D, -4D);
        clip.position.get().angle.set(30F, -10F, 5F, 55F);
        camera.addClip(clip);

        McpCameraPose pose = McpWorkspace.evaluateCameraClipsPose(camera, "test_ai_film", 20, 0F, 854, 480, true, false, null);

        if (Math.abs(pose.getX() - 12D) > 0.01D
            || Math.abs(pose.getY() - 68D) > 0.01D
            || Math.abs(pose.getZ() + 4D) > 0.01D
            || Math.abs(pose.getYaw() - 30F) > 0.01F
            || Math.abs(pose.getPitch() + 10F) > 0.01F
            || Math.abs(pose.getRoll() - 5F) > 0.01F
            || Math.abs(pose.getFov() - 55F) > 0.01F)
        {
            throw new AssertionError("Unexpected evaluated film camera pose: "
                + pose.getX() + "," + pose.getY() + "," + pose.getZ()
                + " yaw=" + pose.getYaw() + " pitch=" + pose.getPitch() + " roll=" + pose.getRoll() + " fov=" + pose.getFov());
        }
    }


    private static void testUserUiGuard()
    {
        boolean rejected = false;

        try
        {
            McpWorkspace.assertUserUiAllowed("bbs_ui_open_dashboard", false);
        }
        catch (IllegalStateException expected)
        {
            rejected = expected.getMessage().contains("mcpAllowUserControl");
        }

        if (!rejected)
        {
            throw new AssertionError("Expected user UI control to be rejected when mcpAllowUserControl=false");
        }

        McpWorkspace.assertUserUiAllowed("bbs_ui_open_dashboard", true);
    }


    private static void testPhase3ToolRegistration()
    {
        McpToolRegistry registry = new McpToolRegistry();
        McpAiWorkspaceTools.register(registry);

        McpTool tool = registry.get("bbs_ai_workspace");

        if (tool == null || !tool.isMutating() || tool.getInputSchema() == null)
        {
            throw new AssertionError("Invalid registration for bbs_ai_workspace");
        }

        JsonObject props = tool.getInputSchema().getAsJsonObject("properties");

        if (!props.has("action"))
        {
            throw new AssertionError("Expected action property on bbs_ai_workspace");
        }
    }


    private static void testQueueExportTargetResolution()
    {
        if (!"ai_workspace".equals(BbsClientExtraTools.resolveQueueExportTarget(new JsonObject(), true)))
        {
            throw new AssertionError("Queue export without target must default to ai_workspace even when user control is enabled");
        }

        JsonObject userTarget = new JsonObject();
        userTarget.addProperty("target", "user_ui");

        if (!"user_ui".equals(BbsClientExtraTools.resolveQueueExportTarget(userTarget, true)))
        {
            throw new AssertionError("Explicit user_ui target should resolve to user_ui when allowed");
        }

        boolean rejected = false;

        try
        {
            BbsClientExtraTools.resolveQueueExportTarget(userTarget, false);
        }
        catch (IllegalStateException expected)
        {
            rejected = expected.getMessage().contains("mcpAllowUserControl");
        }

        if (!rejected)
        {
            throw new AssertionError("Expected user_ui queue export to reject when mcpAllowUserControl=false");
        }
    }


    private static void testPausedControllerSubTickEvaluation()
    {
        if (Math.abs(McpFilmController.evaluateReplayTick(2, 0.5F) - 2.5F) > 1e-5F)
        {
            throw new AssertionError("Expected fractional replay tick evaluation 2.5");
        }
    }
}
