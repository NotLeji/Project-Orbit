package mchorse.bbs_mod.settings;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.modifiers.ProceduralShakeClip;
import mchorse.bbs_mod.camera.clips.modifiers.ShakePreset;
import mchorse.bbs_mod.camera.clips.screen.AspectRatioPreset;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.camera.clips.screen.LetterboxClip;
import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.factory.MapFactory;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Default properties applied to newly created camera clips, exposed as the "Clips panel"
 * settings module below Keybinds.
 */
public class ClipsPanelSettings
{
    public static final String ID = "clips_panel";

    private static final Link POV_LINK = Link.bbs("pov");
    private static final Set<String> EXCLUDED_IDS = Set.of("enabled", "title", "layer", "tick", "duration", "selector", "active");
    private static final Set<String> ALPHA_COLOR_IDS = Set.of("color", "background");

    private static final Map<Link, ValueGroup> CLIP_DEFAULTS = new LinkedHashMap<>();
    private static final Map<String, Link> CATEGORY_CLIP_TYPES = new HashMap<>();


    public static void register(SettingsBuilder builder)
    {
        register(builder, BBSMod.getFactoryCameraClips());
    }


    public static void register(SettingsBuilder builder, MapFactory<Clip, ClipFactoryData> factory)
    {
        CLIP_DEFAULTS.clear();
        CATEGORY_CLIP_TYPES.clear();

        if (factory == null)
        {
            return;
        }

        List<Link> orderedTypes = new ArrayList<>();

        if (factory.getTypeClass(POV_LINK) != null)
        {
            orderedTypes.add(POV_LINK);
        }

        for (Link type : factory.getKeys())
        {
            if (!POV_LINK.equals(type))
            {
                orderedTypes.add(type);
            }
        }

        for (Link type : orderedTypes)
        {
            ClipFactoryData data = factory.getData(type);

            if (data != null && data.hidden)
            {
                continue;
            }

            Clip template = createTemplate(factory, type);

            if (template == null)
            {
                continue;
            }

            List<BaseValue> settingsValues = collectDefaultValues(template);

            if (settingsValues.isEmpty())
            {
                continue;
            }

            String categoryId = toCategoryId(type);

            builder.category(categoryId, data != null && data.icon != null ? data.icon : Icons.FILM);

            for (BaseValue value : settingsValues)
            {
                builder.register(value);
            }

            CLIP_DEFAULTS.put(type, builder.getCategory());
            CATEGORY_CLIP_TYPES.put(categoryId, type);
        }
    }


    public static void applyDefaults(Clip clip)
    {
        if (clip == null || CLIP_DEFAULTS.isEmpty())
        {
            return;
        }

        applyDefaults(clip, BBSMod.getFactoryCameraClips());
    }


    public static void applyDefaults(Clip clip, MapFactory<Clip, ClipFactoryData> factory)
    {
        if (clip == null || CLIP_DEFAULTS.isEmpty() || factory == null)
        {
            return;
        }

        Link type = factory.getTypeSilent(clip);

        if (type == null)
        {
            return;
        }

        ValueGroup defaults = CLIP_DEFAULTS.get(type);

        if (defaults == null)
        {
            return;
        }

        for (BaseValue setting : defaults.getAll())
        {
            if (setting.isDefault())
            {
                continue;
            }

            BaseValue target = clip.get(setting.getId());

            if (target != null)
            {
                if (setting instanceof ValueInt settingInt && target instanceof ValueInt targetInt && settingInt.getSubtype() == ValueInt.Subtype.COLOR)
                {
                    targetInt.set((targetInt.get() & 0xFF000000) | (settingInt.get() & Colors.RGB));
                }
                else
                {
                    target.fromData(setting.toData());
                }
            }
        }
    }


    public static Link getClipType(String categoryId)
    {
        return CATEGORY_CLIP_TYPES.get(categoryId);
    }


    public static String humanizeId(String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        String trimmed = id.endsWith("Base") && id.length() > 4 ? id.substring(0, id.length() - 4) : id;
        StringBuilder words = new StringBuilder();
        StringBuilder token = new StringBuilder();

        for (int i = 0; i < trimmed.length(); i++)
        {
            char c = trimmed.charAt(i);

            if (c == '_')
            {
                appendWord(words, token);
                continue;
            }

            if (Character.isUpperCase(c) && token.length() > 0 && Character.isLowerCase(token.charAt(token.length() - 1)))
            {
                appendWord(words, token);
            }

            token.append(c);
        }

        appendWord(words, token);

        return words.toString();
    }


    private static void appendWord(StringBuilder out, StringBuilder token)
    {
        if (token.length() == 0)
        {
            return;
        }

        String word = token.toString();
        String lower = word.toLowerCase(Locale.ROOT);

        token.setLength(0);

        if (out.length() > 0)
        {
            out.append(' ');
        }

        if (lower.equals("hud") || lower.equals("gui") || lower.equals("fov") || lower.equals("xp"))
        {
            out.append(lower.toUpperCase(Locale.ROOT));

            return;
        }

        out.append(Character.toUpperCase(lower.charAt(0)));

        if (lower.length() > 1)
        {
            out.append(lower.substring(1));
        }
    }


