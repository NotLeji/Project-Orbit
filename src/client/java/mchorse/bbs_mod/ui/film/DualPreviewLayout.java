package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.utils.Area;

/**
 * Pure layout and scheduling helpers for dual camera preview panes.
 */
public final class DualPreviewLayout
{
    public static final int PANE_GAP = 2;


    public static int clampSlot(int slot)
    {
        return slot == 1 ? 1 : 0;
    }


    /**
     * Computes the outer bounds of pane {@code slot} (0 or 1) inside {@code total}.
     * When {@code dual} is false, returns a copy of {@code total}.
     */
    public static Area getPaneBounds(Area total, boolean dual, boolean vertical, int slot, int gap)
    {
        Area result = new Area();

        result.copy(total);

        if (!dual)
        {
            return result;
        }

        int clampedSlot = clampSlot(slot);
        int safeGap = Math.max(0, gap);

        if (vertical)
        {
            int availableH = Math.max(2, total.h - safeGap);
            int topH = availableH / 2;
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
            int leftW = availableW / 2;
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
        if (primaryMode == UIFilmController.CAMERA_MODE_CAMERA || primaryMode == UIFilmController.CAMERA_MODE_POV)
        {
            return UIFilmController.CAMERA_MODE_ORBIT;
        }

        return UIFilmController.CAMERA_MODE_CAMERA;
    }


    /**
     * Resolves Pane 2's mode on dual-preview toggle: uses the complementary default on first
     * enable, and preserves the remembered mode for subsequent toggles in the same session.
     */
    public static int resolveSecondaryMode(int primaryMode, int rememberedSecondary, boolean configured)
    {
        return configured ? rememberedSecondary : defaultSecondaryMode(primaryMode);
    }


    private DualPreviewLayout()
    {}
}
