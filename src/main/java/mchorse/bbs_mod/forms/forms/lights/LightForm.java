package mchorse.bbs_mod.forms.forms.lights;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.values.LightAir;
import mchorse.bbs_mod.forms.forms.lights.values.LightFactories;
import mchorse.bbs_mod.forms.forms.lights.values.LightStyle;
import mchorse.bbs_mod.forms.forms.lights.values.LightToon;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.UUID;

/**
 * Shared base for all LezyLight form types.
 */
public abstract class LightForm extends Form
{
    public final ValueColor color = new ValueColor("color", new Color(1F, 1F, 1F, 1F));
    public final ValueFloat intensity = new ValueFloat("intensity", 1.5F, 0F, 50F);
    public final ValueFloat range = new ValueFloat("range", 10F, 0.1F, 256F);
    public final ValueBoolean falloffPhysical = new ValueBoolean("falloff_physical", false);
    public final ValueBoolean useTemperature = new ValueBoolean("use_temperature", false);
    public final ValueFloat temperature = new ValueFloat("temperature", 5600F, 1000F, 15000F);
    public final ValueBoolean shadows = new ValueBoolean("shadows", true);
    public final ValueFloat shadowSoftness = new ValueFloat("shadow_softness", 1F, 0F, 2F);
    public final BaseKeyframeFactoryValue<LightAir> air = LightFactories.air();
    public final BaseKeyframeFactoryValue<LightStyle> style = LightFactories.style();
    public final BaseKeyframeFactoryValue<LightToon> toon = LightFactories.toon();
    public final ValueFloat flicker = new ValueFloat("flicker", 0F, 0F, 1F);
    public final ValueFloat flickerSpeed = new ValueFloat("flicker_speed", 1F, 0.05F, 20F);
    public final ValueInt iesProfile = new ValueInt("ies_profile", 0, 0, 3);
    public final ValueFloat flare = new ValueFloat("flare", 0F, 0F, 1F);
    public final ValueInt flareStyle = new ValueInt("flare_style", 0, 0, 8);
    public final ValueBoolean affectBlocks = new ValueBoolean("affect_blocks", true);
    public final ValueBoolean affectEntities = new ValueBoolean("affect_entities", true);
    public final ValueStringKeys groups = new ValueStringKeys("groups");
    public final ValueBoolean groupFilter = new ValueBoolean("group_filter", false);
    public final ValueString vfxId = new ValueString("vfx_id", "");
    public final ValueString preset = new ValueString("preset", "");
    public final ValueBoolean presetTweaked = new ValueBoolean("preset_tweaked", false);


    /**
     * Computes normalised approximate blackbody colour for {@code kelvin} in [1000, 15000].
     */
    public static Color blackbody(float kelvin)
    {
        float t = Math.max(1000F, Math.min(15000F, kelvin)) / 100F;
        float r;
        float g;
        float b;

        if (t <= 66F)
        {
            r = 1F;
            g = clamp01((float) (0.39008157876901960784D * Math.log(t) - 0.63184144378862745098D));
            b = t <= 19F ? 0F : clamp01((float) (0.54320678911019607843D * Math.log(t - 10F) - 1.19625408914D));
        }
        else
        {
            r = clamp01((float) (1.29293618606274509804D * Math.pow(t - 60F, -0.1332047592D)));
            g = clamp01((float) (1.12989086089529411765D * Math.pow(t - 60F, -0.0755148492D)));
            b = 1F;
        }

        float max = Math.max(r, Math.max(g, b));

        if (max > 0F)
        {
            r /= max;
            g /= max;
            b /= max;
        }

        return new Color(r, g, b, 1F);
    }


    private static float clamp01(float v)
    {
        return v < 0F ? 0F : (v > 1F ? 1F : v);
    }


    public LightForm()
    {
        super();

        this.add(this.color);
        this.add(this.intensity);
        this.add(this.range);
        this.add(this.falloffPhysical);
        this.add(this.useTemperature);
        this.add(this.temperature);
        this.add(this.shadows);
        this.add(this.shadowSoftness);
        this.add(this.air);
        this.add(this.style);
        this.add(this.toon);
        this.add(this.flicker);
        this.add(this.flickerSpeed);
        this.add(this.iesProfile);
        this.add(this.flare);
        this.add(this.flareStyle);
        this.add(this.affectBlocks);
        this.add(this.affectEntities);
        this.add(this.groups);
        this.add(this.groupFilter);
        this.add(this.vfxId);
        this.add(this.preset);
        this.add(this.presetTweaked);

        this.vfxId.invisible();
        this.preset.invisible();
        this.presetTweaked.invisible();

        this.visible.postCallback((value, flag) ->
        {
            if (!this.visible.get())
            {
                LightRegistry.clearByFormId(this.ensureVfxId());
            }
        });
    }


    /**
     * Mints and returns the persistent serialized identity for this light form.
     */
    public String ensureVfxId()
    {
        if (this.vfxId.get().isEmpty())
        {
            this.vfxId.set(UUID.randomUUID().toString());
        }

        return this.vfxId.get();
    }


    /**
     * Returns the emitted colour with colour temperature folded in when enabled.
     */
    public Color effectiveColor()
    {
        Color tint = this.color.get();

        if (!this.useTemperature.get())
        {
            return tint;
        }

        Color kelvin = blackbody(this.temperature.get());

        return new Color(kelvin.r * tint.r, kelvin.g * tint.g, kelvin.b * tint.b, tint.a);
    }
}
