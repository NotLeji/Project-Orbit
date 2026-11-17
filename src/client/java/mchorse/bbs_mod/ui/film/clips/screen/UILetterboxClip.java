package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.AspectRatioPreset;
import mchorse.bbs_mod.camera.clips.screen.LetterboxClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Arrays;
import java.util.List;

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
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section bars = new UIKeyframeSheet.Section("letterbox/bars", IKey.raw("Bar Size & Shape"), Icons.FULLSCREEN, 0x40bfff);
        UIKeyframeSheet.Section transform = new UIKeyframeSheet.Section("letterbox/transform", IKey.raw("Transform"), Icons.ALL_DIRECTIONS, Colors.ORANGE);

        return List.of(
            new TrackSpec(bars, "height", IKey.raw("Height"), 0x40bfff, Icons.VERTICAL, this.clip.heightChannel, null),
            new TrackSpec(bars, "width", IKey.raw("Width"), Colors.CYAN, Icons.HORIZONTAL, this.clip.widthChannel, null),
            new TrackSpec(bars, "smoothness", IKey.raw("Smoothness"), Colors.YELLOW, Icons.FADING, this.clip.smoothnessChannel, null),
            new TrackSpec(bars, "color", IKey.raw("Color"), Colors.WHITE & Colors.RGB, Icons.BUCKET, this.clip.colorChannel, null),
            new TrackSpec(transform, "rotation", IKey.raw("Rotation"), Colors.MAGENTA, Icons.ORBIT, this.clip.rotationChannel, null),
            new TrackSpec(transform, "zoom", IKey.raw("Zoom"), Colors.ORANGE, Icons.SCALE, this.clip.zoomChannel, null),
            new TrackSpec(transform, "offsetX", IKey.raw("Offset X"), Colors.RED, Icons.X, this.clip.offsetXChannel, null),
            new TrackSpec(transform, "offsetY", IKey.raw("Offset Y"), Colors.GREEN, Icons.Y, this.clip.offsetYChannel, null)
        );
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

                if (this.isAutoTrackEnabled())
                {
                    this.insertAutoKeyframe(this.clip.heightChannel, this.clip.height.get());
                    this.insertAutoKeyframe(this.clip.widthChannel, this.clip.width.get());
                }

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
        this.withResetMenu(this.aspectPreset, "Preset", () -> this.editor.editMultiple(this.clip.aspectPreset, (v) -> v.set(AspectRatioPreset.CUSTOM.ordinal())));

        this.height = this.bind(new UITrackpad((v) ->
        {
            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(this.clip.heightChannel, v);
            }
            else
            {
                this.editor.editMultiple(this.clip.height, (d) -> d.set(v));
            }

            this.editor.editMultiple(this.clip.aspectPreset, (a) -> a.set(AspectRatioPreset.CUSTOM.ordinal()));
            this.aspectPreset.setValue(AspectRatioPreset.CUSTOM);
        }).limit(0D, 1.5D).values(0.01D, 0.05D, 0.1D), () ->
        {
            this.height.setValue(this.clip.heightChannel.isEmpty() ? this.clip.height.get() : this.clip.heightChannel.interpolate(this.getRelativeCursor()));
        });
        this.height.tooltip(IKey.raw("Bar thickness (0.48 = standard 2.39:1 cinema scope)"));
        this.withResetMenu(this.height, "Height", () -> this.resetDouble(this.clip.height, LetterboxClip.DEFAULT_HEIGHT, this.clip.heightChannel));

        this.width = this.bind(new UITrackpad((v) ->
        {
            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(this.clip.widthChannel, v);
            }
            else
            {
                this.editor.editMultiple(this.clip.width, (d) -> d.set(v));
            }

            this.editor.editMultiple(this.clip.aspectPreset, (a) -> a.set(AspectRatioPreset.CUSTOM.ordinal()));
            this.aspectPreset.setValue(AspectRatioPreset.CUSTOM);
        }).limit(0D, 1D).values(0.01D, 0.05D, 0.1D), () ->
        {
            this.width.setValue(this.clip.widthChannel.isEmpty() ? this.clip.width.get() : this.clip.widthChannel.interpolate(this.getRelativeCursor()));
        });
        this.width.tooltip(IKey.raw("Bar width coverage"));
        this.withResetMenu(this.width, "Width", () -> this.resetDouble(this.clip.width, LetterboxClip.DEFAULT_WIDTH, this.clip.widthChannel));

        this.smoothness = this.autoOverrideTrackpad(this.clip.smoothness, 0D, this.clip.smoothnessChannel).limit(0D, 1D).values(0.02D, 0.05D, 0.1D);
        this.smoothness.tooltip(IKey.raw("Inner edge gradient feathering (0 = solid hard bars, 1 = full soft fade)"));

        this.color = this.autoColor(this.clip.color, this.clip.colorChannel);
        this.color.tooltip(IKey.raw("Letterbox bar color (default black)"));

        this.rotation = this.autoOverrideTrackpad(this.clip.rotation, 0D, this.clip.rotationChannel).limit(-180D, 180D).values(1D, 0.25D, 5D);
        this.rotation.tooltip(IKey.raw("Frame rotation angle in degrees"));

        this.zoom = this.autoOverrideTrackpad(this.clip.zoom, 1D, this.clip.zoomChannel).limit(0.01D, 10D).values(0.05D, 0.01D, 0.2D);
        this.zoom.tooltip(IKey.raw("Frame scale zoom multiplier"));

        this.offsetX = this.autoOverrideTrackpad(this.clip.offsetX, 0D, this.clip.offsetXChannel).limit(-2D, 2D).values(0.02D, 0.005D, 0.1D);
        this.offsetX.tooltip(IKey.raw("Horizontal bar frame offset"));

        this.offsetY = this.autoOverrideTrackpad(this.clip.offsetY, 0D, this.clip.offsetYChannel).limit(-2D, 2D).values(0.02D, 0.005D, 0.1D);
        this.offsetY.tooltip(IKey.raw("Vertical bar frame offset"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection bars = this.section(IKey.raw("Bar Size & Shape"), this.aspectPreset, this.height, this.width, this.smoothness);
        this.withResetMenu(bars, "Bar Size & Shape", this::resetBars);

        UISection transform = this.section(
            IKey.raw("Transform"),
            UI.labelRow(IKey.raw("Rotation"), this.rotation),
            UI.labelRow(IKey.raw("Zoom"), this.zoom),
            UI.labelRow(IKey.raw("Offset X"), this.offsetX),
            UI.labelRow(IKey.raw("Offset Y"), this.offsetY)
        );
        this.withResetMenu(transform, "Transform", this::resetTransform);

        UISection colorSection = this.section(IKey.raw("Color"), this.color);
        this.withResetMenu(colorSection, "Color", this::resetBarColor);

        this.panels.add(bars, transform, colorSection);
        this.panels.add(this.section(IKey.raw("Animate with Keyframes"), this.edit).tooltip(
            IKey.raw("Optional: animate bar height, width, rotation, and color over time")
        ));
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Bar Size & Shape"), () -> this.runReset(this::resetBars));
            menu.action(Icons.REFRESH, IKey.raw("Reset Transform"), () -> this.runReset(this::resetTransform));
            menu.action(Icons.REFRESH, IKey.raw("Reset Color"), () -> this.runReset(this::resetBarColor));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        this.resetBars();
        this.resetTransform();
        this.resetBarColor();
    }


    private void resetBars()
    {
        this.editor.editMultiple(this.clip.aspectPreset, (v) -> v.set(AspectRatioPreset.CUSTOM.ordinal()));
        this.resetDouble(this.clip.height, LetterboxClip.DEFAULT_HEIGHT, this.clip.heightChannel);
        this.resetDouble(this.clip.width, LetterboxClip.DEFAULT_WIDTH, this.clip.widthChannel);
        this.resetDouble(this.clip.smoothness, 0D, this.clip.smoothnessChannel);
    }


    private void resetTransform()
    {
        this.resetDouble(this.clip.rotation, 0D, this.clip.rotationChannel);
        this.resetDouble(this.clip.zoom, 1D, this.clip.zoomChannel);
        this.resetDouble(this.clip.offsetX, 0D, this.clip.offsetXChannel);
        this.resetDouble(this.clip.offsetY, 0D, this.clip.offsetYChannel);
    }


    private void resetBarColor()
    {
        this.resetColorValue(this.clip.color, Color.rgba(Colors.A100), this.clip.colorChannel);
    }


    @Override
    public void fillData()
    {
        super.fillData();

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
