package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIIntegerKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Constrained integer keyframe editor for HUD/hotbar/hand/POV channels, preserving
 * {@code .integer()} stepping, labeled perspective switching, and Bezier handle editing.
 */
public class UIHotbarIntegerKeyframeFactory extends UIIntegerKeyframeFactory
{
    private static final Map<String, int[]> BOUNDS = new LinkedHashMap<>();
    private static boolean registered;

    private UICirculate perspective;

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
        BOUNDS.put("perspective_keyframes", new int[] {0, 2});
        BOUNDS.put("hud_game_mode_keyframes", new int[] {0, 4});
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

        if ("perspective_keyframes".equals(channelId))
        {
            this.perspective = new UICirculate((b) ->
            {
                Keyframe<Integer> target = this.getEditTarget();

                target.setValue(b.getValue());
                this.value.setValue(b.getValue());
                this.editor.getGraph().setValue(target.getValue(), true, true);
            });
            this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON);
            this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_BACK);
            this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_FRONT);
            this.perspective.setValue(MathUtils.clamp(keyframe.getValue(), 0, 2));
            this.scroll.add(this.perspective);
        }
        else if ("hud_game_mode_keyframes".equals(channelId))
        {
            this.perspective = new UICirculate((b) ->
            {
                Keyframe<Integer> target = this.getEditTarget();

                target.setValue(b.getValue());
                this.value.setValue(b.getValue());
                this.editor.getGraph().setValue(target.getValue(), true, true);
            });
            this.perspective.addLabel(IKey.constant("Auto"));
            this.perspective.addLabel(IKey.constant("Survival"));
            this.perspective.addLabel(IKey.constant("Creative"));
            this.perspective.addLabel(IKey.constant("Adventure"));
            this.perspective.addLabel(IKey.constant("Spectator"));
            this.perspective.setValue(MathUtils.clamp(keyframe.getValue(), 0, 4));
            this.scroll.add(this.perspective);
        }
    }


    @Override
    public void update()
    {
        super.update();

        if (this.perspective != null)
        {
            IUIKeyframeGraph graph = this.editor == null ? null : this.editor.getGraph();
            UIKeyframeSheet sheet = graph == null ? null : graph.getSheet(this.keyframe);
            String channelId = sheet != null && sheet.channel != null ? sheet.channel.getId() : null;
            int max = "hud_game_mode_keyframes".equals(channelId) ? 4 : 2;

            this.perspective.setValue(MathUtils.clamp(this.keyframe.getValue(), 0, max));
        }
    }
}
