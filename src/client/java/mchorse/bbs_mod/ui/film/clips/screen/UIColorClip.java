package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorCurveData;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskBlendMode;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskData;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShape;
import mchorse.bbs_mod.camera.clips.screen.LookPreset;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorCurves;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorWheel;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Premiere Lumetri-style editor panel for {@link ColorClip}.
 */
public class UIColorClip extends UIKeyframedScreenClip<ColorClip>
{
    private static final int GLOBAL_WHEEL_HEIGHT = 108;
    private static final int WHEEL_ROW_HEIGHT = 76;

    public UIChoiceButton<LookPreset> lookPreset;
    public UITrackpad lookIntensity;
    public UITrackpad fadedFilm;
    public UITrackpad sharpen;
    public UITrackpad vibrance;
    public UITrackpad saturation;
    public UIColorWheel shadowTint;
    public UIColorWheel midtoneTint;
    public UIColorWheel highlightTint;
    public UITrackpad shadowTintIntensity;
    public UITrackpad midtoneTintIntensity;
    public UITrackpad highlightTintIntensity;
    public UITrackpad tintBalance;

    public UITrackpad temperature;
    public UITrackpad tint;
    public UITrackpad brightness;
    public UITrackpad contrast;
    public UITrackpad hue;

    public UIColorWheel globalWheel;
    public UITrackpad globalIntensity;
    public UIColorWheel liftWheel;
    public UIColorWheel gammaWheel;
    public UIColorWheel gainWheel;
    public UITrackpad liftIntensity;
    public UITrackpad gammaIntensity;
    public UITrackpad gainIntensity;
    public UIColorCurves curves;

