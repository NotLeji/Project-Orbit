package mchorse.bbs_mod.editor;

import mchorse.bbs_mod.pov.hand.PovBodyPartGizmoDrag;
import mchorse.bbs_mod.pov.hand.PovHandMatrices;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.ui.film.DualPreviewLayout;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.utils.Area;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Headless checks for dual camera preview layout, slot alternation, and default mode pairing.
 */
public final class DualPreviewTest
{
    public static void main(String[] args)
    {
        testSingleModeReturnsFullBounds();
        testHorizontalSplit();
        testVerticalSplit();
        testAlternatingSlotSchedule();
        testDefaultSecondaryMode();
        testSecondaryModeSessionMemory();
        testGizmoPlacementPreservation();
        testDualPovReplayHiding();
        testWorldSpacePovGizmoTransform();

        System.out.println("DualPreviewTest passed");
    }


    private static void testSingleModeReturnsFullBounds()
    {
        Area total = new Area(10, 20, 800, 450);
        Area pane0 = DualPreviewLayout.getPaneBounds(total, false, false, DualPreviewLayout.DEFAULT_SPLIT, 0, DualPreviewLayout.PANE_GAP);
        Area pane1 = DualPreviewLayout.getPaneBounds(total, false, true, DualPreviewLayout.DEFAULT_SPLIT, 1, DualPreviewLayout.PANE_GAP);

        assertArea(pane0, 10, 20, 800, 450, "single pane 0");
        assertArea(pane1, 10, 20, 800, 450, "single pane 1");
    }


    private static void testHorizontalSplit()
    {
        Area total = new Area(10, 20, 804, 450);
        Area pane1Left = DualPreviewLayout.getPaneBounds(total, true, false, 0.6F, 0, 4);
        Area pane2Right = DualPreviewLayout.getPaneBounds(total, true, false, 0.6F, 1, 4);

        assertArea(pane1Left, 10, 20, 480, 450, "horizontal pane 1 (left)");
        assertArea(pane2Right, 494, 20, 320, 450, "horizontal pane 2 (right)");
        assertTrue(pane1Left.ex() + 4 == pane2Right.x, "horizontal gap must equal 4");
        assertTrue(pane2Right.ex() == total.ex(), "horizontal right edge must match total");

        float clampedLow = DualPreviewLayout.computeSplitRatio(total, false, 0, 0);
        float clampedHigh = DualPreviewLayout.computeSplitRatio(total, false, 2000, 0);

        assertTrue(Math.abs(clampedLow - DualPreviewLayout.MIN_SPLIT) < 1e-4F, "split min clamp");
        assertTrue(Math.abs(clampedHigh - DualPreviewLayout.MAX_SPLIT) < 1e-4F, "split max clamp");
    }


    private static void testVerticalSplit()
    {
        Area total = new Area(0, 0, 640, 364);
        Area pane1Top = DualPreviewLayout.getPaneBounds(total, true, true, 0.5F, 0, 4);
        Area pane2Bottom = DualPreviewLayout.getPaneBounds(total, true, true, 0.5F, 1, 4);

        assertArea(pane1Top, 0, 0, 640, 180, "vertical pane 1 (top)");
        assertArea(pane2Bottom, 0, 184, 640, 180, "vertical pane 2 (bottom)");
        assertTrue(pane1Top.ey() + 4 == pane2Bottom.y, "vertical gap must equal 4");
        assertTrue(pane2Bottom.ey() == total.ey(), "vertical bottom edge must match total");
    }


    private static void testAlternatingSlotSchedule()
    {
        int slot = 0;

        slot = DualPreviewLayout.nextSlot(slot, true);
        assertTrue(slot == 1, "active 0 -> 1");
        slot = DualPreviewLayout.nextSlot(slot, true);
        assertTrue(slot == 0, "active 1 -> 0");
        slot = DualPreviewLayout.nextSlot(slot, true);
        assertTrue(slot == 1, "active 0 -> 1 again");
        slot = DualPreviewLayout.nextSlot(slot, false);
        assertTrue(slot == 0, "inactive forces slot 0");
    }


    private static void testDefaultSecondaryMode()
    {
        assertTrue(
            DualPreviewLayout.defaultSecondaryMode(UIProjectController.CAMERA_MODE_CAMERA) == UIProjectController.CAMERA_MODE_ORBIT,
            "CAMERA defaults secondary to ORBIT"
        );
        assertTrue(
            DualPreviewLayout.defaultSecondaryMode(UIProjectController.CAMERA_MODE_POV) == UIProjectController.CAMERA_MODE_ORBIT,
            "POV defaults secondary to ORBIT"
        );
        assertTrue(
            DualPreviewLayout.defaultSecondaryMode(UIProjectController.CAMERA_MODE_ORBIT) == UIProjectController.CAMERA_MODE_CAMERA,
            "ORBIT defaults secondary to CAMERA"
        );
        assertTrue(
            DualPreviewLayout.defaultSecondaryMode(UIProjectController.CAMERA_MODE_FREE) == UIProjectController.CAMERA_MODE_CAMERA,
            "FREE defaults secondary to CAMERA"
        );
    }


    private static void testSecondaryModeSessionMemory()
    {
        assertTrue(
            DualPreviewLayout.resolveSecondaryMode(UIProjectController.CAMERA_MODE_CAMERA, UIProjectController.CAMERA_MODE_FREE, false)
                == UIProjectController.CAMERA_MODE_ORBIT,
            "unconfigured secondary picks default complementary mode"
        );
        assertTrue(
            DualPreviewLayout.resolveSecondaryMode(UIProjectController.CAMERA_MODE_CAMERA, UIProjectController.CAMERA_MODE_FREE, true)
                == UIProjectController.CAMERA_MODE_FREE,
            "configured secondary preserves remembered mode across toggles"
        );
    }


