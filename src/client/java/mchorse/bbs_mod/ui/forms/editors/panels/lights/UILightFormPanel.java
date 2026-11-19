package mchorse.bbs_mod.ui.forms.editors.panels.lights;

import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.LightKeys;
import mchorse.bbs_mod.lezylight.LightPresets;
import mchorse.bbs_mod.lezylight.collect.FormLightCollector;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UISliderTrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * Primary light editor tab covering preset, exposure, shape sections, shadows, and targets.
 */
public abstract class UILightFormPanel <T extends LightForm> extends UILightPanelBase<T>
{
    public final UIToggle advancedToggle;
    public final UIButton preset;
    public final UIColor color;
    public final UITrackpad intensity;
    public final UITrackpad range;
    public final UIToggle falloffPhysical;
    public final UISliderTrackpad flicker;
    public final UITrackpad flickerSpeed;
    public final UIToggle useTemperature;
    public final UITrackpad temperature;
    public final UIToggle shadows;
    public final UITrackpad shadowSoftness;
    public final UICirculate iesProfile;
    public final UIToggle affectBlocks;
    public final UIToggle affectEntities;


    public UILightFormPanel(UIForm editor)
    {
        super(editor);

        this.advancedToggle = new UIToggle(LightKeys.ADVANCED, (t) -> this.setAdvanced(t.getValue()));
        this.advancedToggle.tooltip(LightKeys.ADVANCED_TOOLTIP);
        this.advancedToggle.setValue(isAdvanced());

        this.preset = new UIButton(LightKeys.PRESET_CUSTOM, (b) -> this.openPresets());
        this.preset.tooltip(LightKeys.PRESET_TOOLTIP);

        this.color = new UIColor(this.dial((v) -> this.form.color.set(new Color().set(v)))).withAlpha();
        this.color.tooltip(LightKeys.COLOUR_TOOLTIP);

        this.intensity = this.trackpad((v) -> this.form.intensity.set(v.floatValue()), 0F, 50F, 0.05F, LightKeys.INTENSITY_TOOLTIP);
        this.range = this.trackpad((v) -> this.form.range.set(v.floatValue()), 0.1F, 256F, 0.5F, LightKeys.RANGE_TOOLTIP);
        this.falloffPhysical = this.toggle(LightKeys.FALLOFF, (t) -> this.form.falloffPhysical.set(t.getValue()), LightKeys.FALLOFF_TOOLTIP);
        this.flicker = this.slider((v) -> this.form.flicker.set(v.floatValue()), 0F, 1F, 0.02F, LightKeys.FLICKER_TOOLTIP);
        this.flickerSpeed = this.trackpad((v) -> this.form.flickerSpeed.set(v.floatValue()), 0.05F, 20F, 0.05F, LightKeys.FLICKER_TEMPO_TOOLTIP);
        this.useTemperature = this.toggle(LightKeys.USE_TEMPERATURE, (t) -> this.form.useTemperature.set(t.getValue()), LightKeys.USE_TEMPERATURE_TOOLTIP);
        this.temperature = this.trackpad((v) -> this.form.temperature.set(v.floatValue()), 1000F, 15000F, 50F, LightKeys.TEMPERATURE_TOOLTIP);
        this.shadows = this.toggle(LightKeys.CAST_SHADOWS, (t) -> this.form.shadows.set(t.getValue()), LightKeys.CAST_SHADOWS_TOOLTIP);
        this.shadowSoftness = this.trackpad((v) -> this.form.shadowSoftness.set(v.floatValue()), 0F, 2F, 0.02F, LightKeys.SOFTNESS_TOOLTIP);
        this.iesProfile = this.circulate((b) -> this.form.iesProfile.set(b.getValue()), LightKeys.BEAM_PROFILE_TOOLTIP,
            LightKeys.IES_NONE, LightKeys.IES_DOWNLIGHT, LightKeys.IES_BATWING, LightKeys.IES_RING);
        this.affectBlocks = this.toggle(LightKeys.LIGHT_BLOCKS, (t) -> this.form.affectBlocks.set(t.getValue()), LightKeys.LIGHT_BLOCKS_TOOLTIP);
        this.affectEntities = this.toggle(LightKeys.LIGHT_ENTITIES, (t) -> this.form.affectEntities.set(t.getValue()), LightKeys.LIGHT_ENTITIES_TOOLTIP);
    }


