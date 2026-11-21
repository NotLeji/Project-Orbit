package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UINumericKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Constrained floating-point keyframe editor supporting both {@link Double} and {@link Float} channels.
 */
public class UIConstrainedNumericKeyframeFactory extends UINumericKeyframeFactory<Number>
{
    private static final Map<String, double[]> BOUNDS = new LinkedHashMap<>();
    private static boolean registered;

    private final boolean isFloat;
    private final double min;
    private final double max;

    static
    {
        BOUNDS.put("hotbar_experience", new double[] {0D, 1D});
        BOUNDS.put("hotbar_attack_cooldown", new double[] {0D, 1D});
        BOUNDS.put("pov_hand_right_swing_progress", new double[] {0D, 1D});
        BOUNDS.put("pov_hand_left_swing_progress", new double[] {0D, 1D});
        BOUNDS.put("pov_hand_main_equip", new double[] {0D, 1D});
        BOUNDS.put("pov_hand_off_equip", new double[] {0D, 1D});
        BOUNDS.put("pov_hand_bob_strength", new double[] {0D, 1000D});
        BOUNDS.put("fov_keyframes", new double[] {1D, 180D});
        BOUNDS.put("hud_scale_keyframes", new double[] {0.05D, 10D});
        BOUNDS.put("hud_x_keyframes", new double[] {-1000D, 1000D});
        BOUNDS.put("hud_y_keyframes", new double[] {-1000D, 1000D});
        BOUNDS.put("gui_scale_keyframes", new double[] {0.05D, 10D});
        BOUNDS.put("gui_x_keyframes", new double[] {-1000D, 1000D});
        BOUNDS.put("gui_y_keyframes", new double[] {-1000D, 1000D});
        BOUNDS.put("cursor_scale_keyframes", new double[] {0.05D, 10D});
    }


    /**
     * Registers all constrained floating-point HUD/hand properties in {@link UIKeyframeFactory}.
     */
    public static void register()
    {
        if (registered)
        {
            return;
        }

        registered = true;

        for (String channelId : BOUNDS.keySet())
        {
            UIKeyframeFactory.registerProperty(channelId, UIConstrainedNumericKeyframeFactory::new);
        }
    }


    /**
     * Returns {@code [min, max]} bounds for {@code channelId}, or {@code null} if unconstrained.
     */
    public static double[] getBounds(String channelId)
    {
        double[] bounds = BOUNDS.get(channelId);

        return bounds == null ? null : new double[] {bounds[0], bounds[1]};
    }


    public UIConstrainedNumericKeyframeFactory(Keyframe<Number> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.isFloat = keyframe.getValue() instanceof Float;

        IUIKeyframeGraph graph = editor == null ? null : editor.getGraph();
        UIKeyframeSheet sheet = graph == null ? null : graph.getSheet(keyframe);
        String channelId = sheet != null && sheet.channel != null ? sheet.channel.getId() : null;
        double[] bounds = channelId == null ? null : BOUNDS.get(channelId);

        if (bounds != null)
        {
            this.min = bounds[0];
            this.max = bounds[1];
            this.value.limit(this.min, this.max);
        }
        else
        {
            this.min = -Double.MAX_VALUE;
            this.max = Double.MAX_VALUE;
        }
    }


    @Override
    protected double getNumericValue(Number value)
    {
        return value == null ? 0D : value.doubleValue();
    }


    @Override
    protected void setKeyframeValue(Keyframe<Number> keyframe, double value)
    {
        double clamped = MathUtils.clamp(value, this.min, this.max);

        if (this.isFloat)
        {
            keyframe.setValue((float) clamped);
        }
        else
        {
            keyframe.setValue(clamped);
        }
    }
}
