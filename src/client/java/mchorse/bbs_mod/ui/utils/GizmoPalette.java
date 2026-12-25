package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Central color resolver for gizmo handles, planar squares, rotation rings,
 * hover highlights, silhouette outlines, and subtle directional face shading.
 */
public final class GizmoPalette
{
    public static final int DEFAULT = 0;
    public static final int DEUTERANOPIA = 1;
    public static final int PROTANOPIA = 2;
    public static final int TRITANOPIA = 3;
    public static final int HIGH_CONTRAST = 4;

    private static final int[][] AXIS_COLORS = {
        /* Default (Axiom-tuned vivid RGB) */
        {0xFFFF3B4E, 0xFF38D858, 0xFF3B8BFF},
        /* Deuteranopia (Okabe-Ito colorblind-safe) */
        {0xFFD55E00, 0xFFF0E442, 0xFF0072B2},
        /* Protanopia (high-contrast amber / sky / deep blue) */
        {0xFFE69F00, 0xFF56B4E9, 0xFF0072B2},
        /* Tritanopia (red / cyan / magenta) */
        {0xFFE53935, 0xFF00ACC1, 0xFFEC407A},
        /* High-Contrast */
        {0xFFFF2D55, 0xFF00FF66, 0xFF00B7FF}
    };

    private static final int[] OUTLINE_COLORS = {
        0xFF141418,
        0xFF101014,
        0xFF101014,
        0xFF101014,
        0xFF000000
    };

    private static final int[] HOVER_COLORS = {
        0xFFFFE066,
        0xFFFFFFFF,
        0xFFFFFFFF,
        0xFFFFFFFF,
        0xFFFFFF00
    };

    private static final float LIGHT_X = 0.42F;
    private static final float LIGHT_Y = 0.78F;
    private static final float LIGHT_Z = 0.46F;


    /**
     * Returns the active palette index clamped to the defined range.
     */
    public static int paletteIndex()
    {
        if (BBSSettings.gizmoColorblind == null || !BBSSettings.gizmoColorblind.get())
        {
            return DEFAULT;
        }

        if (BBSSettings.gizmoPalette == null)
        {
            return DEFAULT;
        }

        int value = BBSSettings.gizmoPalette.get();

        if (value < 0 || value >= AXIS_COLORS.length)
        {
            return DEFAULT;
        }

        return value;
    }


    /**
     * Returns the ARGB color for {@code axis} using the active palette.
     */
    public static int axisColor(Axis axis)
    {
        return axisColor(axis, paletteIndex());
    }


    /**
     * Returns the ARGB color for {@code axis} under the specified {@code palette}.
     */
    public static int axisColor(Axis axis, int palette)
    {
        int safe = palette >= 0 && palette < AXIS_COLORS.length ? palette : DEFAULT;

        if (axis == Axis.X)
        {
            return AXIS_COLORS[safe][0];
        }

        if (axis == Axis.Y)
        {
            return AXIS_COLORS[safe][1];
        }

        return AXIS_COLORS[safe][2];
    }


    /**
     * Returns the planar handle color corresponding to the plane's normal axis
     * (XY uses Z, XZ uses Y, ZY uses X).
     */
    public static int planeColor(Axis normalAxis)
    {
        return Colors.setA(axisColor(normalAxis), 0.45F);
    }


    /**
     * Returns the solid border color for a planar handle square.
     */
    public static int planeBorderColor(Axis normalAxis)
    {
        return Colors.setA(axisColor(normalAxis), 0.95F);
    }


    /**
     * Returns the silhouette outline ARGB color for the active palette.
     */
    public static int outlineColor()
    {
        return OUTLINE_COLORS[paletteIndex()];
    }


    /**
     * Returns the hover highlight ARGB color for the active palette.
     */
    public static int hoverColor()
    {
        return HOVER_COLORS[paletteIndex()];
    }


    /**
     * Adjusts {@code argb} for hover brightening or inactive-axis dimming during a drag.
     */
    public static int resolveHandleColor(int argb, boolean hovered, boolean dimmed)
    {
        if (hovered)
        {
            return Colors.setA(Colors.lerp(argb, hoverColor(), 0.45F), Colors.getA(argb));
        }

        if (dimmed)
        {
            return Colors.setA(Colors.lerp(argb, 0xFF28282E, 0.55F), Colors.getA(argb) * 0.55F);
        }

        return argb;
    }


    /**
     * Computes a subtle directional shading multiplier for a unit face normal.
     */
    public static float shadeFactor(float nx, float ny, float nz)
    {
        float dot = nx * LIGHT_X + ny * LIGHT_Y + nz * LIGHT_Z;

        return 0.78F + (dot * 0.5F + 0.5F) * 0.27F;
    }


    /**
     * Returns whether the dark silhouette outline pass is enabled.
     */
    public static boolean isOutlineEnabled()
    {
        return BBSSettings.gizmoOutline == null || BBSSettings.gizmoOutline.get();
    }


    /**
     * Returns whether screen-space X/Y/Z axis tip labels are enabled.
     */
    public static boolean isAxisLabelsEnabled()
    {
        return BBSSettings.gizmoAxisLabels == null || BBSSettings.gizmoAxisLabels.get();
    }


    private GizmoPalette()
    {}
}
