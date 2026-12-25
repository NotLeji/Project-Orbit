package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;

/**
 * Pure layout and scheduling helpers for dual camera preview panes.
 */
public final class DualPreviewLayout
{
    public static final int PANE_GAP = 4;
    public static final float DEFAULT_SPLIT = 0.6F;
    public static final float MIN_SPLIT = 0.15F;
    public static final float MAX_SPLIT = 0.85F;


    public static int clampSlot(int slot)
    {
        return slot == 1 ? 1 : 0;
    }


    public static float clampSplit(float ratio)
    {
        return MathUtils.clamp(ratio, MIN_SPLIT, MAX_SPLIT);
    }


    /**
     * Computes the outer bounds of pane {@code slot} (0 = Camera 1 on Left/Top,
     * 1 = Camera 2 on Right/Bottom) inside {@code total}.
     * When {@code dual} is false, returns a copy of {@code total}.
     */
    public static Area getPaneBounds(Area total, boolean dual, boolean vertical, float splitRatio, int slot, int gap)
    {
        Area result = new Area();

        result.copy(total);

        if (!dual)
        {
            return result;
        }

        int clampedSlot = clampSlot(slot);
        float ratio = clampSplit(splitRatio);
        int safeGap = Math.max(0, gap);

        if (vertical)
        {
            int availableH = Math.max(2, total.h - safeGap);
            int topH = Math.max(1, Math.min(availableH - 1, Math.round(availableH * ratio)));
            int bottomH = availableH - topH;

            if (clampedSlot == 0)
            {
                result.set(total.x, total.y, total.w, topH);
            }
            else
            {
                result.set(total.x, total.y + topH + safeGap, total.w, bottomH);
            }
        }
        else
        {
            int availableW = Math.max(2, total.w - safeGap);
            int leftW = Math.max(1, Math.min(availableW - 1, Math.round(availableW * ratio)));
            int rightW = availableW - leftW;

            if (clampedSlot == 0)
            {
                result.set(total.x, total.y, leftW, total.h);
            }
            else
            {
                result.set(total.x + leftW + safeGap, total.y, rightW, total.h);
            }
        }

        return result;
    }


    /**
     * Computes the draggable splitter hit box between Pane 1 (Left/Top) and Pane 2 (Right/Bottom).
     */
    public static Area getSplitterBounds(Area total, boolean vertical, float splitRatio, int gap)
    {
        Area pane1 = getPaneBounds(total, true, vertical, splitRatio, 0, gap);
        int hit = Math.max(6, gap);
        Area splitter = new Area();

        if (vertical)
        {
            int center = pane1.ey() + gap / 2;

            splitter.set(total.x, center - hit / 2, total.w, hit);
        }
        else
        {
            int center = pane1.ex() + gap / 2;

            splitter.set(center - hit / 2, total.y, hit, total.h);
        }

        return splitter;
    }


    public static float computeSplitRatio(Area total, boolean vertical, int mouseX, int mouseY)
    {
        if (vertical)
        {
            if (total.h <= 0)
            {
                return DEFAULT_SPLIT;
            }

            return clampSplit((mouseY - total.y) / (float) total.h);
        }

        if (total.w <= 0)
        {
            return DEFAULT_SPLIT;
        }

        return clampSplit((mouseX - total.x) / (float) total.w);
    }


    /**
     * Advances the alternating render slot when dual preview is active;
     * forces slot 0 whenever dual preview is inactive (single view, export, F1 fullscreen).
     */
    public static int nextSlot(int currentSlot, boolean dualActive)
    {
        if (!dualActive)
        {
            return 0;
        }

        return currentSlot == 0 ? 1 : 0;
    }


    /**
     * Picks a complementary default camera mode for Pane 2 when first enabled.
     */
    public static int defaultSecondaryMode(int primaryMode)
    {
        if (primaryMode == UIProjectController.CAMERA_MODE_CAMERA || primaryMode == UIProjectController.CAMERA_MODE_POV)
        {
            return UIProjectController.CAMERA_MODE_ORBIT;
        }

        return UIProjectController.CAMERA_MODE_CAMERA;
    }


    /**
     * Resolves Pane 2's mode on dual-preview toggle: uses the complementary default on first
     * enable, and preserves the remembered mode for subsequent toggles in the same session.
     */
    public static int resolveSecondaryMode(int primaryMode, int rememberedSecondary, boolean configured)
    {
        return configured ? rememberedSecondary : defaultSecondaryMode(primaryMode);
    }


    /**
     * Returns true on the unfocused alternating dual-preview frame when the focused pane's
     * captured gizmo placement must be preserved instead of cleared at world render begin.
     */
    public static boolean shouldPreserveGizmoPlacement(boolean dualActive, int activeSlot, int focusedSlot, boolean covered)
    {
        return dualActive && !covered && clampSlot(activeSlot) != clampSlot(focusedSlot);
    }


    /**
     * Returns whether a replay's full-body form is hidden in the active pane because the other
     * dual-preview pane is currently displaying that replay in POV mode.
     */
    public static boolean shouldHideDualPovReplay(boolean dualActive, int otherMode, boolean clipHidesReplay, boolean current)
    {
        if (!dualActive)
        {
            return false;
        }

        if (otherMode == UIProjectController.CAMERA_MODE_CAMERA && clipHidesReplay)
        {
            return true;
        }

        return otherMode == UIProjectController.CAMERA_MODE_POV && current;
    }


    private DualPreviewLayout()
    {}
}