    private static void testGizmoPlacementPreservation()
    {
        assertTrue(
            DualPreviewLayout.shouldPreserveGizmoPlacement(true, 1, 0, false),
            "unfocused slot 1 preserves slot 0 gizmo placement"
        );
        assertTrue(
            DualPreviewLayout.shouldPreserveGizmoPlacement(true, 0, 1, false),
            "unfocused slot 0 preserves slot 1 gizmo placement"
        );
        assertTrue(
            !DualPreviewLayout.shouldPreserveGizmoPlacement(true, 0, 0, false),
            "focused slot 0 clears gizmo placement before recapture"
        );
        assertTrue(
            !DualPreviewLayout.shouldPreserveGizmoPlacement(true, 1, 1, false),
            "focused slot 1 clears gizmo placement before recapture"
        );
        assertTrue(
            !DualPreviewLayout.shouldPreserveGizmoPlacement(true, 1, 0, true),
            "covered film panel (form palette open) clears gizmo placement every frame"
        );
        assertTrue(
            !DualPreviewLayout.shouldPreserveGizmoPlacement(false, 1, 0, false),
            "single preview clears gizmo placement every frame"
        );
    }


    private static void testDualPovReplayHiding()
    {
        assertTrue(
            DualPreviewLayout.shouldHideDualPovReplay(true, UIProjectController.CAMERA_MODE_CAMERA, true, false),
            "other pane in camera mode with active POV clip hides that replay in camera 2"
        );
        assertTrue(
            !DualPreviewLayout.shouldHideDualPovReplay(true, UIProjectController.CAMERA_MODE_CAMERA, false, true),
            "other pane in camera mode without active POV clip keeps replay visible"
        );
        assertTrue(
            DualPreviewLayout.shouldHideDualPovReplay(true, UIProjectController.CAMERA_MODE_POV, false, true),
            "other pane in POV mode hides selected replay in camera 2"
        );
        assertTrue(
            !DualPreviewLayout.shouldHideDualPovReplay(true, UIProjectController.CAMERA_MODE_POV, false, false),
            "other pane in POV mode keeps non-selected replay visible"
        );
        assertTrue(
            !DualPreviewLayout.shouldHideDualPovReplay(true, UIProjectController.CAMERA_MODE_ORBIT, true, true),
            "other pane in orbit mode does not hide replay even if POV clip exists on timeline"
        );
        assertTrue(
            !DualPreviewLayout.shouldHideDualPovReplay(false, UIProjectController.CAMERA_MODE_CAMERA, true, true),
            "single preview never triggers dual POV hiding"
        );
    }


    private static void testWorldSpacePovGizmoTransform()
    {
        Matrix4f local = new Matrix4f().translate(0F, 0F, -1F);

        assertTrue(
            PovBodyPartGizmoDrag.transformToDragSpace(null, local) == local,
            "null eye rotation preserves screen-space POV matrix unchanged"
        );

        /* Yaw 0 looks along +Z in Minecraft; eye-local -Z maps to world +Z. */
        Matrix4f yaw0 = PovHandRenderer.createEyeRotation(0F, 0F);
        Vector3f forward0 = PovBodyPartGizmoDrag.transformToDragSpace(yaw0, local).getTranslation(new Vector3f());

        assertTrue(
            Math.abs(forward0.x) < 1e-4F && Math.abs(forward0.y) < 1e-4F && Math.abs(forward0.z - 1F) < 1e-4F,
            "yaw 0 maps eye-local forward (-Z) to world +Z"
        );

        /* Yaw 90 looks along -X in Minecraft; eye-local -Z maps to world -X. */
        Matrix4f yaw90 = PovHandRenderer.createEyeRotation(90F, 0F);
        Vector3f forward90 = PovBodyPartGizmoDrag.transformToDragSpace(yaw90, local).getTranslation(new Vector3f());

        assertTrue(
            Math.abs(forward90.x + 1F) < 1e-4F && Math.abs(forward90.y) < 1e-4F && Math.abs(forward90.z) < 1e-4F,
            "yaw 90 maps eye-local forward (-Z) to world -X"
        );

        /* World-space PovHandMatrices convert back to exact eye-local space for drag samplers. */
        Matrix4f base = new Matrix4f().translate(3F, 1.62F, -5F).mul(yaw90);
        Matrix4f eyeLocal = new Matrix4f().translate(0.4F, -0.5F, -0.7F);
        Matrix4f worldCombined = new Matrix4f(base).mul(eyeLocal);

        PovHandMatrices.clear();
        PovHandMatrices.setCameraRoot(base);
        PovHandMatrices.putFull("right_arm", worldCombined);
        PovHandMatrices.convertToEyeLocal(base);

        Vector3f recovered = PovHandMatrices.getFull("right_arm").getTranslation(new Vector3f());

        assertTrue(
            Math.abs(recovered.x - 0.4F) < 1e-4F
                && Math.abs(recovered.y + 0.5F) < 1e-4F
                && Math.abs(recovered.z + 0.7F) < 1e-4F,
            "convertToEyeLocal recovers exact eye-local bone translation"
        );
        PovHandMatrices.clear();
    }


    private static void assertArea(Area area, int x, int y, int w, int h, String label)
    {
        if (area.x != x || area.y != y || area.w != w || area.h != h)
        {
            throw new AssertionError(label + ": expected (" + x + "," + y + "," + w + "," + h + ") got ("
                + area.x + "," + area.y + "," + area.w + "," + area.h + ")");
        }
    }


    private static void assertTrue(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
