package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.mcp.tools.McpAiVisionTools;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpOffscreenVideoExporter;
import mchorse.bbs_mod.mcp.vision.McpSightQuery;
import mchorse.bbs_mod.mcp.vision.McpTextVision;
import mchorse.bbs_mod.mcp.vision.McpVisionFramebuffer;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Headless unit tests for Phase 2 camera pose clamping, 3D-to-2D sight projection, and vision tool registration.
 */
public class McpVisionMathTest
{
    public static void main(String[] args)
    {
        testCameraPoseClamping();
        testLookVectors();
        testScreenProjection();
        testPhase2ToolRegistrations();
        testAbgrToBgrPacking();
        testEvenExportDimensions();
        testTextVisionMath();

        System.out.println("McpVisionMathTest PASSED");
    }


    private static void testCameraPoseClamping()
    {
        McpCameraPose tiny = new McpCameraPose(0D, 64D, 0D, 0F, 0F, 0F, 2F, 50, 40, "free", "", 0, true, true, true);

        if (tiny.getWidth() != 160 || tiny.getHeight() != 90 || tiny.getFov() != 10F)
        {
            throw new AssertionError("Expected lower bounds 160x90 fov=10, got: " + tiny.getWidth() + "x" + tiny.getHeight() + " fov=" + tiny.getFov());
        }

        McpCameraPose huge = new McpCameraPose(0D, 64D, 0D, 0F, 0F, 0F, 220F, 4096, 2160, "free", "", 0, true, true, true);

        if (huge.getWidth() != 1920 || huge.getHeight() != 1080 || huge.getFov() != 150F)
        {
            throw new AssertionError("Expected upper bounds 1920x1080 fov=150, got: " + huge.getWidth() + "x" + huge.getHeight() + " fov=" + huge.getFov());
        }
    }


    private static void testLookVectors()
    {
        Vector3d south = McpSightQuery.computeLookVector(0F, 0F);

        if (Math.abs(south.x) > 1e-5 || Math.abs(south.y) > 1e-5 || Math.abs(south.z - 1D) > 1e-5)
        {
            throw new AssertionError("Expected yaw=0 pitch=0 -> (0,0,1), got: " + south);
        }

        Vector3d east = McpSightQuery.computeLookVector(-90F, 0F);

        if (Math.abs(east.x - 1D) > 1e-5 || Math.abs(east.y) > 1e-5 || Math.abs(east.z) > 1e-5)
        {
            throw new AssertionError("Expected yaw=-90 pitch=0 -> (1,0,0), got: " + east);
        }

        Vector3d down = McpSightQuery.computeLookVector(0F, 90F);

        if (Math.abs(down.x) > 1e-5 || Math.abs(down.y + 1D) > 1e-5 || Math.abs(down.z) > 1e-5)
        {
            throw new AssertionError("Expected yaw=0 pitch=90 -> (0,-1,0), got: " + down);
        }
    }


    private static void testScreenProjection()
    {
        McpCameraPose pose = new McpCameraPose(0D, 0D, 0D, 0F, 0F, 0F, 90F, 1000, 1000, "free", "", 0, true, true, true);

        McpSightQuery.ProjectedPoint center = McpSightQuery.projectPoint(pose, 0D, 0D, 10D);

        if (!center.inFront() || !center.inFrame() || Math.abs(center.u() - 0.5D) > 1e-4 || Math.abs(center.v() - 0.5D) > 1e-4)
        {
            throw new AssertionError("Expected center point at (0.5, 0.5), got: " + center);
        }

        McpSightQuery.ProjectedPoint behind = McpSightQuery.projectPoint(pose, 0D, 0D, -5D);

        if (behind.inFront() || behind.inFrame())
        {
            throw new AssertionError("Expected behind point not inFront/inFrame, got: " + behind);
        }

        /* Facing +Z with 90deg FOV and 1:1 aspect: right edge at z=10 is x=-10 (West) */
        McpSightQuery.ProjectedPoint rightMid = McpSightQuery.projectPoint(pose, -5D, 0D, 10D);

        if (!rightMid.inFront() || !rightMid.inFrame() || Math.abs(rightMid.u() - 0.75D) > 1e-3 || Math.abs(rightMid.v() - 0.5D) > 1e-3)
        {
            throw new AssertionError("Expected point at (-5,0,10) to project to u=0.75 v=0.5, got: " + rightMid);
        }

        McpSightQuery.ProjectedBounds box = McpSightQuery.projectBox(pose, -2D, -2D, 8D, 2D, 2D, 12D);

        if (!box.visible() || box.uMin() < 0D || box.uMax() > 1D || box.vMin() < 0D || box.vMax() > 1D || box.uMin() >= box.uMax())
        {
            throw new AssertionError("Expected valid in-frame bounds, got: " + box);
        }
    }


