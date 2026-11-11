package mchorse.bbs_mod.ui.perf;

/**
 * Pure predicate for skipping the world render behind an opaque dashboard: the world is skipped
 * ONLY while the dashboard covers the window with a solid colour (no background image and a tint
 * alpha of 1) — if the tint is translucent, a background image is set, or the panel does not match,
 * the world MUST keep rendering because it is still visible.
 */
public final class UIWorldSkip
{
    public static boolean shouldSkip(boolean screenOpen, boolean dashboardActive, boolean panelNeedsBackground, float tintAlpha)
    {
        return screenOpen && dashboardActive && panelNeedsBackground && tintAlpha >= 1F;
    }


    private UIWorldSkip()
    {}
}
