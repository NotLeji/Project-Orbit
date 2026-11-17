package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.LookPreset;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorWheel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Arrays;

/**
 * Premiere Lumetri-style editor panel for {@link ColorClip}.
 */
public class UIColorClip extends UIKeyframedScreenClip<ColorClip>
{
    private static final int WHEEL_ROW_HEIGHT = 76;

    public UIChoiceButton<LookPreset> lookPreset;
    public UITrackpad lookIntensity;
    public UITrackpad fadedFilm;
    public UITrackpad sharpen;
    public UITrackpad vibrance;
    public UITrackpad saturation;
    public UIColorWheel shadowTint;
    public UIColorWheel highlightTint;
    public UITrackpad tintBalance;

    public UITrackpad temperature;
    public UITrackpad tint;
    public UITrackpad brightness;
    public UITrackpad contrast;
    public UITrackpad hue;

    public UIColorWheel liftWheel;
    public UIColorWheel gammaWheel;
    public UIColorWheel gainWheel;

    public UIColor overlayColor;
    public UITrackpad overlayAlpha;


    public UIColorClip(ColorClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected KeyframeChannel<?>[] getKeyframeChannels()
    {
        KeyframeChannel<?>[] base = this.clip.channels;
        KeyframeChannel<?>[] extra = this.clip.extraChannels;
        KeyframeChannel<?>[] merged = new KeyframeChannel<?>[base.length + extra.length];

        System.arraycopy(base, 0, merged, 0, base.length);
        System.arraycopy(extra, 0, merged, base.length, extra.length);

        return merged;
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "color_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerCreativeUI();
        this.registerBasicUI();
        this.registerWheelsUI();
        this.registerOverlayUI();
    }


    private void registerCreativeUI()
    {
        this.lookPreset = this.bind(new UIChoiceButton<>(
            Arrays.asList(LookPreset.values()),
            (p) -> Icons.FILTER,
            (p) -> IKey.raw(p.getLabel())
        ).callback((p) ->
        {
            this.editor.editMultiple(this.clip.lookPreset, (v) -> v.set(p.name()));
            this.lookPreset.setValue(p);
        }), () -> this.lookPreset.setValue(LookPreset.fromName(this.clip.lookPreset.get())));
        this.lookPreset.tooltip(IKey.raw("Built-in cinematic color look preset"));

        this.lookIntensity = this.trackpad(this.clip.lookIntensity).limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.lookIntensity.tooltip(IKey.raw("Look preset blend intensity (0.0 = off, 1.0 = full)"));

        this.fadedFilm = this.trackpad(this.clip.fadedFilm).limit(0D, 4D).values(0.05D, 0.01D, 0.2D);
        this.fadedFilm.tooltip(IKey.raw("Lifts shadows into a matte faded-film black floor"));

        this.sharpen = this.trackpad(this.clip.sharpen).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.sharpen.tooltip(IKey.raw("3x3 unsharp contrast sharpening"));

        this.vibrance = this.trackpad(this.clip.vibrance).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.vibrance.tooltip(IKey.raw("Selective saturation boost favoring muted tones"));

        this.saturation = this.trackpad(this.clip.saturationBase).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.saturation.tooltip(IKey.raw("Overall color saturation adjustment"));

        this.shadowTint = this.bind(
            new UIColorWheel(IKey.raw("Shadow Tint"), (c) -> this.editor.editMultiple(this.clip.shadowTint, (v) -> v.set(c))),
            () -> this.shadowTint.setColor(this.clip.shadowTint.get())
        );
        this.shadowTint.tooltip(IKey.raw("Tint shadows (double-click to reset)"));

        this.highlightTint = this.bind(
            new UIColorWheel(IKey.raw("Highlight Tint"), (c) -> this.editor.editMultiple(this.clip.highlightTint, (v) -> v.set(c))),
            () -> this.highlightTint.setColor(this.clip.highlightTint.get())
        );
        this.highlightTint.tooltip(IKey.raw("Tint highlights (double-click to reset)"));

        this.tintBalance = this.trackpad(this.clip.tintBalance).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.tintBalance.tooltip(IKey.raw("Balance pivot between Shadow Tint and Highlight Tint"));
    }


    private void registerBasicUI()
    {
        this.temperature = this.trackpad(this.clip.temperature).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.temperature.tooltip(IKey.raw("Warm/cool white balance shift"));

        this.tint = this.trackpad(this.clip.tint).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.tint.tooltip(IKey.raw("Green/magenta white balance shift"));

        this.brightness = this.trackpad(this.clip.brightnessBase).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.brightness.tooltip(IKey.raw("Exposure/brightness offset"));

        this.contrast = this.trackpad(this.clip.contrastBase).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.contrast.tooltip(IKey.raw("Contrast around mid-grey"));

        this.hue = this.trackpad(this.clip.hueBase).limit(-360D, 360D).values(1D, 0.2D, 5D);
        this.hue.tooltip(IKey.raw("Global hue rotation in degrees"));
    }


    private void registerWheelsUI()
    {
        this.liftWheel = this.offsetWheel(IKey.raw("Lift"), this.clip.liftRBase, this.clip.liftGBase, this.clip.liftBBase);
        this.gammaWheel = this.offsetWheel(IKey.raw("Gamma"), this.clip.gammaRBase, this.clip.gammaGBase, this.clip.gammaBBase);
        this.gainWheel = this.offsetWheel(IKey.raw("Gain"), this.clip.gainRBase, this.clip.gainGBase, this.clip.gainBBase);
    }


    private UIColorWheel offsetWheel(IKey label, ValueDouble rVal, ValueDouble gVal, ValueDouble bVal)
    {
        UIColorWheel wheel = new UIColorWheel(label, (r, g, b) ->
        {
            this.editor.editMultiple(rVal, (v) -> v.set(r));
            this.editor.editMultiple(gVal, (v) -> v.set(g));
            this.editor.editMultiple(bVal, (v) -> v.set(b));
        });

        wheel.tooltip(IKey.raw("Drag to shift RGB balance; double-click to reset"));

        return this.bind(wheel, () -> wheel.setOffset(rVal.get(), gVal.get(), bVal.get()));
    }


    private void registerOverlayUI()
    {
        this.overlayColor = this.color(this.clip.overlayColor);
        this.overlayColor.tooltip(IKey.raw("Flat color overlay tint blended over the camera view"));

        this.overlayAlpha = this.trackpad(this.clip.overlayAlphaBase).limit(0D, 4D).values(0.05D, 0.01D, 0.2D);
        this.overlayAlpha.tooltip(IKey.raw("Static flat color overlay opacity"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Creative"),
            UI.labelRow(IKey.raw("Look"), this.lookPreset),
            UI.labelRow(IKey.raw("Intensity"), this.lookIntensity),
            UI.labelRow(IKey.raw("Faded Film"), this.fadedFilm),
            UI.labelRow(IKey.raw("Sharpen"), this.sharpen),
            UI.labelRow(IKey.raw("Vibrance"), this.vibrance),
            UI.labelRow(IKey.raw("Saturation"), this.saturation),
            UI.row(UIConstants.MARGIN, 0, WHEEL_ROW_HEIGHT, this.shadowTint, this.highlightTint),
            UI.labelRow(IKey.raw("Tint Bal"), this.tintBalance)
        ));

        this.panels.add(this.section(
            IKey.raw("Basic Correction"),
            UI.labelRow(IKey.raw("Temperature"), this.temperature),
            UI.labelRow(IKey.raw("Tint"), this.tint),
            UI.labelRow(IKey.raw("Brightness"), this.brightness),
            UI.labelRow(IKey.raw("Contrast"), this.contrast),
            UI.labelRow(IKey.raw("Hue"), this.hue)
        ));

        UISection wheels = this.section(
            IKey.raw("Color Wheels (Lift / Gamma / Gain)"),
            UI.row(UIConstants.MARGIN, 0, WHEEL_ROW_HEIGHT, this.liftWheel, this.gammaWheel, this.gainWheel)
        );

        wheels.setExpanded(false);
        this.panels.add(wheels);

        this.panels.add(this.section(
            IKey.raw("Overlay & Keyframes"),
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.overlayColor, this.overlayAlpha),
            this.edit
        ).tooltip(IKey.raw("Flat color overlay and keyframe animation curves")));
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.lookPreset.setValue(LookPreset.fromName(this.clip.lookPreset.get()));
        this.shadowTint.setColor(this.clip.shadowTint.get());
        this.highlightTint.setColor(this.clip.highlightTint.get());
        this.liftWheel.setOffset(this.clip.liftRBase.get(), this.clip.liftGBase.get(), this.clip.liftBBase.get());
        this.gammaWheel.setOffset(this.clip.gammaRBase.get(), this.clip.gammaGBase.get(), this.clip.gammaBBase.get());
        this.gainWheel.setOffset(this.clip.gainRBase.get(), this.clip.gainGBase.get(), this.clip.gainBBase.get());
        this.overlayColor.setColor(this.clip.overlayColor.get());
    }
}
