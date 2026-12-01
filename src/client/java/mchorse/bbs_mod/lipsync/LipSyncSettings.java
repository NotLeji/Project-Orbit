package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.lipsync.phonemes.TextSpeech;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * Settings accessors and constants for {@code config/bbs/settings/lipsync.json}.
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
    public static ValueString pythonPath;
    public static ValueString whisperSetup;

    public static ValueInt timingPreset;
    public static ValueInt keyframeCurve;
    public static ValueFloat anticipation;
    public static ValueFloat minHold;
    public static ValueFloat minPause;
    public static ValueFloat closeDelay;
    public static ValueFloat textSpeed;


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