    private static void testPhase2ToolRegistrations()
    {
        McpToolRegistry registry = new McpToolRegistry();
        McpAiVisionTools.register(registry);

        for (String name : new String[] {"bbs_render"})
        {
            McpTool tool = registry.get(name);

            if (tool == null || tool.isMutating() || tool.getInputSchema() == null)
            {
                throw new AssertionError("Invalid registration for " + name);
            }
        }

        JsonObject omitted = new JsonObject();
        omitted.addProperty("source", "film_camera");
        omitted.addProperty("id", "demo");

        if (McpAiVisionTools.buildPoseFromArgs(omitted).getTick() != -1)
        {
            throw new AssertionError("Expected omitted tick in buildPoseFromArgs to default to -1");
        }

        JsonObject explicitZero = new JsonObject();
        explicitZero.addProperty("source", "film_camera");
        explicitZero.addProperty("id", "demo");
        explicitZero.addProperty("tick", 0);

        if (McpAiVisionTools.buildPoseFromArgs(explicitZero).getTick() != 0)
        {
            throw new AssertionError("Expected explicit tick=0 in buildPoseFromArgs to remain 0");
        }
    }


    private static void testAbgrToBgrPacking()
    {
        byte[] bgr = McpVisionFramebuffer.abgrToBgr(new int[] {0xFF112233}, 1, 1);

        if (bgr.length != 3 || bgr[0] != 0x11 || bgr[1] != 0x22 || bgr[2] != 0x33)
        {
            throw new AssertionError("Expected BGR order [0x11, 0x22, 0x33], got: " + bgr[0] + ", " + bgr[1] + ", " + bgr[2]);
        }
    }


    private static void testEvenExportDimensions()
    {
        int[] odd = McpOffscreenVideoExporter.clampEvenDimensions(855, 481);

        if (odd[0] != 854 || odd[1] != 480)
        {
            throw new AssertionError("Expected 854x480 for 855x481, got: " + odd[0] + "x" + odd[1]);
        }

        int[] tiny = McpOffscreenVideoExporter.clampEvenDimensions(101, 51);

        if (tiny[0] != 160 || tiny[1] != 90)
        {
            throw new AssertionError("Expected clamped 160x90, got: " + tiny[0] + "x" + tiny[1]);
        }
    }


