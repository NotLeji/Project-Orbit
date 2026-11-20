package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIIntegerKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Constrained integer keyframe editor for HUD/hotbar/hand channels, preserving
 * {@code .integer()} stepping and Bezier handle editing.
 */
public class UIHotbarIntegerKeyframeFactory extends UIIntegerKeyframeFactory
{
    private static final Map<String, int[]> BOUNDS = new LinkedHashMap<>();
    private static boolean registered;

    static
    {
        BOUNDS.put("selected_slot", new int[] {0, 8});
        BOUNDS.put("hotbar_health", new int[] {0, 1200});
        BOUNDS.put("hotbar_previous_health", new int[] {0, 1200});
        BOUNDS.put("hotbar_health_container", new int[] {0, 1200});
        BOUNDS.put("hotbar_absorption", new int[] {0, 1200});
        BOUNDS.put("hotbar_absorption_container", new int[] {0, 1200});
        BOUNDS.put("hotbar_heart_type", new int[] {0, 4});
        BOUNDS.put("hotbar_armor", new int[] {0, 20});
        BOUNDS.put("hotbar_hunger", new int[] {0, 20});
        BOUNDS.put("hotbar_mount_health", new int[] {0, 60});
        BOUNDS.put("hotbar_mount_health_container", new int[] {0, 60});
        BOUNDS.put("hotbar_air", new int[] {0, 300});
        BOUNDS.put("hotbar_experience_level", new int[] {0, 9999});
        BOUNDS.put("pov_hand_active_hand", new int[] {0, 2});
        BOUNDS.put("pov_hand_use_time", new int[] {0, Integer.MAX_VALUE});
    }


    /**
     * Registers all constrained integer HUD/hand properties in {@link UIKeyframeFactory}.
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
            UIKeyframeFactory.registerProperty(channelId, UIHotbarIntegerKeyframeFactory::new);
        }
    }


    /**
     * Returns {@code [min, max]} bounds for {@code channelId}, or {@code null} if unconstrained.
     */
    public static int[] getBounds(String channelId)
    {
        int[] bounds = BOUNDS.get(channelId);

        return bounds == null ? null : new int[] {bounds[0], bounds[1]};
    }


    public UIHotbarIntegerKeyframeFactory(Keyframe<Integer> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        IUIKeyframeGraph graph = editor == null ? null : editor.getGraph();
        UIKeyframeSheet sheet = graph == null ? null : graph.getSheet(keyframe);
        String channelId = sheet != null && sheet.channel != null ? sheet.channel.getId() : null;
        int[] bounds = channelId == null ? null : BOUNDS.get(channelId);

        if (bounds != null)
        {
            this.value.limit(bounds[0], bounds[1]);
        }
    }
}
