package mchorse.bbs_mod.ui.pov.section;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/**
 * POV Actions timeline section inside {@link mchorse.bbs_mod.ui.pov.UIPovEditor},
 * hosting a {@link UIClipsPanel} bound to {@link Character#povActions}.
 */
public class ActionsEditorSection extends UIElement
{
    public final UIClipsPanel clipsPanel;

    private Character replay;


    public ActionsEditorSection(UIProjectPanel filmPanel)
    {
        super();

        this.clipsPanel = new UIClipsPanel(filmPanel, RecordedPovActions.FACTORY).target(filmPanel.editArea);
        this.clipsPanel.setUndoId("pov_actions_editor");
        this.clipsPanel.full(this);

        this.add(this.clipsPanel);
    }


    public void setReplay(Character replay)
    {
        this.replay = replay;
        this.clipsPanel.pickClip(null);
        this.clipsPanel.setClips(replay == null ? null : replay.povActions);
    }


    public Character getReplay()
    {
        return this.replay;
    }


    public void setTimelineVisible(boolean visible)
    {
        this.clipsPanel.setTimelineVisible(visible);
    }


    public void setPropertiesVisible(boolean visible)
    {
        this.clipsPanel.setPropertiesVisible(visible);
    }


    public void fillData()
    {
        this.clipsPanel.fillData();
    }
}