    private static void testTextVisionMath()
    {
        JsonObject empty = new JsonObject();

        if (!McpTextVision.FORMAT_IMAGE.equals(McpTextVision.parseFormat(empty)))
        {
            throw new AssertionError("Expected default format to be image");
        }

        for (String fmt : new String[] {"text", "ascii", "emoji", "hybrid"})
        {
            JsonObject arg = new JsonObject();
            arg.addProperty("format", fmt);

            if (!fmt.equals(McpTextVision.parseFormat(arg)) || !McpTextVision.isTextFormat(arg))
            {
                throw new AssertionError("Expected text format parsed cleanly: " + fmt);
            }
        }

        boolean rejectedInvalid = false;

        try
        {
            JsonObject bad = new JsonObject();
            bad.addProperty("format", "bmp");
            McpTextVision.parseFormat(bad);
        }
        catch (IllegalArgumentException e)
        {
            rejectedInvalid = true;
        }

        if (!rejectedInvalid)
        {
            throw new AssertionError("Expected invalid format to throw IllegalArgumentException");
        }

        McpCameraPose pose = new McpCameraPose(0D, 64D, 0D, 0F, 0F, 0F, 90F, 800, 400, "free", "", 0, true, true, true);
        Vector3d centerRay = McpTextVision.computeGridRay(pose, 10, 5, 21, 11);
        Vector3d expectedForward = McpSightQuery.computeLookVector(0F, 0F);

        if (centerRay.distance(expectedForward) > 1E-4D)
        {
            throw new AssertionError("Expected center grid ray to match look vector, got: " + centerRay);
        }

        Vector3d leftRay = McpTextVision.computeGridRay(pose, 0, 5, 21, 11);
        Vector3d rightRay = McpTextVision.computeGridRay(pose, 20, 5, 21, 11);

        if (Math.abs(leftRay.x + rightRay.x) > 1E-4D || Math.abs(leftRay.z - rightRay.z) > 1E-4D)
        {
            throw new AssertionError("Expected symmetric left/right grid rays, got: " + leftRay + " vs " + rightRay);
        }

        if (!"\u2B1B".equals(McpTextVision.classifyBlockEmoji("minecraft:obsidian")))
        {
            throw new AssertionError("Expected obsidian emoji to be black square");
        }

        if (!"\uD83C\uDF3F".equals(McpTextVision.classifyBlockEmoji("minecraft:grass_block")))
        {
            throw new AssertionError("Expected grass_block emoji to be herb");
        }

        Map<String, Character> symbols = McpTextVision.assignAsciiSymbols(Arrays.asList(
            "sky", "minecraft:obsidian", "minecraft:oak_planks", "minecraft:oak_log"
        ));

        if (symbols.get("sky") != ' ' || symbols.get("minecraft:obsidian") != 'O')
        {
            throw new AssertionError("Expected sky=' ' and obsidian='O', got: " + symbols);
        }

        if (symbols.get("minecraft:oak_planks").equals(symbols.get("minecraft:oak_log")))
        {
            throw new AssertionError("Expected distinct ASCII symbols for distinct blocks: " + symbols);
        }

        Vector3f center = new Vector3f(0F, 1F, 0F);
        McpCameraPose studioPose = McpTextVision.buildStudioCameraPose(center, 4F, 45F, -35F, 20F, 24, 12);
        McpSightQuery.ProjectedPoint projectedCenter = McpSightQuery.projectPoint(studioPose, center.x, center.y, center.z);

        if (!projectedCenter.inFrame() || Math.abs(projectedCenter.u() - 0.5D) > 1E-3D || Math.abs(projectedCenter.v() - 0.5D) > 1E-3D)
        {
            throw new AssertionError("Expected studio camera to aim directly at center, got: " + projectedCenter);
        }

        Vector3f[] boxCorners = new Vector3f[] {
            new Vector3f(-0.3F, 0.5F, -0.3F), new Vector3f(0.3F, 0.5F, -0.3F),
            new Vector3f(-0.3F, 1.5F, -0.3F), new Vector3f(0.3F, 1.5F, -0.3F),
            new Vector3f(-0.3F, 0.5F, 0.3F), new Vector3f(0.3F, 0.5F, 0.3F),
            new Vector3f(-0.3F, 1.5F, 0.3F), new Vector3f(0.3F, 1.5F, 0.3F)
        };
        List<McpTextVision.ProjectedCube> cubes = List.of(new McpTextVision.ProjectedCube("body", 0, boxCorners, false));
        List<McpTextVision.ProjectedBone> bones = List.of(
            new McpTextVision.ProjectedBone("root", "", 0D, 0.5D, 0D),
            new McpTextVision.ProjectedBone("head", "root", 0D, 1.5D, 0D)
        );
        JsonObject canvas = McpTextVision.renderProjectedStudioCanvas(studioPose, cubes, bones, McpTextVision.FORMAT_HYBRID, 24, 12);

        if (!canvas.has("ascii") || !canvas.has("emoji") || !canvas.get("ascii").getAsString().contains("@"))
        {
            throw new AssertionError("Expected hybrid studio canvas with ASCII, Emoji, and bone pivot marker '@'");
        }

        if (canvas.getAsJsonArray("bones").size() != 2 || !canvas.getAsJsonObject("asciiLegend").has("B"))
        {
            throw new AssertionError("Expected 2 projected bones and body cube legend entry: " + canvas);
        }
    }
}
