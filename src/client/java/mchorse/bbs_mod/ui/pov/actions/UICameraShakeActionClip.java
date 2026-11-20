package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.CameraShakePovActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Panel-first inspector for {@link CameraShakePovActionClip}.
 */
public class UICameraShakeActionClip extends UIPovActionClip<CameraShakePovActionClip>
{
    public UIToggle active;
    public UITrackpad hurtTime;
    public UITrackpad maxHurtTime;
    public UITrackpad damageTiltYaw;
    public UITrackpad deathTime;
    public UITrackpad intensity;


    public UICameraShakeActionClip(CameraShakePovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_camera_shake_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.active = new UIToggle(IKey.constant("Active"), (b) -> this.writeChannelConstant(this.clip.active, b.getValue()));
        this.bind(this.active, () -> this.active.setValue(this.clip.isActiveAt(this.getActionSampleTick())));

        this.hurtTime = new UITrackpad((v) -> this.writeChannelConstant(this.clip.hurtTime, v.intValue()));
        this.hurtTime.limit(0, 200, true);
        this.bind(this.hurtTime, () ->
        {
            if (!this.hurtTime.isUserEditing())
            {
                this.hurtTime.setValue(this.clip.resolveHurtTime(this.getActionSampleTick()));
            }
        });

        this.maxHurtTime = new UITrackpad((v) -> this.writeChannelConstant(this.clip.maxHurtTime, v.intValue()));
        this.maxHurtTime.limit(1, 200, true);
        this.bind(this.maxHurtTime, () ->
        {
            if (!this.maxHurtTime.isUserEditing())
            {
                this.maxHurtTime.setValue(this.clip.resolveMaxHurtTime(this.getActionSampleTick()));
            }
        });

        this.damageTiltYaw = new UITrackpad((v) -> this.writeChannelLinear(this.clip.damageTiltYaw, v.floatValue()));
        this.damageTiltYaw.limit(-180F, 180F);
        this.bind(this.damageTiltYaw, () ->
        {
            if (!this.damageTiltYaw.isUserEditing())
            {
                this.damageTiltYaw.setValue(this.clip.resolveDamageTiltYaw(this.getActionSampleTick()));
            }
        });

        this.deathTime = new UITrackpad((v) -> this.writeChannelConstant(this.clip.deathTime, v.intValue()));
        this.deathTime.limit(0, 20, true);
        this.bind(this.deathTime, () ->
        {
            if (!this.deathTime.isUserEditing())
            {
                this.deathTime.setValue(this.clip.resolveDeathTime(this.getActionSampleTick()));
            }
        });

        this.intensity = new UITrackpad((v) -> this.writeChannelLinear(this.clip.intensity, v.floatValue()));
        this.intensity.limit(0F, 5F);
        this.bind(this.intensity, () ->
        {
            if (!this.intensity.isUserEditing())
            {
                this.intensity.setValue(this.clip.resolveIntensity(this.getActionSampleTick()));
            }
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("Camera Shake"),
            this.active,
            UI.label(IKey.constant("Hurt Time / Max Hurt Time")),
            UI.row(this.hurtTime, this.maxHurtTime),
            UI.label(IKey.constant("Damage Tilt Yaw")),
            this.damageTiltYaw,
            UI.label(IKey.constant("Death Time")),
            this.deathTime,
            UI.label(IKey.constant("Intensity")),
            this.intensity,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "Active", Colors.WHITE, Icons.VISIBLE, this.clip.active);
        this.addSheet(sheets, "Hurt Time", Colors.RED, Icons.HEART, this.clip.hurtTime);
        this.addSheet(sheets, "Max Hurt Time", Colors.ORANGE, Icons.TIME, this.clip.maxHurtTime);
        this.addSheet(sheets, "Damage Tilt Yaw", Colors.YELLOW, Icons.ARC, this.clip.damageTiltYaw);
        this.addSheet(sheets, "Death Time", Colors.MAGENTA, Icons.SKULL, this.clip.deathTime);
        this.addSheet(sheets, "Intensity", Colors.CYAN, Icons.EXCHANGE, this.clip.intensity);
    }
}