    protected boolean supportsPresets()
    {
        return true;
    }


    protected boolean supportsShadows()
    {
        return true;
    }


    protected boolean supportsFalloffToggle()
    {
        return true;
    }


    protected void buildLightTab(UILightSection... shape)
    {
        if (this.supportsPresets())
        {
            UILightSection look = this.section(LightKeys.SECTION_LOOK);

            look.row(this.preset);
            this.options.add(look.section);
        }

        UILightSection light = this.section(LightKeys.SECTION_LIGHT);

        light.row(row(LightKeys.COLOUR, this.color));
        light.row(row(LightKeys.INTENSITY, this.intensity));
        light.row(row(LightKeys.RANGE, this.range));

        if (this.supportsFalloffToggle())
        {
            light.row(advancedOr(() -> this.form.falloffPhysical.get()), this.falloffPhysical);
        }

        light.row(advancedOr(() -> this.form.flicker.get() > 0F), row(LightKeys.FLICKER, this.flicker));
        light.row(() -> this.form.flicker.get() > 0F, row(LightKeys.FLICKER_TEMPO, this.flickerSpeed));
        light.row(this.useTemperature);
        light.row(() -> this.form.useTemperature.get(), row(LightKeys.TEMPERATURE, this.temperature));
        light.row(advancedOr(() -> this.form.iesProfile.get() != 0), row(LightKeys.BEAM_PROFILE, this.iesProfile));

        this.options.add(light.section);

        for (UILightSection section : shape)
        {
            this.options.add(section.section);
        }

        if (this.supportsShadows())
        {
            UILightSection shadowing = this.section(LightKeys.SECTION_SHADOWS);

            shadowing.row(this.shadows);
            shadowing.row(() -> this.form.shadows.get(), row(LightKeys.SOFTNESS, this.shadowSoftness));
            this.options.add(shadowing.section);
        }

        UILightSection affects = this.section(LightKeys.SECTION_AFFECTS);

        affects.row(this.affectBlocks);
        affects.row(this.affectEntities);
        this.options.add(affects.section);
        this.options.prepend(this.advancedToggle);
    }


    /**
     * Updates the preset button label from the current form preset and tweaked state.
     */
    public void refreshPreset()
    {
        if (this.form == null)
        {
            return;
        }

        LightPresets.Preset stamped = LightPresets.byId(this.form.preset.get());

        this.preset.label = stamped == null
            ? LightKeys.PRESET_CUSTOM
            : IKey.constant(stamped.label.get() + (this.form.presetTweaked.get() ? " *" : ""));
    }


    @Override
    public void startEdit(T form)
    {
        this.advancedToggle.setValue(isAdvanced());
        this.color.setColor(form.color.get().getARGBColor());
        this.intensity.setValue(form.intensity.get());
        this.range.setValue(form.range.get());
        this.falloffPhysical.setValue(form.falloffPhysical.get());
        this.flicker.setValue(form.flicker.get());
        this.flickerSpeed.setValue(form.flickerSpeed.get());
        this.useTemperature.setValue(form.useTemperature.get());
        this.temperature.setValue(form.temperature.get());
        this.shadows.setValue(form.shadows.get());
        this.shadowSoftness.setValue(form.shadowSoftness.get());
        this.iesProfile.setValue(form.iesProfile.get());
        this.affectBlocks.setValue(form.affectBlocks.get());
        this.affectEntities.setValue(form.affectEntities.get());

        super.startEdit(form);
        this.refreshPreset();
    }


    private void openPresets()
    {
        if (this.form == null)
        {
            return;
        }

        UIListOverlayPanel list = new UIListOverlayPanel(LightKeys.SECTION_LOOK, (label) ->
        {
            LightPresets.Preset picked = LightPresets.byLabel(label);

            if (picked != null)
            {
                LightPresets.apply(this.form, picked.id);
                FormLightCollector.refreshFromForm(this.form);
                this.refreshEditor();
            }
        });

        list.addValues(LightPresets.labels());

        LightPresets.Preset stamped = LightPresets.byId(this.form.preset.get());

        if (stamped != null)
        {
            list.setValue(stamped.label.get());
        }

        UIOverlay.addOverlay(this.getContext(), list, 200, 0.6F);
    }
}