    public UIButton addMask;
    public UIIcon moveMaskUp;
    public UIIcon moveMaskDown;
    public UIIcon removeMask;
    public UIStringList maskList;
    public UIToggle maskEnabled;
    public UIChoiceButton<ColorMaskShape> maskShape;
    public UIChoiceButton<ColorMaskBlendMode> maskBlend;
    public UIToggle maskInvert;
    public UITrackpad maskOpacity;
    public UITrackpad maskFeather;
    public UITrackpad maskSizeX;
    public UITrackpad maskSizeY;
    public UITrackpad maskRotation;
    public UITrackpad maskCenterX;
    public UITrackpad maskCenterY;
    public UIButton maskSmoothAll;
    public UIButton maskCornerAll;
    public UIButton maskClearPins;
    public UIIcon maskPrevPin;
    public UIIcon maskNextPin;
    public UILabel maskPinLabel;
    public UITrackpad maskPinSmooth;
    private UIElement maskOptions;
    private UIElement maskShapeControls;
    private UIElement maskSizeRow;
    private UIElement maskPathControls;
    private UIElement maskPinRow;
    private int lastSyncedNodeIndex = Integer.MIN_VALUE;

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
    protected List<TrackSpec> getTrackSpecs()
    {
        List<TrackSpec> specs = new ArrayList<>();
        UIKeyframeSheet.Section wheels = new UIKeyframeSheet.Section("color/wheels", IKey.raw("Color Wheels"), Icons.COLOR, Colors.DEEP_PINK);
        UIKeyframeSheet.Section curves = new UIKeyframeSheet.Section("color/curves", IKey.raw("Curves"), Icons.CURVES, Colors.WHITE & Colors.RGB);
        UIKeyframeSheet.Section creative = new UIKeyframeSheet.Section("color/creative", IKey.raw("Creative"), Icons.FILTER, 0x4488ff);
        UIKeyframeSheet.Section basic = new UIKeyframeSheet.Section("color/basic", IKey.raw("Basic Correction"), Icons.SUN, Colors.ORANGE);
        UIKeyframeSheet.Section mask = new UIKeyframeSheet.Section("color/mask", IKey.raw("Mask"), Icons.CIRCLE, Colors.CYAN);
        UIKeyframeSheet.Section overlay = new UIKeyframeSheet.Section("color/overlay", IKey.raw("Overlay"), Icons.BUCKET, Colors.CYAN);

        this.addWheelSpecs(specs, wheels, "Global ", this.clip.globalR, this.clip.globalG, this.clip.globalB);
        specs.add(new TrackSpec(wheels, "globalIntensity", IKey.raw("Global Intensity"), Colors.WHITE & Colors.RGB, Icons.LIGHT, this.clip.globalIntensityChannel, null));
        this.addWheelSpecs(specs, wheels, "Lift ", this.clip.liftR, this.clip.liftG, this.clip.liftB);
        specs.add(new TrackSpec(wheels, "liftIntensity", IKey.raw("Lift Intensity"), Colors.WHITE & Colors.RGB, Icons.LIGHT, this.clip.liftIntensityChannel, null));
        this.addWheelSpecs(specs, wheels, "Gamma ", this.clip.gammaR, this.clip.gammaG, this.clip.gammaB);
        specs.add(new TrackSpec(wheels, "gammaIntensity", IKey.raw("Gamma Intensity"), Colors.WHITE & Colors.RGB, Icons.LIGHT, this.clip.gammaIntensityChannel, null));
        this.addWheelSpecs(specs, wheels, "Gain ", this.clip.gainR, this.clip.gainG, this.clip.gainB);
        specs.add(new TrackSpec(wheels, "gainIntensity", IKey.raw("Gain Intensity"), Colors.WHITE & Colors.RGB, Icons.LIGHT, this.clip.gainIntensityChannel, null));

        specs.add(new TrackSpec(curves, "curves", IKey.raw("Curves"), Colors.WHITE & Colors.RGB, Icons.CURVES, this.clip.curvesChannel, null));

        specs.add(new TrackSpec(creative, "lookIntensity", IKey.raw("Look Intensity"), 0x4488ff, Icons.FILTER, this.clip.lookIntensityChannel, null));
        specs.add(new TrackSpec(creative, "fadedFilm", IKey.raw("Faded Film"), 0x7799cc, Icons.FADING, this.clip.fadedFilmChannel, null));
        specs.add(new TrackSpec(creative, "sharpen", IKey.raw("Sharpen"), Colors.WHITE & Colors.RGB, Icons.LINE, this.clip.sharpenChannel, null));
        specs.add(new TrackSpec(creative, "vibrance", IKey.raw("Vibrance"), Colors.MAGENTA, Icons.COLOR, this.clip.vibranceChannel, null));
        specs.add(new TrackSpec(creative, "saturation", IKey.raw("Saturation"), Colors.PINK, Icons.COLOR, this.clip.saturation, null));
        specs.add(new TrackSpec(creative, "shadowTint", IKey.raw("Shadow Tint"), Colors.BLUE, Icons.COLOR, this.clip.shadowTintChannel, null));
        specs.add(new TrackSpec(creative, "shadowTintIntensity", IKey.raw("Shadow Tint Intensity"), Colors.BLUE, Icons.LIGHT, this.clip.shadowTintIntensityChannel, null));
        specs.add(new TrackSpec(creative, "midtoneTint", IKey.raw("Midtone Tint"), Colors.GREEN, Icons.COLOR, this.clip.midtoneTintChannel, null));
        specs.add(new TrackSpec(creative, "midtoneTintIntensity", IKey.raw("Midtone Tint Intensity"), Colors.GREEN, Icons.LIGHT, this.clip.midtoneTintIntensityChannel, null));
        specs.add(new TrackSpec(creative, "highlightTint", IKey.raw("Highlight Tint"), Colors.ORANGE, Icons.COLOR, this.clip.highlightTintChannel, null));
        specs.add(new TrackSpec(creative, "highlightTintIntensity", IKey.raw("Highlight Tint Intensity"), Colors.ORANGE, Icons.LIGHT, this.clip.highlightTintIntensityChannel, null));
        specs.add(new TrackSpec(creative, "tintBalance", IKey.raw("Tint Balance"), Colors.YELLOW, Icons.CONVERT, this.clip.tintBalanceChannel, null));

        specs.add(new TrackSpec(basic, "temperature", IKey.raw("Temperature"), Colors.ORANGE, Icons.SUN, this.clip.temperatureChannel, null));
        specs.add(new TrackSpec(basic, "tint", IKey.raw("Tint"), Colors.GREEN, Icons.COLOR, this.clip.tintChannel, null));
        specs.add(new TrackSpec(basic, "brightness", IKey.raw("Brightness"), Colors.YELLOW, Icons.LIGHT, this.clip.brightness, null));
        specs.add(new TrackSpec(basic, "contrast", IKey.raw("Contrast"), 0xaaaaaa, Icons.MORE, this.clip.contrast, null));
        specs.add(new TrackSpec(basic, "hue", IKey.raw("Hue"), Colors.CYAN, Icons.ORBIT, this.clip.hue, null));

        specs.add(new TrackSpec(mask, "masks", IKey.raw("Masks (Multi / Pen)"), Colors.CYAN, Icons.CIRCLE, this.clip.masksChannel, null));
        specs.add(new TrackSpec(mask, "maskCenterX", IKey.raw("Mask Center X"), Colors.RED, Icons.X, this.clip.maskCenterXChannel, null));
        specs.add(new TrackSpec(mask, "maskCenterY", IKey.raw("Mask Center Y"), Colors.GREEN, Icons.Y, this.clip.maskCenterYChannel, null));
        specs.add(new TrackSpec(mask, "maskSizeX", IKey.raw("Mask Size X"), Colors.CYAN, Icons.CIRCLE, this.clip.maskSizeXChannel, null));
        specs.add(new TrackSpec(mask, "maskSizeY", IKey.raw("Mask Size Y"), Colors.BLUE, Icons.CIRCLE, this.clip.maskSizeYChannel, null));
        specs.add(new TrackSpec(mask, "maskRotation", IKey.raw("Mask Rotation"), Colors.ORANGE, Icons.ORBIT, this.clip.maskRotationChannel, null));
        specs.add(new TrackSpec(mask, "maskFeather", IKey.raw("Mask Feather"), Colors.YELLOW, Icons.FADING, this.clip.maskFeatherChannel, null));
        specs.add(new TrackSpec(mask, "maskOpacity", IKey.raw("Mask Opacity"), Colors.WHITE & Colors.RGB, Icons.LIGHT, this.clip.maskOpacityChannel, null));

        specs.add(new TrackSpec(overlay, "overlayColor", IKey.raw("Overlay Color"), Colors.CYAN, Icons.BUCKET, this.clip.overlayColorChannel, null));
        specs.add(new TrackSpec(overlay, "overlayAlpha", IKey.raw("Overlay Alpha"), Colors.CYAN, Icons.FADING, this.clip.overlayAlpha, null));

        return specs;
    }


