package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.lipsync.phonemes.TextSpeech;
import mchorse.bbs_mod.lipsync.settings.ValueModelManager;
import mchorse.bbs_mod.lipsync.settings.ValueSpeechLanguage;
import mchorse.bbs_mod.lipsync.settings.ValueTimingPreset;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Settings registration and accessors for {@code config/bbs/settings/lipsync.json}.
 */
public class LipSyncSettings
{
    public static final int MODEL_TINY = 0;
    public static final int MODEL_BASE = 1;
    public static final int MODEL_SMALL = 2;
    public static final int MODEL_MEDIUM = 3;
    public static final int MODEL_LARGE_TURBO = 4;

    public static final int CURVE_CONSTANT = 0;
    public static final int CURVE_SMOOTH = 1;
    public static final int CURVE_LINEAR = 2;

    public static ValueString language;
    public static ValueInt modelSize;
    public static ValueModelManager manageModels;
    public static ValueString pythonPath;

    public static ValueInt timingPreset;
    public static ValueInt keyframeCurve;
    public static ValueFloat anticipation;
    public static ValueFloat minHold;
    public static ValueFloat minPause;
    public static ValueFloat closeDelay;
    public static ValueFloat textSpeed;


    public static void register(SettingsBuilder builder)
    {
        builder.category("speech", Icons.BUBBLE);
        language = new ValueSpeechLanguage("language", "auto");
        builder.register(language);
        modelSize = builder.getInt("model_size", MODEL_BASE, MODEL_TINY, MODEL_LARGE_TURBO).modes(
            LipSyncKeys.CONFIG_MODEL_TINY,
            LipSyncKeys.CONFIG_MODEL_BASE,
            LipSyncKeys.CONFIG_MODEL_SMALL,
            LipSyncKeys.CONFIG_MODEL_MEDIUM,
            LipSyncKeys.CONFIG_MODEL_LARGE_TURBO
        );
        manageModels = new ValueModelManager("manage_models");
        builder.register(manageModels);
        pythonPath = builder.getString("python_path", "");
        pythonPath.postCallback((v, f) -> WhisperRecognizer.resetCache());

        builder.category("timing", Icons.STOPWATCH);
        timingPreset = new ValueTimingPreset("preset");
        builder.register(timingPreset);
        keyframeCurve = builder.getInt("curve", CURVE_CONSTANT, CURVE_CONSTANT, CURVE_LINEAR).modes(
            LipSyncKeys.CONFIG_CURVE_CONSTANT,
            LipSyncKeys.CONFIG_CURVE_SMOOTH,
            LipSyncKeys.CONFIG_CURVE_LINEAR
        );
        anticipation = builder.getFloat("anticipation", 1F, 0F, 3F).slider(0.25D);
        minHold = builder.getFloat("min_hold", 1F, 0.5F, 5F).slider(0.25D);
        minPause = builder.getFloat("min_pause", 10F, 3F, 40F).slider(1D);
        closeDelay = builder.getFloat("close_delay", 4F, 0F, 10F).slider(0.5D);
        textSpeed = builder.getFloat("text_speed", 1F, TextSpeech.MIN_SPEED, TextSpeech.MAX_SPEED);
        textSpeed.invisible();
    }


    public static String language()
    {
        return language == null ? "auto" : language.get();
    }


    public static int modelSize()
    {
        return modelSize == null ? MODEL_BASE : modelSize.get();
    }


    public static String pythonPath()
    {
        return pythonPath == null ? "" : pythonPath.get();
    }


    public static int keyframeCurve()
    {
        return keyframeCurve == null ? CURVE_CONSTANT : keyframeCurve.get();
    }


    public static float anticipation()
    {
        return anticipation == null ? 1F : anticipation.get();
    }


    public static float minHold()
    {
        return minHold == null ? 1F : minHold.get();
    }


    public static float minPause()
    {
        return minPause == null ? 10F : minPause.get();
    }


    public static float closeDelay()
    {
        return closeDelay == null ? 4F : closeDelay.get();
    }


    public static float textSpeed()
    {
        return textSpeed == null ? 1F : TextSpeech.clampSpeed(textSpeed.get());
    }
}
