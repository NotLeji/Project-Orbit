package mchorse.bbs_mod.ui.film.overlays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;

/**
 * Draws framing safe areas and aspect ratio guidelines over the film preview.
 */
public class UIFrameOverlays
{
    public static void renderOverlays(Batcher2D batcher, Area area)
    {
        if (area == null || area.w <= 0 || area.h <= 0)
        {
            return;
        }

        int color = BBSSettings.guidesColor.get();
        boolean showLabels = BBSSettings.guidesShowLabels.get();

        if (BBSSettings.guidesActionSafe.get())
        {
            renderActionSafe(batcher, area, color, showLabels);
        }

        if (BBSSettings.guidesTitleSafe.get())
        {
            renderTitleSafe(batcher, area, color, showLabels);
        }

        if (BBSSettings.guidesVertical.get())
        {
            renderVertical(batcher, area, color, showLabels);
        }

        if (BBSSettings.guidesCinematic.get())
        {
            renderCinematic(batcher, area, color, showLabels);
        }
    }


    public static void renderActionSafe(Batcher2D batcher, Area area, int color)
    {
        renderActionSafe(batcher, area, color, BBSSettings.guidesShowLabels.get());
    }


    public static void renderActionSafe(Batcher2D batcher, Area area, int color, boolean showLabels)
    {
        float asX = area.x + area.w * 0.05F;
        float asY = area.y + area.h * 0.05F;
        float asW = area.w * 0.90F;
        float asH = area.h * 0.90F;

        batcher.outline(asX, asY, asX + asW, asY + asH, color);

        if (showLabels)
        {
            batcher.text("90% Action", asX + 4, asY + 4, color);
        }
    }


    public static void renderTitleSafe(Batcher2D batcher, Area area, int color)
    {
        renderTitleSafe(batcher, area, color, BBSSettings.guidesShowLabels.get());
    }


    public static void renderTitleSafe(Batcher2D batcher, Area area, int color, boolean showLabels)
    {
        float tsX = area.x + area.w * 0.10F;
        float tsY = area.y + area.h * 0.10F;
        float tsW = area.w * 0.80F;
        float tsH = area.h * 0.80F;

        batcher.outline(tsX, tsY, tsX + tsW, tsY + tsH, color);

        if (showLabels)
        {
            batcher.text("80% Title", tsX + 4, tsY + 4, color);
        }
    }


    public static void renderVertical(Batcher2D batcher, Area area, int color)
    {
        renderVertical(batcher, area, color, BBSSettings.guidesShowLabels.get());
    }


    public static void renderVertical(Batcher2D batcher, Area area, int color, boolean showLabels)
    {
        float vertW = area.h * (9F / 16F);

        if (vertW < area.w)
        {
            float vertX = area.mx() - vertW / 2F;

            batcher.outline(vertX, area.y, vertX + vertW, area.ey(), color);

            if (showLabels)
            {
                batcher.text("9:16", vertX + 4, area.y + 4, color);
            }
        }
    }


    public static void renderCinematic(Batcher2D batcher, Area area, int color)
    {
        renderCinematic(batcher, area, color, BBSSettings.guidesShowLabels.get());
    }


    public static void renderCinematic(Batcher2D batcher, Area area, int color, boolean showLabels)
    {
        float scopeH = area.w / 2.39F;

        if (scopeH < area.h)
        {
            float scopeY = area.my() - scopeH / 2F;

            batcher.outline(area.x, scopeY, area.ex(), scopeY + scopeH, color);

            if (showLabels)
            {
                batcher.text("2.39:1", area.x + 4, scopeY + 4, color);
            }
        }
    }
}