    private void addWheelSpecs(List<TrackSpec> specs, UIKeyframeSheet.Section section, String prefix, KeyframeChannel<Double> r, KeyframeChannel<Double> g, KeyframeChannel<Double> b)
    {
        specs.add(new TrackSpec(section, r.getId(), IKey.raw(prefix + "R"), Colors.RED, Icons.X, r, null));
        specs.add(new TrackSpec(section, g.getId(), IKey.raw(prefix + "G"), Colors.GREEN, Icons.Y, g, null));
        specs.add(new TrackSpec(section, b.getId(), IKey.raw(prefix + "B"), Colors.BLUE, Icons.Z, b, null));
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerCreativeUI();
        this.registerBasicUI();
        this.registerWheelsUI();
        this.registerCurvesUI();
        this.registerMaskUI();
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
        this.withResetMenu(this.lookPreset, "Look", () -> this.editor.editMultiple(this.clip.lookPreset, (v) -> v.set(LookPreset.NONE.name())));

        this.lookIntensity = this.gradedTrackpad(this.clip.lookIntensity, ColorClip.DEFAULT_LOOK_INTENSITY, this.clip.lookIntensityChannel, "Intensity", 0D, 1D, 0.05D, 0.01D, 0.1D);
        this.lookIntensity.tooltip(IKey.raw("Look preset blend intensity (0.0 = off, 1.0 = full)"));

        this.fadedFilm = this.gradedTrackpad(this.clip.fadedFilm, 0D, this.clip.fadedFilmChannel, "Faded Film", 0D, 4D, 0.05D, 0.01D, 0.2D);
        this.fadedFilm.tooltip(IKey.raw("Lifts shadows into a matte faded-film black floor"));

        this.sharpen = this.gradedTrackpad(this.clip.sharpen, 0D, this.clip.sharpenChannel, "Sharpen", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.sharpen.tooltip(IKey.raw("3x3 unsharp contrast sharpening"));

        this.vibrance = this.gradedTrackpad(this.clip.vibrance, 0D, this.clip.vibranceChannel, "Vibrance", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.vibrance.tooltip(IKey.raw("Selective saturation boost favoring muted tones"));

        this.saturation = this.gradedTrackpad(this.clip.saturationBase, 0D, this.clip.saturation, "Saturation", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.saturation.tooltip(IKey.raw("Overall color saturation adjustment"));

        this.shadowTint = this.tintWheel(IKey.raw("Shadow Tint"), "Tint shadows (right-click or double-click to reset)", this.clip.shadowTint, this.clip.shadowTintChannel);
        this.midtoneTint = this.tintWheel(IKey.raw("Midtone Tint"), "Tint midtones (right-click or double-click to reset)", this.clip.midtoneTint, this.clip.midtoneTintChannel);
        this.highlightTint = this.tintWheel(IKey.raw("Highlight Tint"), "Tint highlights (right-click or double-click to reset)", this.clip.highlightTint, this.clip.highlightTintChannel);

        this.shadowTintIntensity = this.wheelIntensityTrackpad(this.clip.shadowTintIntensity, this.clip.shadowTintIntensityChannel, "Shadow Tint Intensity");
        this.midtoneTintIntensity = this.wheelIntensityTrackpad(this.clip.midtoneTintIntensity, this.clip.midtoneTintIntensityChannel, "Midtone Tint Intensity");
        this.highlightTintIntensity = this.wheelIntensityTrackpad(this.clip.highlightTintIntensity, this.clip.highlightTintIntensityChannel, "Highlight Tint Intensity");

        this.tintBalance = this.gradedTrackpad(this.clip.tintBalance, 0D, this.clip.tintBalanceChannel, "Tint Balance", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.tintBalance.tooltip(IKey.raw("Balance pivot between Shadow, Midtone, and Highlight Tint"));
    }


    private UIColorWheel tintWheel(IKey label, String tooltip, ValueInt property, KeyframeChannel<Color> channel)
    {
        UIColorWheel wheel = new UIColorWheel(label, (c) ->
        {
            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(channel, Color.rgb(c));
            }
            else
            {
                this.editor.editMultiple(property, (v) -> v.set(c));
            }
        });

        wheel.tooltip(IKey.raw(tooltip));
        wheel.context((menu) ->
        {
            menu.action(Icons.CLOSE, IKey.raw("Clear Tint Keyframes"), () ->
            {
                this.resetTintColor(property, channel);
                this.editor.markLastUndoNoMerging();
                this.fillData();
            });
            menu.action(Icons.REFRESH, IKey.raw("Reset All Color Grade"), this::resetAll);
        });

        return this.bind(wheel, () ->
        {
            int col = channel.isEmpty()
                ? property.get()
                : channel.interpolate(this.getRelativeCursor(), Color.rgb(property.get())).getRGBColor();

            wheel.setColor(col);
        });
    }


    private void registerBasicUI()
    {
        this.temperature = this.gradedTrackpad(this.clip.temperature, 0D, this.clip.temperatureChannel, "Temperature", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.temperature.tooltip(IKey.raw("Warm/cool white balance shift"));

        this.tint = this.gradedTrackpad(this.clip.tint, 0D, this.clip.tintChannel, "Tint", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.tint.tooltip(IKey.raw("Green/magenta white balance shift"));

        this.brightness = this.gradedTrackpad(this.clip.brightnessBase, 0D, this.clip.brightness, "Brightness", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.brightness.tooltip(IKey.raw("Exposure/brightness offset"));

        this.contrast = this.gradedTrackpad(this.clip.contrastBase, 0D, this.clip.contrast, "Contrast", -4D, 4D, 0.05D, 0.01D, 0.2D);
        this.contrast.tooltip(IKey.raw("Contrast around mid-grey"));

        this.hue = this.gradedTrackpad(this.clip.hueBase, 0D, this.clip.hue, "Hue", -360D, 360D, 1D, 0.2D, 5D);
        this.hue.tooltip(IKey.raw("Global hue rotation in degrees"));
    }


    private void registerWheelsUI()
    {
        this.globalWheel = this.offsetWheel(IKey.raw("Global"), this.clip.globalRBase, this.clip.globalGBase, this.clip.globalBBase, this.clip.globalR, this.clip.globalG, this.clip.globalB);
        this.globalWheel.h(GLOBAL_WHEEL_HEIGHT);
        this.globalIntensity = this.wheelIntensityTrackpad(this.clip.globalIntensity, this.clip.globalIntensityChannel, "Global Intensity");

        this.liftWheel = this.offsetWheel(IKey.raw("Lift"), this.clip.liftRBase, this.clip.liftGBase, this.clip.liftBBase, this.clip.liftR, this.clip.liftG, this.clip.liftB);
        this.gammaWheel = this.offsetWheel(IKey.raw("Gamma"), this.clip.gammaRBase, this.clip.gammaGBase, this.clip.gammaBBase, this.clip.gammaR, this.clip.gammaG, this.clip.gammaB);
        this.gainWheel = this.offsetWheel(IKey.raw("Gain"), this.clip.gainRBase, this.clip.gainGBase, this.clip.gainBBase, this.clip.gainR, this.clip.gainG, this.clip.gainB);

        this.liftIntensity = this.wheelIntensityTrackpad(this.clip.liftIntensity, this.clip.liftIntensityChannel, "Lift Intensity");
        this.gammaIntensity = this.wheelIntensityTrackpad(this.clip.gammaIntensity, this.clip.gammaIntensityChannel, "Gamma Intensity");
        this.gainIntensity = this.wheelIntensityTrackpad(this.clip.gainIntensity, this.clip.gainIntensityChannel, "Gain Intensity");
    }


    private UITrackpad wheelIntensityTrackpad(ValueDouble base, KeyframeChannel<Double> channel, String label)
    {
        UITrackpad trackpad = this.gradedTrackpad(base, ColorClip.DEFAULT_WHEEL_INTENSITY, channel, label, 0D, 2D, 0.05D, 0.01D, 0.1D);

        trackpad.tooltip(IKey.raw(label + " multiplier (0.0 = off, 1.0 = default, 2.0 = double)"));

        return trackpad;
    }


    private UIColorWheel offsetWheel(IKey label, ValueDouble rVal, ValueDouble gVal, ValueDouble bVal, KeyframeChannel<Double> rCh, KeyframeChannel<Double> gCh, KeyframeChannel<Double> bCh)
    {
        UIColorWheel wheel = new UIColorWheel(label, (r, g, b) ->
        {
            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(rCh, r - rVal.get());
                this.insertAutoKeyframe(gCh, g - gVal.get());
                this.insertAutoKeyframe(bCh, b - bVal.get());
            }
            else if (!rCh.isEmpty() || !gCh.isEmpty() || !bCh.isEmpty())
            {
                float t = this.getRelativeCursor();
                double newR = r - (rCh.isEmpty() ? 0D : rCh.interpolate(t));
                double newG = g - (gCh.isEmpty() ? 0D : gCh.interpolate(t));
                double newB = b - (bCh.isEmpty() ? 0D : bCh.interpolate(t));

                this.editor.editMultiple(rVal, (v) -> v.set(newR));
                this.editor.editMultiple(gVal, (v) -> v.set(newG));
                this.editor.editMultiple(bVal, (v) -> v.set(newB));
            }
            else
            {
                this.editor.editMultiple(rVal, (v) -> v.set(r));
                this.editor.editMultiple(gVal, (v) -> v.set(g));
                this.editor.editMultiple(bVal, (v) -> v.set(b));
            }
        });

        wheel.onRelease(() -> this.editor.markLastUndoNoMerging());
        wheel.tooltip(IKey.raw("Drag to shift RGB balance; right-click or double-click to reset"));
        wheel.context((menu) ->
        {
            menu.action(Icons.CLOSE, IKey.raw("Clear Wheel Keyframes"), () ->
            {
                this.resetTriple(rVal, gVal, bVal, rCh, gCh, bCh);
                this.editor.markLastUndoNoMerging();
                this.fillData();
            });
            menu.action(Icons.REFRESH, IKey.raw("Reset All Color Grade"), this::resetAll);
        });

        return this.bind(wheel, () ->
        {
            float t = this.getRelativeCursor();
            double r = rVal.get() + (rCh.isEmpty() ? 0D : rCh.interpolate(t));
            double g = gVal.get() + (gCh.isEmpty() ? 0D : gCh.interpolate(t));
            double b = bVal.get() + (bCh.isEmpty() ? 0D : bCh.interpolate(t));

            wheel.setOffset(r, g, b);
        });
    }


    private void registerCurvesUI()
    {
        this.curves = new UIColorCurves((data) ->
        {
            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(this.clip.curvesChannel, data);
            }
            else
            {
                this.editor.editMultiple(this.clip.curves, (v) -> v.set(data));
            }
        }, () -> this.editor.markLastUndoNoMerging());
        this.curves.tooltip(IKey.raw("RGB & Luma tone curves (click to add point, double-click point to remove/reset)"));

        this.bind(this.curves, () ->
        {
            if (!this.curves.isUserEditing())
            {
                ColorCurveData active = this.clip.curvesChannel.isEmpty()
                    ? this.clip.curves.get()
                    : this.clip.curvesChannel.interpolate(this.getRelativeCursor());

                this.curves.setCurves(active);
            }
        });
    }


    private void registerMaskUI()
    {
        this.addMask = new UIButton(IKey.raw("+ Mask"), (b) ->
        {
            this.getContext().replaceContextMenu((menu) ->
            {
                menu.action(Icons.CIRCLE, IKey.raw("Ellipse"), () -> this.addNewMask(ColorMaskShape.ELLIPSE));
                menu.action(Icons.CROPS, IKey.raw("Rectangle"), () -> this.addNewMask(ColorMaskShape.RECTANGLE));
                menu.action(Icons.FADING, IKey.raw("Linear Gradient"), () -> this.addNewMask(ColorMaskShape.LINEAR));
                menu.action(Icons.CURVES, IKey.raw("Pen / Bezier"), () -> this.addNewMask(ColorMaskShape.PATH));
            });
        });
        this.addMask.tooltip(IKey.raw("Add a new 2D shape or Pen/Bezier mask"));

        this.moveMaskUp = new UIIcon(Icons.MOVE_UP, (b) -> this.moveSelectedMask(-1));
        this.moveMaskUp.tooltip(IKey.raw("Move selected mask up"));
        this.moveMaskDown = new UIIcon(Icons.MOVE_DOWN, (b) -> this.moveSelectedMask(1));
        this.moveMaskDown.tooltip(IKey.raw("Move selected mask down"));
        this.removeMask = new UIIcon(Icons.TRASH, (b) -> this.removeSelectedMask());
        this.removeMask.tooltip(IKey.raw("Delete selected mask"));

        this.maskList = new UIStringList((selected) ->
        {
            this.clip.selectedMaskIndex = this.maskList.getIndex();
            this.fillMaskUI();
        });
        this.maskList.background().h(56);

        this.maskEnabled = new UIToggle(IKey.raw("Enabled"), (b) -> this.mutateSelectedMask((e) -> e.enabled = b.getValue()));
        this.maskInvert = new UIToggle(IKey.raw("Invert"), (b) -> this.mutateSelectedMask((e) -> e.invert = b.getValue()));
        this.maskInvert.tooltip(IKey.raw("Invert mask so grading applies outside the shape"));

        List<ColorMaskShape> selectableShapes = Arrays.asList(
            ColorMaskShape.ELLIPSE,
            ColorMaskShape.RECTANGLE,
            ColorMaskShape.LINEAR,
            ColorMaskShape.PATH
        );

        this.maskShape = new UIChoiceButton<>(
            selectableShapes,
            (s) -> s == ColorMaskShape.PATH ? Icons.CURVES : Icons.CIRCLE,
            (s) -> IKey.raw(s.getLabel())
        ).callback((s) -> this.mutateSelectedMask((e) -> e.shape = s));
        this.maskShape.tooltip(IKey.raw("Mask shape type (Ellipse, Rectangle, Linear Gradient, or Pen / Bezier)"));

        this.maskBlend = new UIChoiceButton<>(
            Arrays.asList(ColorMaskBlendMode.values()),
            (m) -> Icons.FILTER,
            (m) -> IKey.raw(m.getLabel())
        ).callback((m) -> this.mutateSelectedMask((e) -> e.blendMode = m));
        this.maskBlend.tooltip(IKey.raw("How this mask combines with previous masks (Add, Subtract, Intersect)"));

        this.maskOpacity = new UITrackpad((v) -> this.mutateSelectedMask((e) -> e.opacity = v.floatValue())).limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.maskOpacity.tooltip(IKey.raw("Mask blend opacity (0.0 = off, 1.0 = full)"));

        this.maskFeather = new UITrackpad((v) -> this.mutateSelectedMask((e) -> e.feather = v.floatValue())).limit(0D, 4D).values(0.02D, 0.005D, 0.1D);
        this.maskFeather.tooltip(IKey.raw("Soft edge falloff width outside the mask boundary"));

        this.maskSizeX = new UITrackpad((v) -> this.mutateSelectedMask((e) -> e.sizeX = v.floatValue())).limit(0D, 4D).values(0.02D, 0.005D, 0.1D);
        this.maskSizeX.tooltip(IKey.raw("Mask horizontal radius / half-width"));

        this.maskSizeY = new UITrackpad((v) -> this.mutateSelectedMask((e) -> e.sizeY = v.floatValue())).limit(0D, 4D).values(0.02D, 0.005D, 0.1D);
        this.maskSizeY.tooltip(IKey.raw("Mask vertical radius / half-height"));

        this.maskRotation = new UITrackpad((v) -> this.mutateSelectedMask((e) -> e.rotation = v.floatValue())).limit(-3600D, 3600D).values(1D, 0.2D, 15D);
        this.maskRotation.tooltip(IKey.raw("Mask clockwise rotation angle in degrees"));

        this.maskCenterX = new UITrackpad((v) -> this.mutateSelectedMask((e) -> e.centerX = v.floatValue())).limit(-1D, 2D).values(0.01D, 0.001D, 0.05D);
        this.maskCenterY = new UITrackpad((v) -> this.mutateSelectedMask((e) -> e.centerY = v.floatValue())).limit(-1D, 2D).values(0.01D, 0.001D, 0.05D);

        this.maskSmoothAll = new UIButton(IKey.raw("Smooth"), (b) -> this.mutateSelectedMask((e) -> ColorMaskData.autoSmoothNodes(e.nodes, e.closed)));
        this.maskSmoothAll.tooltip(IKey.raw("Auto-compute smooth Bezier tangent handles for all pins"));

        this.maskCornerAll = new UIButton(IKey.raw("Corner"), (b) -> this.mutateSelectedMask((e) ->
        {
            for (ColorMaskData.BezierNode node : e.nodes)
            {
                node.makeCorner();
            }
        }));
        this.maskCornerAll.tooltip(IKey.raw("Convert all pins to sharp corners"));

        this.maskClearPins = new UIButton(IKey.raw("Clear"), (b) -> this.mutateSelectedMask((e) ->
        {
            e.nodes.clear();
            this.clip.selectedMaskNodeIndex = -1;
        }));
        this.maskClearPins.tooltip(IKey.raw("Remove all pins from this Pen/Bezier path"));

        this.maskPrevPin = new UIIcon(Icons.MOVE_LEFT, (b) -> this.stepSelectedPin(-1));
        this.maskPrevPin.tooltip(IKey.raw("Select previous Pen pin"));
        this.maskNextPin = new UIIcon(Icons.MOVE_RIGHT, (b) -> this.stepSelectedPin(1));
        this.maskNextPin.tooltip(IKey.raw("Select next Pen pin"));
        this.maskPinLabel = UI.label(IKey.raw("Pin 1/1")).labelAnchor(0.5F, 0.5F);
        this.maskPinSmooth = new UITrackpad((v) -> this.mutateSelectedMask((e) ->
        {
            int nodeIdx = this.resolveSelectedNodeIndex(e);

            if (nodeIdx >= 0)
            {
                ColorMaskData.applyNodeSmoothness(e.nodes, nodeIdx, e.closed, v.floatValue());
            }
        })).limit(0D, 2D).values(0.05D, 0.01D, 0.2D);
        this.maskPinSmooth.tooltip(IKey.raw("Smoothness of the selected Pen pin (0.0 = sharp corner, 1.0 = smooth, 2.0 = wide curve)"));
    }


    private int resolveSelectedNodeIndex(ColorMaskData.MaskEntry entry)
    {
        if (entry == null || entry.nodes.isEmpty())
        {
            this.clip.selectedMaskNodeIndex = -1;

            return -1;
        }

        int idx = this.clip.selectedMaskNodeIndex;

        if (idx < 0 || idx >= entry.nodes.size())
        {
            idx = 0;
            this.clip.selectedMaskNodeIndex = 0;
        }

        return idx;
    }


    private void stepSelectedPin(int delta)
    {
        ColorMaskData data = this.readActiveMaskData();
        int maskIdx = this.clip.selectedMaskIndex;

        if (maskIdx < 0 || maskIdx >= data.getMasks().size())
        {
            return;
        }

        ColorMaskData.MaskEntry entry = data.getMasks().get(maskIdx);
        int count = entry.nodes.size();

        if (count == 0)
        {
            return;
        }

        int cur = this.resolveSelectedNodeIndex(entry);

        this.clip.selectedMaskNodeIndex = (cur + delta + count) % count;
        this.fillSelectedPinUI(entry);
    }


    private ColorMaskData readActiveMaskData()
    {
        ColorMaskData data = this.clip.masksChannel.isEmpty()
            ? this.clip.masks.get()
            : this.clip.masksChannel.interpolate(this.getRelativeCursor());

        return data == null ? new ColorMaskData() : data;
    }


    private void commitMaskData(ColorMaskData updated, boolean noMerge)
    {
        if (this.isAutoTrackEnabled())
        {
            this.insertAutoKeyframe(this.clip.masksChannel, updated);
        }
        else
        {
            this.editor.editMultiple(this.clip.masks, (v) -> v.set(updated));
        }

        if (noMerge)
        {
            this.editor.markLastUndoNoMerging();
        }

        this.fillMaskUI();
    }


    private void addNewMask(ColorMaskShape shape)
    {
        ColorMaskData data = this.readActiveMaskData().copy();
        int num = data.getMasks().size() + 1;
        ColorMaskData.MaskEntry entry = new ColorMaskData.MaskEntry(shape, "Mask " + num);

        data.getMasks().add(entry);
        this.clip.selectedMaskIndex = data.getMasks().size() - 1;
        this.commitMaskData(data, true);
    }


    private void removeSelectedMask()
    {
        ColorMaskData data = this.readActiveMaskData().copy();
        int idx = this.clip.selectedMaskIndex;

        if (idx < 0 || idx >= data.getMasks().size())
        {
            return;
        }

        data.getMasks().remove(idx);
        this.clip.selectedMaskIndex = Math.min(idx, data.getMasks().size() - 1);
        this.commitMaskData(data, true);
    }


    private void moveSelectedMask(int delta)
    {
        ColorMaskData data = this.readActiveMaskData().copy();
        int idx = this.clip.selectedMaskIndex;
        int next = idx + delta;

        if (idx < 0 || idx >= data.getMasks().size() || next < 0 || next >= data.getMasks().size())
        {
            return;
        }

        Collections.swap(data.getMasks(), idx, next);
        this.clip.selectedMaskIndex = next;
        this.commitMaskData(data, true);
    }


    private void mutateSelectedMask(Consumer<ColorMaskData.MaskEntry> mutator)
    {
        ColorMaskData data = this.readActiveMaskData().copy();
        int idx = this.clip.selectedMaskIndex;

        if (idx < 0 || idx >= data.getMasks().size())
        {
            return;
        }

        mutator.accept(data.getMasks().get(idx));
        this.commitMaskData(data, false);
    }


    private void registerOverlayUI()
    {
        this.overlayColor = this.autoColorInt(this.clip.overlayColor, Colors.A100, this.clip.overlayColorChannel);
        this.overlayColor.tooltip(IKey.raw("Flat color overlay tint blended over the camera view"));

        this.overlayAlpha = this.gradedTrackpad(this.clip.overlayAlphaBase, 0D, this.clip.overlayAlpha, "Overlay Alpha", 0D, 4D, 0.05D, 0.01D, 0.2D);
        this.overlayAlpha.tooltip(IKey.raw("Static flat color overlay opacity"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection wheels = this.section(
            IKey.raw("Color Wheels"),
            this.globalWheel,
            UI.labelRow(IKey.raw("Global Int"), this.globalIntensity),
            UI.row(UIConstants.MARGIN, 0, WHEEL_ROW_HEIGHT, this.liftWheel, this.gammaWheel, this.gainWheel),
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.liftIntensity, this.gammaIntensity, this.gainIntensity)
        );
        this.withResetMenu(wheels, "Color Wheels", this::resetWheels);

        UISection curves = this.section(IKey.raw("Curves"), this.curves);
        this.withResetMenu(curves, "Curves", this::resetCurves);

        UISection creative = this.section(
            IKey.raw("Creative"),
            UI.labelRow(IKey.raw("Look"), this.lookPreset),
            UI.labelRow(IKey.raw("Intensity"), this.lookIntensity),
            UI.labelRow(IKey.raw("Faded Film"), this.fadedFilm),
            UI.labelRow(IKey.raw("Sharpen"), this.sharpen),
            UI.labelRow(IKey.raw("Vibrance"), this.vibrance),
            UI.labelRow(IKey.raw("Saturation"), this.saturation),
            UI.row(UIConstants.MARGIN, 0, WHEEL_ROW_HEIGHT, this.shadowTint, this.midtoneTint, this.highlightTint),
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.shadowTintIntensity, this.midtoneTintIntensity, this.highlightTintIntensity),
            UI.labelRow(IKey.raw("Tint Bal"), this.tintBalance)
        );
        this.withResetMenu(creative, "Creative Section", this::resetCreative);

        UISection basic = this.section(
            IKey.raw("Basic Correction"),
            UI.labelRow(IKey.raw("Temperature"), this.temperature),
            UI.labelRow(IKey.raw("Tint"), this.tint),
            UI.labelRow(IKey.raw("Brightness"), this.brightness),
            UI.labelRow(IKey.raw("Contrast"), this.contrast),
            UI.labelRow(IKey.raw("Hue"), this.hue)
        );
        this.withResetMenu(basic, "Basic Correction", this::resetBasic);

        this.maskSizeRow = UI.labelRow(IKey.raw("Size"), UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.maskSizeX, this.maskSizeY));
        this.maskShapeControls = UI.column(
            UIConstants.MARGIN,
            0,
            this.maskSizeRow,
            UI.labelRow(IKey.raw("Rotation"), this.maskRotation),
            UI.labelRow(IKey.raw("Center"), UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.maskCenterX, this.maskCenterY))
        );
        this.maskPinRow = UI.column(
            UIConstants.MARGIN,
            0,
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.maskPrevPin, this.maskPinLabel, this.maskNextPin),
            UI.labelRow(IKey.raw("Pin Smooth"), this.maskPinSmooth)
        );
        this.maskPathControls = UI.column(
            UIConstants.MARGIN,
            0,
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.maskSmoothAll, this.maskCornerAll, this.maskClearPins),
            this.maskPinRow
        );
        this.maskOptions = UI.column(
            UIConstants.MARGIN,
            0,
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.maskEnabled, this.maskInvert),
            UI.labelRow(IKey.raw("Shape"), this.maskShape),
            UI.labelRow(IKey.raw("Blend"), this.maskBlend),
            UI.labelRow(IKey.raw("Opacity"), this.maskOpacity),
            UI.labelRow(IKey.raw("Feather"), this.maskFeather),
            this.maskShapeControls,
            this.maskPathControls
        );

