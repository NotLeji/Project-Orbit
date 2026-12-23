package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.ShaderClip;
import mchorse.bbs_mod.camera.clips.screen.ShaderPreset;
import mchorse.bbs_mod.graphics.screen.CustomShaderRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/**
 * Editor panel for {@link ShaderClip}.
 */
public class UIShaderClip extends UIKeyframedScreenClip<ShaderClip>
{
    public UICirculate preset;
    public UITextbox shaderPath;
    public UIButton reloadShader;
    public UILabel statusLabel;
    public UITrackpad intensity;
    public UITrackpad param1;
    public UITrackpad param2;
    public UITrackpad param3;
    public UITrackpad param4;
    public UILabel param1Label;
    public UILabel param2Label;
    public UILabel param3Label;
    public UILabel param4Label;
    public UIColor color1;
    public UIColor color2;
    public UITrackpad centerX;
    public UITrackpad centerY;
    public UITrackpad speed;


    public UIShaderClip(ShaderClip clip, IUIClipsDelegate editor)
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
        return "shader_clip_keyframes";
    }


    @Override
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section params = new UIKeyframeSheet.Section("shader/params", IKey.raw("Shader Parameters"), Icons.FILTER, 0x66AAFF);

        return List.of(
            new TrackSpec(params, "intensity", IKey.raw("Intensity"), Colors.WHITE & Colors.RGB, Icons.LIGHT, this.clip.intensity, null),
            new TrackSpec(params, "param1", IKey.raw("Param 1"), Colors.RED, Icons.PROPERTIES, this.clip.param1, null),
            new TrackSpec(params, "param2", IKey.raw("Param 2"), Colors.GREEN, Icons.PROPERTIES, this.clip.param2, null),
            new TrackSpec(params, "param3", IKey.raw("Param 3"), Colors.BLUE, Icons.PROPERTIES, this.clip.param3, null),
            new TrackSpec(params, "param4", IKey.raw("Param 4"), Colors.YELLOW, Icons.PROPERTIES, this.clip.param4, null),
            new TrackSpec(params, "color_1", IKey.raw("Primary Color"), Colors.CYAN, Icons.BUCKET, this.clip.color1Channel, null),
            new TrackSpec(params, "color_2", IKey.raw("Secondary Color"), Colors.MAGENTA, Icons.BUCKET, this.clip.color2Channel, null),
            new TrackSpec(params, "center_x", IKey.raw("Center X"), Colors.RED, Icons.ALL_DIRECTIONS, this.clip.centerX, null),
            new TrackSpec(params, "center_y", IKey.raw("Center Y"), Colors.GREEN, Icons.ALL_DIRECTIONS, this.clip.centerY, null),
            new TrackSpec(params, "speed", IKey.raw("Speed"), Colors.ORANGE, Icons.TIME, this.clip.speed, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.preset = this.bind(new UICirculate((b) ->
        {
            ShaderPreset selected = ShaderPreset.fromOrdinal(b.getValue());

            this.editor.editMultiple(this.clip.preset, (v) -> v.set(selected.ordinal()));
            this.editor.editMultiple(this.clip.param1Base, (v) -> v.set(selected.defaultParam1));
            this.editor.editMultiple(this.clip.param2Base, (v) -> v.set(selected.defaultParam2));
            this.editor.editMultiple(this.clip.param3Base, (v) -> v.set(selected.defaultParam3));
            this.editor.editMultiple(this.clip.param4Base, (v) -> v.set(selected.defaultParam4));
            this.editor.editMultiple(this.clip.color1, (v) -> v.set(selected.defaultColor1));
            this.editor.editMultiple(this.clip.color2, (v) -> v.set(selected.defaultColor2));
            this.updatePresetLabels();
            this.fillData();
        }), () ->
        {
            this.preset.setValue(this.clip.preset.get());
            this.updatePresetLabels();
        });

        for (ShaderPreset p : ShaderPreset.values())
        {
            this.preset.addLabel(IKey.raw(p.getLabel()));
        }

        this.preset.tooltip(IKey.raw("Choose a built-in screen shader preset or load a custom .fsh file"));

        this.shaderPath = this.bind(new UITextbox(256, (text) ->
        {
            String trimmed = text.trim();
            Link link = trimmed.isEmpty() ? null : Link.create(trimmed);

            this.editor.editMultiple(this.clip.shader, (v) -> v.set(link));
            CustomShaderRenderer.reload(link);
            this.updateShaderStatus();
        }), () ->
        {
            Link link = this.clip.shader.get();

            this.shaderPath.setText(link == null ? "" : link.toString());
            this.updateShaderStatus();
        });
        this.shaderPath.placeholder(IKey.raw("assets:shaders/custom.fsh"));
        this.shaderPath.tooltip(IKey.raw("Resource path to a custom GLSL fragment shader (assets:shaders/<name>.fsh)"));

        this.reloadShader = new UIButton(IKey.raw("Reload .fsh"), (b) ->
        {
            CustomShaderRenderer.reload(this.clip.shader.get());
            this.updateShaderStatus();
        });
        this.reloadShader.tooltip(IKey.raw("Recompile and hot-reload the custom .fsh shader from disk"));

        this.statusLabel = UI.label(IKey.raw(""));

        this.intensity = this.autoTrackpad(this.clip.intensityBase, ShaderClip.DEFAULT_INTENSITY, this.clip.intensity).limit(0D, 4D).values(0.05D, 0.01D, 0.25D);
        this.intensity.tooltip(IKey.raw("Overall blend strength of the shader effect (0 = off)"));
        this.param1 = this.autoTrackpad(this.clip.param1Base, ShaderClip.DEFAULT_PARAM1, this.clip.param1).limit(-1000D, 1000D).values(0.05D, 0.01D, 0.25D);
        this.param1.tooltip(IKey.raw("Preset parameter 1 (label updates per selected preset)"));
        this.param2 = this.autoTrackpad(this.clip.param2Base, ShaderClip.DEFAULT_PARAM2, this.clip.param2).limit(-1000D, 1000D).values(0.05D, 0.01D, 0.25D);
        this.param2.tooltip(IKey.raw("Preset parameter 2 (label updates per selected preset)"));
        this.param3 = this.autoTrackpad(this.clip.param3Base, ShaderClip.DEFAULT_PARAM3, this.clip.param3).limit(-1000D, 1000D).values(0.05D, 0.01D, 0.25D);
        this.param3.tooltip(IKey.raw("Preset parameter 3 (label updates per selected preset)"));
        this.param4 = this.autoTrackpad(this.clip.param4Base, ShaderClip.DEFAULT_PARAM4, this.clip.param4).limit(-1000D, 1000D).values(0.05D, 0.01D, 0.25D);
        this.param4.tooltip(IKey.raw("Preset parameter 4 (label updates per selected preset)"));

        this.param1Label = UI.label(IKey.raw("Param 1"));
        this.param2Label = UI.label(IKey.raw("Param 2"));
        this.param3Label = UI.label(IKey.raw("Param 3"));
        this.param4Label = UI.label(IKey.raw("Param 4"));

        this.color1 = this.autoColorInt(this.clip.color1, Colors.WHITE, this.clip.color1Channel).withAlpha();
        this.color1.tooltip(IKey.raw("Primary shader tint color with alpha"));
        this.color2 = this.autoColorInt(this.clip.color2, Colors.A100, this.clip.color2Channel).withAlpha();
        this.color2.tooltip(IKey.raw("Secondary shader tint color with alpha"));
        this.centerX = this.autoTrackpad(this.clip.centerXBase, ShaderClip.DEFAULT_CENTER, this.clip.centerX).limit(0D, 1D).values(0.02D, 0.005D, 0.1D);
        this.centerX.tooltip(IKey.raw("Horizontal screen focal center (0 = left, 1 = right)"));
        this.centerY = this.autoTrackpad(this.clip.centerYBase, ShaderClip.DEFAULT_CENTER, this.clip.centerY).limit(0D, 1D).values(0.02D, 0.005D, 0.1D);
        this.centerY.tooltip(IKey.raw("Vertical screen focal center (0 = bottom, 1 = top)"));
        this.speed = this.autoTrackpad(this.clip.speedBase, ShaderClip.DEFAULT_SPEED, this.clip.speed).limit(-10D, 10D).values(0.1D, 0.02D, 0.5D);
        this.speed.tooltip(IKey.raw("Animation time multiplier (negative reverses shader motion)"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection shaderSection = this.section(
            IKey.raw("Shader"),
            UI.labelRow(IKey.raw("Preset"), this.preset),
            UI.labelRow(IKey.raw("Intensity"), this.intensity),
            this.shaderPath,
            this.reloadShader,
            this.statusLabel
        );
        this.withResetMenu(shaderSection, "Shader", this::resetAllValues);

        UISection paramsSection = this.section(
            IKey.raw("Parameters"),
            UI.row(this.param1Label, this.param1),
            UI.row(this.param2Label, this.param2),
            UI.row(this.param3Label, this.param3),
            UI.row(this.param4Label, this.param4)
        );

        UISection styleSection = this.section(
            IKey.raw("Colors & Center"),
            UI.labelRow(IKey.raw("Color 1"), this.color1),
            UI.labelRow(IKey.raw("Color 2"), this.color2),
            UI.labelRow(IKey.raw("Center X"), this.centerX),
            UI.labelRow(IKey.raw("Center Y"), this.centerY),
            UI.labelRow(IKey.raw("Time Speed"), this.speed)
        );

        this.panels.add(shaderSection, paramsSection, styleSection);
        this.panels.add(this.section(IKey.raw("Keyframes"), this.edit));

        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        ShaderPreset p = ShaderPreset.fromOrdinal(this.clip.preset.get());

        this.resetDouble(this.clip.intensityBase, ShaderClip.DEFAULT_INTENSITY, this.clip.intensity);
        this.resetDouble(this.clip.param1Base, p.defaultParam1, this.clip.param1);
        this.resetDouble(this.clip.param2Base, p.defaultParam2, this.clip.param2);
        this.resetDouble(this.clip.param3Base, p.defaultParam3, this.clip.param3);
        this.resetDouble(this.clip.param4Base, p.defaultParam4, this.clip.param4);
        this.resetColorInt(this.clip.color1, p.defaultColor1, this.clip.color1Channel);
        this.resetColorInt(this.clip.color2, p.defaultColor2, this.clip.color2Channel);
        this.resetDouble(this.clip.centerXBase, ShaderClip.DEFAULT_CENTER, this.clip.centerX);
        this.resetDouble(this.clip.centerYBase, ShaderClip.DEFAULT_CENTER, this.clip.centerY);
        this.resetDouble(this.clip.speedBase, ShaderClip.DEFAULT_SPEED, this.clip.speed);
    }


    private void updatePresetLabels()
    {
        ShaderPreset p = ShaderPreset.fromOrdinal(this.clip.preset.get());

        this.param1Label.label = IKey.raw(p.param1Label);
        this.param2Label.label = IKey.raw(p.param2Label);
        this.param3Label.label = IKey.raw(p.param3Label);
        this.param4Label.label = IKey.raw(p.param4Label);

        boolean custom = p == ShaderPreset.CUSTOM_FILE;

        this.shaderPath.setVisible(custom);
        this.reloadShader.setVisible(custom);
        this.statusLabel.setVisible(custom);
        this.updateShaderStatus();
    }


    private void updateShaderStatus()
    {
        Link link = this.clip.shader.get();

        if (link == null)
        {
            this.statusLabel.label = IKey.raw("Set assets:shaders/<name>.fsh");

            return;
        }

        String error = CustomShaderRenderer.getLastError(link);

        this.statusLabel.label = error == null ? IKey.raw("Shader ready") : IKey.raw("Error: " + error);
    }
}
