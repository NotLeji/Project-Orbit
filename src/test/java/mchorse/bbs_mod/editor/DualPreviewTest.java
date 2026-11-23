package mchorse.bbs_mod.editor;

import mchorse.bbs_mod.ui.film.DualPreviewLayout;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.utils.Area;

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

        System.out.println("DualPreviewTest passed");
    }


    private static void testSingleModeReturnsFullBounds()
    {
        Area total = new Area(10, 20, 800, 450);
        Area pane0 = DualPreviewLayout.getPaneBounds(total, false, false, 0, DualPreviewLayout.PANE_GAP);
        Area pane1 = DualPreviewLayout.getPaneBounds(total, false, true, 1, DualPreviewLayout.PANE_GAP);

        assertArea(pane0, 10, 20, 800, 450, "single pane 0");
        assertArea(pane1, 10, 20, 800, 450, "single pane 1");
    }


    private static void testHorizontalSplit()
    {
        Area total = new Area(10, 20, 801, 450);
        Area left = DualPreviewLayout.getPaneBounds(total, true, false, 0, 2);
        Area right = DualPreviewLayout.getPaneBounds(total, true, false, 1, 2);

        assertArea(left, 10, 20, 399, 450, "horizontal left");
        assertArea(right, 411, 20, 400, 450, "horizontal right");
        assertTrue(left.ex() + 2 == right.x, "horizontal gap must equal 2");
        assertTrue(right.ex() == total.ex(), "horizontal right edge must match total");
    }


    private static void testVerticalSplit()
    {
        Area total = new Area(0, 0, 640, 361);
        Area top = DualPreviewLayout.getPaneBounds(total, true, true, 0, 2);
        Area bottom = DualPreviewLayout.getPaneBounds(total, true, true, 1, 2);

        assertArea(top, 0, 0, 640, 179, "vertical top");
        assertArea(bottom, 0, 181, 640, 180, "vertical bottom");
        assertTrue(top.ey() + 2 == bottom.y, "vertical gap must equal 2");
        assertTrue(bottom.ey() == total.ey(), "vertical bottom edge must match total");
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
            DualPreviewLayout.defaultSecondaryMode(UIFilmController.CAMERA_MODE_CAMERA) == UIFilmController.CAMERA_MODE_ORBIT,
            "CAMERA defaults secondary to ORBIT"
        );
        assertTrue(
            DualPreviewLayout.defaultSecondaryMode(UIFilmController.CAMERA_MODE_POV) == UIFilmController.CAMERA_MODE_ORBIT,
            "POV defaults secondary to ORBIT"
        );
        assertTrue(
            DualPreviewLayout.defaultSecondaryMode(UIFilmController.CAMERA_MODE_ORBIT) == UIFilmController.CAMERA_MODE_CAMERA,
            "ORBIT defaults secondary to CAMERA"
        );
        assertTrue(
            DualPreviewLayout.defaultSecondaryMode(UIFilmController.CAMERA_MODE_FREE) == UIFilmController.CAMERA_MODE_CAMERA,
            "FREE defaults secondary to CAMERA"
        );
    }


    private static void testSecondaryModeSessionMemory()
    {
        assertTrue(
            DualPreviewLayout.resolveSecondaryMode(UIFilmController.CAMERA_MODE_CAMERA, UIFilmController.CAMERA_MODE_FREE, false)
                == UIFilmController.CAMERA_MODE_ORBIT,
            "unconfigured secondary picks default complementary mode"
        );
        assertTrue(
            DualPreviewLayout.resolveSecondaryMode(UIFilmController.CAMERA_MODE_CAMERA, UIFilmController.CAMERA_MODE_FREE, true)
                == UIFilmController.CAMERA_MODE_FREE,
            "configured secondary preserves remembered mode across toggles"
        );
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