        UISection mask = this.section(
            IKey.raw("Masks"),
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.addMask, this.moveMaskUp, this.moveMaskDown, this.removeMask),
            this.maskList,
            this.maskOptions
        );
        this.withResetMenu(mask, "Masks", this::resetMask);

        UISection overlay = this.section(
            IKey.raw("Overlay & Keyframes"),
            UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, this.overlayColor, this.overlayAlpha),
            this.edit
        );

        overlay.tooltip(IKey.raw("Flat color overlay and keyframe animation curves"));
        this.withResetMenu(overlay, "Overlay", this::resetOverlay);

        this.panels.add(wheels, curves, creative, basic, mask, overlay);
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Color Wheels"), () -> this.runReset(this::resetWheels));
            menu.action(Icons.REFRESH, IKey.raw("Reset Curves"), () -> this.runReset(this::resetCurves));
            menu.action(Icons.REFRESH, IKey.raw("Reset Creative"), () -> this.runReset(this::resetCreative));
            menu.action(Icons.REFRESH, IKey.raw("Reset Basic Correction"), () -> this.runReset(this::resetBasic));
            menu.action(Icons.REFRESH, IKey.raw("Reset Mask"), () -> this.runReset(this::resetMask));
            menu.action(Icons.REFRESH, IKey.raw("Reset Overlay"), () -> this.runReset(this::resetOverlay));
            menu.action(Icons.REFRESH, IKey.raw("Reset All Color Grade"), this::resetAll);
        });
    }


    private void fillMaskUI()
    {
        if (this.maskList == null || this.maskOptions == null)
        {
            return;
        }

        ColorMaskData data = this.readActiveMaskData();
        List<ColorMaskData.MaskEntry> list = data.getMasks();
        List<String> labels = new ArrayList<>(list.size());

        for (int i = 0; i < list.size(); i++)
        {
            ColorMaskData.MaskEntry e = list.get(i);
            String prefix = e.enabled ? "" : "(Off) ";
            String pts = e.shape == ColorMaskShape.PATH ? " (" + e.nodes.size() + ")" : "";

            labels.add(prefix + (i + 1) + ". " + e.shape.getLabel() + pts + " [" + e.blendMode.getLabel() + "]");
        }

        this.maskList.setList(labels);
        this.maskList.setVisible(!list.isEmpty());

        if (list.isEmpty())
        {
            this.clip.selectedMaskIndex = -1;
            this.maskList.setIndex(-1);
            this.maskOptions.setVisible(false);
            this.panels.resize();

            return;
        }

        int idx = this.clip.selectedMaskIndex;

        if (idx < 0 || idx >= list.size())
        {
            idx = 0;
            this.clip.selectedMaskIndex = 0;
        }

        this.maskList.setIndex(idx);

        ColorMaskData.MaskEntry active = list.get(idx);

        this.maskOptions.setVisible(true);
        this.maskEnabled.setValue(active.enabled);
        this.maskInvert.setValue(active.invert);
        this.maskShape.setValue(active.shape == ColorMaskShape.NONE ? ColorMaskShape.ELLIPSE : active.shape);
        this.maskBlend.setValue(active.blendMode);
        this.maskOpacity.setValue(active.opacity);
        this.maskFeather.setValue(active.feather);
        this.maskSizeX.setValue(active.sizeX);
        this.maskSizeY.setValue(active.sizeY);
        this.maskRotation.setValue(active.rotation);
        this.maskCenterX.setValue(active.centerX);
        this.maskCenterY.setValue(active.centerY);

        boolean isPath = active.shape == ColorMaskShape.PATH;

        this.maskShapeControls.setVisible(!isPath);
        this.maskSizeRow.setVisible(!isPath && active.shape != ColorMaskShape.LINEAR);
        this.maskPathControls.setVisible(isPath);
        this.fillSelectedPinUI(isPath ? active : null);
        this.panels.resize();
    }


    private void fillSelectedPinUI(ColorMaskData.MaskEntry entry)
    {
        if (this.maskPinRow == null)
        {
            return;
        }

        boolean hasPins = entry != null && entry.shape == ColorMaskShape.PATH && !entry.nodes.isEmpty();

        this.maskPinRow.setVisible(hasPins);

        if (!hasPins)
        {
            this.lastSyncedNodeIndex = -1;

            return;
        }

        int nodeIdx = this.resolveSelectedNodeIndex(entry);

        this.lastSyncedNodeIndex = nodeIdx;
        this.maskPinLabel.label = IKey.raw("Pin " + (nodeIdx + 1) + "/" + entry.nodes.size());

        if (!this.maskPinSmooth.isUserEditing())
        {
            this.maskPinSmooth.setValue(entry.nodes.get(nodeIdx).smoothness);
        }
    }


    @Override
    public void render(UIContext context)
    {
        if (this.clip.selectedMaskNodeIndex != this.lastSyncedNodeIndex)
        {
            ColorMaskData data = this.readActiveMaskData();
            int idx = this.clip.selectedMaskIndex;

            if (idx >= 0 && idx < data.getMasks().size())
            {
                this.fillSelectedPinUI(data.getMasks().get(idx));
            }
        }

        super.render(context);
    }


    private UITrackpad gradedTrackpad(ValueDouble base, double def, KeyframeChannel<Double> channel, String label, double min, double max, double normal, double fine, double strong)
    {
        return this.autoTrackpad(base, def, channel, label).limit(min, max).values(normal, fine, strong);
    }


    @Override
    protected String getResetAllLabel()
    {
        return "Reset All Color Grade";
    }


    @Override
    protected void resetAllValues()
    {
        this.resetCreative();
        this.resetBasic();
        this.resetWheels();
        this.resetCurves();
        this.resetMask();
        this.resetOverlay();
    }


    private void resetCurves()
    {
        this.editor.editMultiple(this.clip.curves, (v) -> v.set(new ColorCurveData()));

        if (!this.clip.curvesChannel.isEmpty())
        {
            this.editor.editMultiple(this.clip.curvesChannel, KeyframeChannel::removeAll);
        }
    }


    private void resetCreative()
    {
        this.editor.editMultiple(this.clip.lookPreset, (v) -> v.set(LookPreset.NONE.name()));
        this.resetDouble(this.clip.lookIntensity, ColorClip.DEFAULT_LOOK_INTENSITY, this.clip.lookIntensityChannel);
        this.resetDouble(this.clip.fadedFilm, 0D, this.clip.fadedFilmChannel);
        this.resetDouble(this.clip.sharpen, 0D, this.clip.sharpenChannel);
        this.resetDouble(this.clip.vibrance, 0D, this.clip.vibranceChannel);
        this.resetDouble(this.clip.saturationBase, 0D, this.clip.saturation);
        this.resetTintColor(this.clip.shadowTint, this.clip.shadowTintChannel);
        this.resetTintColor(this.clip.midtoneTint, this.clip.midtoneTintChannel);
        this.resetTintColor(this.clip.highlightTint, this.clip.highlightTintChannel);
        this.resetDouble(this.clip.shadowTintIntensity, ColorClip.DEFAULT_WHEEL_INTENSITY, this.clip.shadowTintIntensityChannel);
        this.resetDouble(this.clip.midtoneTintIntensity, ColorClip.DEFAULT_WHEEL_INTENSITY, this.clip.midtoneTintIntensityChannel);
        this.resetDouble(this.clip.highlightTintIntensity, ColorClip.DEFAULT_WHEEL_INTENSITY, this.clip.highlightTintIntensityChannel);
        this.resetDouble(this.clip.tintBalance, 0D, this.clip.tintBalanceChannel);
    }


    private void resetTintColor(ValueInt property, KeyframeChannel<Color> channel)
    {
        this.resetColorInt(property, Colors.WHITE, channel);
    }


    private void resetBasic()
    {
        this.resetDouble(this.clip.temperature, 0D, this.clip.temperatureChannel);
        this.resetDouble(this.clip.tint, 0D, this.clip.tintChannel);
        this.resetDouble(this.clip.brightnessBase, 0D, this.clip.brightness);
        this.resetDouble(this.clip.contrastBase, 0D, this.clip.contrast);
        this.resetDouble(this.clip.hueBase, 0D, this.clip.hue);
    }


    private void resetWheels()
    {
        this.resetTriple(this.clip.globalRBase, this.clip.globalGBase, this.clip.globalBBase, this.clip.globalR, this.clip.globalG, this.clip.globalB);
        this.resetDouble(this.clip.globalIntensity, ColorClip.DEFAULT_WHEEL_INTENSITY, this.clip.globalIntensityChannel);
        this.resetTriple(this.clip.liftRBase, this.clip.liftGBase, this.clip.liftBBase, this.clip.liftR, this.clip.liftG, this.clip.liftB);
        this.resetDouble(this.clip.liftIntensity, ColorClip.DEFAULT_WHEEL_INTENSITY, this.clip.liftIntensityChannel);
        this.resetTriple(this.clip.gammaRBase, this.clip.gammaGBase, this.clip.gammaBBase, this.clip.gammaR, this.clip.gammaG, this.clip.gammaB);
        this.resetDouble(this.clip.gammaIntensity, ColorClip.DEFAULT_WHEEL_INTENSITY, this.clip.gammaIntensityChannel);
        this.resetTriple(this.clip.gainRBase, this.clip.gainGBase, this.clip.gainBBase, this.clip.gainR, this.clip.gainG, this.clip.gainB);
        this.resetDouble(this.clip.gainIntensity, ColorClip.DEFAULT_WHEEL_INTENSITY, this.clip.gainIntensityChannel);
    }


    private void resetMask()
    {
        this.editor.editMultiple(this.clip.masks, (v) -> v.set(new ColorMaskData()));

        if (!this.clip.masksChannel.isEmpty())
        {
            this.editor.editMultiple(this.clip.masksChannel, KeyframeChannel::removeAll);
        }

        this.editor.editMultiple(this.clip.maskShape, (v) -> v.set(ColorMaskShape.NONE.name()));
        this.editor.editMultiple(this.clip.maskInvert, (v) -> v.set(false));
        this.resetPoint2D(
            this.clip.maskCenter,
            ColorClip.DEFAULT_MASK_CENTER_X,
            ColorClip.DEFAULT_MASK_CENTER_Y,
            this.clip.maskCenterXChannel,
            this.clip.maskCenterYChannel
        );
        this.resetDouble(this.clip.maskSizeX, ColorClip.DEFAULT_MASK_SIZE_X, this.clip.maskSizeXChannel);
        this.resetDouble(this.clip.maskSizeY, ColorClip.DEFAULT_MASK_SIZE_Y, this.clip.maskSizeYChannel);
        this.resetDouble(this.clip.maskRotation, ColorClip.DEFAULT_MASK_ROTATION, this.clip.maskRotationChannel);
        this.resetDouble(this.clip.maskFeather, ColorClip.DEFAULT_MASK_FEATHER, this.clip.maskFeatherChannel);
        this.resetDouble(this.clip.maskOpacity, ColorClip.DEFAULT_MASK_OPACITY, this.clip.maskOpacityChannel);
        this.clip.selectedMaskIndex = -1;
        this.fillMaskUI();
    }


    private void resetOverlay()
    {
        this.resetColorInt(this.clip.overlayColor, Colors.A100, this.clip.overlayColorChannel);
        this.resetDouble(this.clip.overlayAlphaBase, 0D, this.clip.overlayAlpha);
    }


    private void resetTriple(ValueDouble rVal, ValueDouble gVal, ValueDouble bVal, KeyframeChannel<Double> rCh, KeyframeChannel<Double> gCh, KeyframeChannel<Double> bCh)
    {
        this.resetDouble(rVal, 0D, rCh);
        this.resetDouble(gVal, 0D, gCh);
        this.resetDouble(bVal, 0D, bCh);
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.lookPreset.setValue(LookPreset.fromName(this.clip.lookPreset.get()));
        this.fillMaskUI();
    }
}
