package mchorse.bbs_mod.lipsync.settings;

import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.utils.UIConstants;

import java.util.Arrays;
import java.util.List;

/**
 * Timing preset selector (Calm / Normal / Fast) synchronized with the four timing sliders.
 */
public class ValueTimingPreset extends ValueInt
{
    public static Preset current()
    {
        for (Preset preset : Preset.values())
        {
            if (preset.matches())
            {
                return preset;
            }
        }

        return null;
    }


    public static List<UIElement> widget(ValueTimingPreset value, UIElement ui)
    {
        UICirculate circulate = new UICirculate((b) ->
        {
            Preset preset = Preset.values()[b.getValue()];

            value.set(preset.ordinal());
            preset.apply();
        });

        for (Preset preset : Preset.values())
        {
            circulate.addLabel(LipSyncKeys.timingPreset(preset.name()));
        }

        circulate.valueBinding(() ->
        {
            Preset preset = current();

            if (preset != null)
            {
                circulate.setValue(preset.ordinal());
            }
            else
            {
                circulate.label = LipSyncKeys.TIMING_CUSTOM;
            }
        });
        circulate.w(UIConstants.VALUE_WIDTH);

        return Arrays.asList(UIValueFactory.column(circulate, value));
    }


    public ValueTimingPreset(String id)
    {
        super(id, Preset.NORMAL.ordinal(), 0, Preset.values().length - 1);
    }


    @Override
    public void reset()
    {
        super.reset();

        Preset.NORMAL.apply();
    }


    public enum Preset
    {
        CALM(1.25F, 0.75F, 7F, 4.5F),
        NORMAL(1F, 1F, 10F, 4F),
        FAST(0.75F, 1.5F, 14F, 3F);

        public final float anticipation;
        public final float minHold;
        public final float minPause;
        public final float closeDelay;


        private static boolean same(float a, float b)
        {
            return Math.abs(a - b) < 0.001F;
        }


        Preset(float anticipation, float minHold, float minPause, float closeDelay)
        {
            this.anticipation = anticipation;
            this.minHold = minHold;
            this.minPause = minPause;
            this.closeDelay = closeDelay;
        }


        public void apply()
        {
            LipSyncSettings.anticipation.set(this.anticipation);
            LipSyncSettings.minHold.set(this.minHold);
            LipSyncSettings.minPause.set(this.minPause);
            LipSyncSettings.closeDelay.set(this.closeDelay);
        }


        public boolean matches()
        {
            return same(LipSyncSettings.anticipation(), this.anticipation)
                && same(LipSyncSettings.minHold(), this.minHold)
                && same(LipSyncSettings.minPause(), this.minPause)
                && same(LipSyncSettings.closeDelay(), this.closeDelay);
        }
    }
}
