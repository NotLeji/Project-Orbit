package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

public class UIDamageActionClip extends UIActionClip<DamageActionClip>
{
    public UITrackpad damage;
    public UIToggle fatal;
    public UIToggle critical;

    public UIDamageActionClip(DamageActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.damage = this.trackpad(this.clip.damage).limit(0F);
        this.fatal = this.toggle(UIKeys.ACTIONS_DAMAGE_FATAL, this.clip.fatal);
        this.critical = this.toggle(UIKeys.ACTIONS_ATTACK_CRITICAL, this.clip.critical);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(UIKeys.ACTIONS_ATTACK_DAMAGE, this.damage));
        this.panels.add(this.fatal);
        this.panels.add(this.critical);
    }
}