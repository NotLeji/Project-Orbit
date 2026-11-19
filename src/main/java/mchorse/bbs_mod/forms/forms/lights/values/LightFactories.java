package mchorse.bbs_mod.forms.forms.lights.values;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Grouped light keyframe factories registered into {@link KeyframeFactories#FACTORIES}.
 */
public final class LightFactories
{
    public static final LightStructFactory<LightAir> AIR = new LightStructFactory<>(LightAir::new);
    public static final LightStructFactory<LightStyle> STYLE = new LightStructFactory<>(LightStyle::new);
    public static final LightStructFactory<LightToon> TOON = new LightStructFactory<>(LightToon::new);
    public static final LightStructFactory<LightBarn> BARN = new LightStructFactory<>(LightBarn::new);

    static
    {
        KeyframeFactories.FACTORIES.put("lezylight:air", AIR);
        KeyframeFactories.FACTORIES.put("lezylight:style", STYLE);
        KeyframeFactories.FACTORIES.put("lezylight:toon", TOON);
        KeyframeFactories.FACTORIES.put("lezylight:barn", BARN);
    }


    /**
     * Ensures static registration of light keyframe factories.
     */
    public static void register()
    {}


    /**
     * Creates a new {@link LightAir} keyframe value.
     */
    public static BaseKeyframeFactoryValue<LightAir> air()
    {
        return new BaseKeyframeFactoryValue<>("air", AIR, new LightAir());
    }


    /**
     * Creates a new {@link LightStyle} keyframe value.
     */
    public static BaseKeyframeFactoryValue<LightStyle> style()
    {
        return new BaseKeyframeFactoryValue<>("style", STYLE, new LightStyle());
    }


    /**
     * Creates a new {@link LightToon} keyframe value.
     */
    public static BaseKeyframeFactoryValue<LightToon> toon()
    {
        return new BaseKeyframeFactoryValue<>("toon", TOON, new LightToon());
    }


    /**
     * Creates a new {@link LightBarn} keyframe value.
     */
    public static BaseKeyframeFactoryValue<LightBarn> barn()
    {
        return new BaseKeyframeFactoryValue<>("barn", BARN, new LightBarn());
    }


    private LightFactories()
    {}
}
