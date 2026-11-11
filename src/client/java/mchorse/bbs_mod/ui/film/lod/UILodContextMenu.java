package mchorse.bbs_mod.ui.film.lod;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * Quick LOD controls for the film preview: the replay cap toggle, the render limit and the focus
 * shell distance, without leaving the editor for the settings menu.
 */
public class UILodContextMenu extends UIContextMenu
{
    private final UIElement column;

    public UILodContextMenu()
    {
        UIToggle enabled = new UIToggle(UIKeys.LOD_ENABLED, (b) -> BBSSettings.lodEnabled.set(b.getValue()));
        enabled.setValue(BBSSettings.lodEnabled.get());

        UITrackpad limit = new UITrackpad((v) -> BBSSettings.lodRenderLimit.set(v.intValue()));
        limit.limit(BBSSettings.lodRenderLimit).increment(1D).setValue(BBSSettings.lodRenderLimit.get());
        limit.tooltip(UIKeys.LOD_RENDER_LIMIT_TOOLTIP);

        UITrackpad focus = new UITrackpad((v) -> BBSSettings.lodFocusDistance.set(v.doubleValue()));
        focus.limit(BBSSettings.lodFocusDistance).increment(1D).setValue(BBSSettings.lodFocusDistance.get());
        focus.tooltip(UIKeys.LOD_FOCUS_DISTANCE_TOOLTIP);

        this.column = UI.column(4, 6,
            enabled,
            UI.label(UIKeys.LOD_RENDER_LIMIT),
            limit,
            UI.label(UIKeys.LOD_FOCUS_DISTANCE),
            focus
        );
        this.column.relative(this).w(150);

        this.add(this.column);
        this.column.resize();
    }


    @Override
    public boolean isEmpty()
    {
        return false;
    }


    @Override
    public void setMouse(UIContext context)
    {
        this.xy(context.mouseX(), context.mouseY())
            .wh(this.column.area.w, this.column.area.h)
            .bounds(context.menu.overlay, 5);
    }
}