    private static Clip createTemplate(MapFactory<Clip, ClipFactoryData> factory, Link type)
    {
        try
        {
            return factory.create(type);
        }
        catch (Exception e)
        {
            return null;
        }
    }


    private static List<BaseValue> collectDefaultValues(Clip template)
    {
        List<BaseValue> result = new ArrayList<>();
        boolean hasKeyframes = hasKeyframeTracks(template);

        for (BaseValue child : template.getAll())
        {
            String id = child.getId();

            if (EXCLUDED_IDS.contains(id))
            {
                continue;
            }

            if (id.equals("autoTrack") && !hasKeyframes)
            {
                continue;
            }

            BaseValue cloned = cloneSettingValue(template, child);

            if (cloned != null)
            {
                result.add(cloned);
            }
        }

        return result;
    }


    private static boolean hasKeyframeTracks(Clip template)
    {
        if (template instanceof CurveClip)
        {
            return true;
        }

        for (BaseValue child : template.getAll())
        {
            if (child instanceof KeyframeChannel<?>)
            {
                return true;
            }
        }

        return false;
    }


    private static BaseValue cloneSettingValue(Clip template, BaseValue child)
    {
        String id = child.getId();

        if (child instanceof ValueBoolean boolVal)
        {
            return new ValueBoolean(id, boolVal.getDefaultValue());
        }

        if (child instanceof ValueInt intVal)
        {
            return cloneIntValue(template, intVal);
        }

        if (child instanceof ValueFloat floatVal)
        {
            ValueFloat copy = new ValueFloat(id, floatVal.getDefaultValue(), floatVal.getMin(), floatVal.getMax());

            if (floatVal.isSlider())
            {
                copy.slider(floatVal.getSliderStep());
            }

            return copy;
        }

        if (child instanceof ValueDouble doubleVal)
        {
            ValueDouble copy = new ValueDouble(id, doubleVal.getDefaultValue(), doubleVal.getMin(), doubleVal.getMax());

            if (doubleVal.isSlider())
            {
                copy.slider(doubleVal.getSliderStep());
            }

            return copy;
        }

        if (child instanceof ValueString strVal)
        {
            return new ValueString(id, strVal.getDefaultValue());
        }

        if (child instanceof ValueColor colorVal)
        {
            return new ValueColor(id, colorVal.getDefaultValue().copy());
        }

        return null;
    }


    private static ValueInt cloneIntValue(Clip template, ValueInt intVal)
    {
        String id = intVal.getId();
        boolean colorInt = isColorIntField(template, id);
        boolean alphaColor = colorInt && ALPHA_COLOR_IDS.contains(id) && !(template instanceof VignetteClip);
        int defaultVal = colorInt && !alphaColor ? intVal.getDefaultValue() & Colors.RGB : intVal.getDefaultValue();
        ValueInt copy = new ValueInt(id, defaultVal, intVal.getMin(), intVal.getMax());

        if (template instanceof PovClip && id.equals("perspective"))
        {
            copy.modes(IKey.constant("First-person"), IKey.constant("Third-person Back"), IKey.constant("Third-person Front"));
        }
        else if (template instanceof PovClip && id.equals("hud_game_mode"))
        {
            copy.modes(IKey.constant("Auto"), IKey.constant("Survival"), IKey.constant("Creative"), IKey.constant("Hardcore"), IKey.constant("Spectator"));
        }
        else if (template instanceof ProceduralShakeClip && id.equals("preset"))
        {
            copy.modes(enumModeLabels(ShakePreset.values(), ShakePreset::getLabel));
        }
        else if (template instanceof HalftoneClip && id.equals("mode"))
        {
            copy.modes(IKey.constant("B&W"), IKey.constant("Color"));
        }
        else if (template instanceof LetterboxClip && id.equals("aspectPreset"))
        {
            copy.modes(enumModeLabels(AspectRatioPreset.values(), AspectRatioPreset::getLabel));
        }
        else if (colorInt)
        {
            if (alphaColor)
            {
                copy.colorAlpha();
            }
            else
            {
                copy.color();
            }
        }
        else if (intVal.isSlider())
        {
            copy.slider(intVal.getSliderStep());
        }

        return copy;
    }


    private static boolean isColorIntField(Clip template, String id)
    {
        if (id.equals("color") || id.equals("background"))
        {
            return true;
        }

        if (template instanceof ColorClip && (id.equals("shadowTint") || id.equals("midtoneTint") || id.equals("highlightTint") || id.equals("overlayColor")))
        {
            return true;
        }

        return template instanceof HalftoneClip && id.equals("inkColor");
    }


    private static <T> IKey[] enumModeLabels(T[] values, Function<T, String> labelFn)
    {
        IKey[] labels = new IKey[values.length];

        for (int i = 0; i < values.length; i++)
        {
            labels[i] = IKey.constant(labelFn.apply(values[i]));
        }

        return labels;
    }


    private static String toCategoryId(Link type)
    {
        return BBSMod.MOD_ID.equals(type.source) ? type.path : type.toString();
    }


    private ClipsPanelSettings()
    {}
}
