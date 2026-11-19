package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightAir;
import mchorse.bbs_mod.forms.forms.lights.values.LightStruct;
import mchorse.bbs_mod.forms.forms.lights.values.LightStyle;
import mchorse.bbs_mod.forms.forms.lights.values.LightToon;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Built-in lighting presets stamping shared dials and syncing keyframe runtime copies.
 */
public final class LightPresets
{
    private static final List<Preset> PRESETS = new ArrayList<>();

    static
    {
        PRESETS.add(new Preset("soft_key", LightKeys.PRESET_SOFT_KEY));
        PRESETS.add(new Preset("hard_key", LightKeys.PRESET_HARD_KEY));
        PRESETS.add(new Preset("rim", LightKeys.PRESET_RIM));
        PRESETS.add(new Preset("noir", LightKeys.PRESET_NOIR));
        PRESETS.add(new Preset("anime", LightKeys.PRESET_ANIME));
        PRESETS.add(new Preset("foggy", LightKeys.PRESET_FOGGY));
        PRESETS.add(new Preset("blender_rim", LightKeys.PRESET_BLENDER_RIM));
    }


    public static List<Preset> all()
    {
        return Collections.unmodifiableList(PRESETS);
    }


    public static List<String> labels()
    {
        List<String> labels = new ArrayList<>();

        for (Preset preset : PRESETS)
        {
            labels.add(preset.label.get());
        }

        return labels;
    }


    public static Preset byId(String id)
    {
        for (Preset preset : PRESETS)
        {
            if (preset.id.equals(id))
            {
                return preset;
            }
        }

        return null;
    }


    public static Preset byLabel(String label)
    {
        for (Preset preset : PRESETS)
        {
            if (preset.label.get().equals(label))
            {
                return preset;
            }
        }

        return null;
    }


    /**
     * Stamps the named preset onto {@code form} and synchronizes grouped runtime struct values.
     */
    public static void apply(LightForm form, String id)
    {
        Preset preset = byId(id);

        if (form == null || preset == null)
        {
            return;
        }

        LightAir air = form.air.getOriginalValue();
        LightStyle style = form.style.getOriginalValue();
        LightToon toon = form.toon.getOriginalValue();

        form.air.preNotify();
        form.style.preNotify();
        form.toon.preNotify();

        form.shadows.set(true);
        form.useTemperature.set(true);
        form.falloffPhysical.set(false);
        air.haze = 0F;
        toon.enabled = false;
        toon.softness = 0.03F;
        toon.shadowTint = 0.6F;
        toon.shadowLevel = 0.22F;

        if (form instanceof PointLightForm point)
        {
            point.sourceRadius.set(0.25F);
        }
        else if (form instanceof SpotLightForm spot)
        {
            spot.sourceRadius.set(0.25F);
        }

        applyPresetFields(preset.id, form, air, style, toon);

        syncRuntime(form.air);
        syncRuntime(form.style);
        syncRuntime(form.toon);

        form.air.postNotify();
        form.style.postNotify();
        form.toon.postNotify();

        form.preset.set(preset.id);
        form.presetTweaked.set(false);
    }


    /**
     * Copies original grouped struct fields into any active keyframe runtime copy.
     */
    public static void syncRuntime(BaseValueBasic<?> group)
    {
        if (group != null && group.getRuntimeValue() instanceof LightStruct<?> runtime
            && group.getOriginalValue() instanceof LightStruct<?> original)
        {
            runtime.setFields(original.fields());
        }
    }


    private static void applyPresetFields(String id, LightForm form, LightAir air, LightStyle style, LightToon toon)
    {
        switch (id)
        {
            case "soft_key" ->
            {
                form.intensity.set(5F);
                form.shadowSoftness.set(1F);
                form.temperature.set(5200F);
                style.rim = 0F;
            }
            case "hard_key" ->
            {
                form.intensity.set(6F);
                form.shadowSoftness.set(0F);
                form.temperature.set(5600F);
                style.rim = 0F;
            }
            case "rim" ->
            {
                form.intensity.set(3F);
                form.shadowSoftness.set(0.3F);
                form.temperature.set(6500F);
                style.rim = 1.4F;
            }
            case "noir" ->
            {
                form.intensity.set(7F);
                form.shadowSoftness.set(0F);
                form.temperature.set(6800F);
                style.rim = 0.3F;
                air.haze = 0.6F;
            }
            case "anime" ->
            {
                form.intensity.set(5F);
                form.shadowSoftness.set(0.05F);
                form.temperature.set(4800F);
                toon.enabled = true;
                toon.softness = 0.03F;
                toon.shadowTint = 0.65F;
                toon.shadowLevel = 0.22F;
                style.rim = 1.2F;
            }
            case "foggy" ->
            {
                form.intensity.set(4F);
                form.shadowSoftness.set(0.5F);
                form.temperature.set(3200F);
                air.haze = 1.5F;
                style.rim = 0F;
            }
            case "blender_rim" ->
            {
                form.intensity.set(8F);
                form.shadowSoftness.set(1F);
                form.temperature.set(5600F);
                form.falloffPhysical.set(true);
                style.rim = 0.6F;
            }
            default ->
            {}
        }
    }


    private LightPresets()
    {}


    /**
     * Preset descriptor pairing serialized id with localized UI label.
     */
    public static final class Preset
    {
        public final String id;
        public final IKey label;


        private Preset(String id, IKey label)
        {
            this.id = id;
            this.label = label;
        }
    }
}
