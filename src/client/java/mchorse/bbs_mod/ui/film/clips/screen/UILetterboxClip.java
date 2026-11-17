package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.AspectRatioPreset;
import mchorse.bbs_mod.camera.clips.screen.LetterboxClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Arrays;

/**
 * Editor panel for {@link LetterboxClip}.
 */
public class UILetterboxClip extends UIKeyframedScreenClip<LetterboxClip>
{
    public UITrackpad height;
    public UITrackpad width;
    public UITrackpad smoothness;
    public UIColor color;
    public UIChoiceButton<AspectRatioPreset> aspectPreset;
    public UITrackpad rotation;
    public UITrackpad zoom;
    public UITrackpad offsetX;
    public UITrackpad offsetY;


    public UILetterboxClip(LetterboxClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected KeyframeChannel<?>[] getKeyframeChannels()
    {
        return this.clip.channels;
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "letterbox_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.aspectPreset = this.bind(new UIChoiceButton<>(
            Arrays.asList(AspectRatioPreset.values()),
            (p) -> Icons.FULLSCREEN,
            (p) -> IKey.raw(p.getLabel())
        ).callback((p) ->
        {
            this.editor.editMultiple(this.clip.aspectPreset, (v) -> v.set(p.ordinal()));

            if (p != AspectRatioPreset.CUSTOM)
            {
                this.clip.applyAspectRatioPreset(this.currentCanvasRatio());
                this.editor.editMultiple(this.clip.height, (h) -> h.set(this.clip.height.get()));
                this.editor.editMultiple(this.clip.width, (w) -> w.set(this.clip.width.get()));
                this.height.setValue(this.clip.height.get());
                this.width.setValue(this.clip.width.get());
            }

            this.aspectPreset.setValue(p);
        }), () ->
        {
            int presetIndex = this.clip.aspectPreset.get();
            AspectRatioPreset[] presets = AspectRatioPreset.values();

            if (presetIndex >= 0 && presetIndex < presets.length)
            {
                this.aspectPreset.setValue(presets[presetIndex]);
            }
            else
            {
                this.aspectPreset.setValue(AspectRatioPreset.CUSTOM);
            }
        });
        this.aspectPreset.tooltip(IKey.raw("Aspect ratio presets (Scope, Flat, HD, Custom, etc.)"));

        this.height = this.bind(new UITrackpad((v) ->
        {
            this.editor.editMultiple(this.clip.height, (d) -> d.set(v));
            this.editor.editMultiple(this.clip.aspectPreset, (a) -> a.set(AspectRatioPreset.CUSTOM.ordinal()));
            this.aspectPreset.setValue(AspectRatioPreset.CUSTOM);
        }).limit(0D, 1.5D).values(0.01D, 0.05D, 0.1D), () -> this.height.setValue(this.clip.height.get()));
        this.height.tooltip(IKey.raw("Bar thickness (0.48 = standard 2.39:1 cinema scope)"));

        this.width = this.bind(new UITrackpad((v) ->
        {
            this.editor.editMultiple(this.clip.width, (d) -> d.set(v));
            this.editor.editMultiple(this.clip.aspectPreset, (a) -> a.set(AspectRatioPreset.CUSTOM.ordinal()));
            this.aspectPreset.setValue(AspectRatioPreset.CUSTOM);
        }).limit(0D, 1D).values(0.01D, 0.05D, 0.1D), () -> this.width.setValue(this.clip.width.get()));
        this.width.tooltip(IKey.raw("Bar width coverage"));

        this.smoothness = this.trackpad(this.clip.smoothness).limit(0D, 1D).values(0.02D, 0.05D, 0.1D);
        this.smoothness.tooltip(IKey.raw("Inner edge gradient feathering (0 = solid hard bars, 1 = full soft fade)"));

        this.color = this.bind(
            new UIColor((c) -> this.editor.editMultiple(this.clip.color, (v) -> v.set(Color.rgba(c)))),
            () -> this.color.setColor(this.clip.color.get().getARGBColor())
        );
        this.color.tooltip(IKey.raw("Letterbox bar color (default black)"));

        this.rotation = this.trackpad(this.clip.rotation).limit(-180D, 180D).values(1D, 0.25D, 5D);
        this.rotation.tooltip(IKey.raw("Frame rotation angle in degrees"));

        this.zoom = this.trackpad(this.clip.zoom).limit(0.01D, 10D).values(0.05D, 0.01D, 0.2D);
        this.zoom.tooltip(IKey.raw("Frame scale zoom multiplier"));

        this.offsetX = this.trackpad(this.clip.offsetX).limit(-2D, 2D).values(0.02D, 0.005D, 0.1D);
        this.offsetX.tooltip(IKey.raw("Horizontal bar frame offset"));

        this.offsetY = this.trackpad(this.clip.offsetY).limit(-2D, 2D).values(0.02D, 0.005D, 0.1D);
        this.offsetY.tooltip(IKey.raw("Vertical bar frame offset"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(IKey.raw("Bar Size & Shape"), this.aspectPreset, this.height, this.width, this.smoothness));
        this.panels.add(this.section(
            IKey.raw("Transform"),
            UI.labelRow(IKey.raw("Rotation"), this.rotation),
            UI.labelRow(IKey.raw("Zoom"), this.zoom),
            UI.labelRow(IKey.raw("Offset X"), this.offsetX),
            UI.labelRow(IKey.raw("Offset Y"), this.offsetY)
        ));
        this.panels.add(this.section(IKey.raw("Color"), this.color));
        this.panels.add(this.section(IKey.raw("Animate with Keyframes"), this.edit).tooltip(
            IKey.raw("Optional: animate bar height, width, rotation, and color over time")
        ));
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.color.setColor(this.clip.color.get().getARGBColor());

        int presetIndex = this.clip.aspectPreset.get();
        AspectRatioPreset[] presets = AspectRatioPreset.values();

        if (presetIndex >= 0 && presetIndex < presets.length)
        {
            this.aspectPreset.setValue(presets[presetIndex]);
        }
        else
        {
            this.aspectPreset.setValue(AspectRatioPreset.CUSTOM);
        }

        this.height.setValue(this.clip.height.get());
        this.width.setValue(this.clip.width.get());
        this.smoothness.setValue(this.clip.smoothness.get());
    }


    private float currentCanvasRatio()
    {
        try
        {
            int w = BBSRendering.getVideoWidth();
            int h = BBSRendering.getVideoHeight();

            if (w > 0 && h > 0)
            {
                return (float) w / (float) h;
            }
        }
        catch (Throwable ignored)
        {}

        return 16F / 9F;
    }
}
