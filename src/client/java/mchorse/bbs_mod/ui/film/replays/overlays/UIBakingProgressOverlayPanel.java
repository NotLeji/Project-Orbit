package mchorse.bbs_mod.ui.film.replays.overlays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Non-modal progress overlay panel displaying keyframe baking percentage and status.
 */
public class UIBakingProgressOverlayPanel extends UIOverlayPanel
{
    private volatile float progress;
    private volatile String status = "";
    private volatile boolean finished;


    public UIBakingProgressOverlayPanel()
    {
        super(UIKeys.FILM_BAKING_PROGRESS);

        this.close.setVisible(false);

        UIElement bar = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                super.render(context);

                int x = this.area.x + 12;
                int y = this.area.y + 12;
                int w = this.area.w - 24;
                int h = 14;

                context.batcher.box(x, y, x + w, y + h, Colors.A50);
                context.batcher.outline(x, y, x + w, y + h, Colors.A100);

                int filled = (int) (w * Math.max(0.0F, Math.min(1.0F, UIBakingProgressOverlayPanel.this.progress)));
                int primary = BBSSettings.primaryColor(Colors.A100);

                if (filled > 0)
                {
                    context.batcher.box(x + 1, y + 1, x + filled - 1, y + h - 1, primary);
                }

                int textY = y + h + 8;
                int textW = context.batcher.getFont().getWidth(UIBakingProgressOverlayPanel.this.status);

                context.batcher.textShadow(UIBakingProgressOverlayPanel.this.status, this.area.mx() - textW / 2.0F, textY);
            }
        };

        bar.relative(this.content).xy(0, 0).w(1.0F).h(1.0F);
        this.content.add(bar);
    }


    /**
     * Updates the current progress ratio and status line text.
     */
    public void updateProgress(float progress, String status)
    {
        this.progress = progress;
        this.status = status;
    }


    /**
     * Marks the baking job finished so closing the overlay is permitted.
     */
    public void markFinished()
    {
        this.finished = true;
    }


    @Override
    public void close()
    {
        if (this.finished)
        {
            super.close();
        }
    }
}
