package mchorse.bbs_mod.ui.video;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * Told when the export is about to ask for a hardware encoder this host cannot provide: offers
 * rendering with the CPU instead, which is the only way that export is going to finish.
 */
public class UIGpuCodecWarningOverlayPanel extends UIMessageOverlayPanel
{
    public UIButton cpuRender;
    public UIButton cancel;
    public UIElement bar;

    public UIGpuCodecWarningOverlayPanel(String gpuName, String codecName, Runnable onRenderWithCpu)
    {
        super(
            UIKeys.VIDEO_GPU_UNSUPPORTED_TITLE,
            UIKeys.VIDEO_GPU_UNSUPPORTED_MESSAGE.format(IKey.raw(gpuName), IKey.raw(codecName))
        );

        this.cpuRender = new UIButton(UIKeys.VIDEO_GPU_RENDER_CPU, (b) ->
        {
            this.close();

            if (onRenderWithCpu != null)
            {
                onRenderWithCpu.run();
            }
        });

        this.cancel = new UIButton(UIKeys.VIDEO_GPU_CANCEL, (b) -> this.close());

        this.cpuRender.w(110);
        this.cancel.w(80);

        this.bar = UI.row(this.cpuRender, this.cancel);
        this.bar.relative(this.content).x(0.5F).y(1F, -10).w(200).anchor(0.5F, 1F);
        this.content.add(this.bar);

        this.bottom = this.bar;
    }
}
