package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.StatusEffectEntry;
import mchorse.bbs_mod.pov.actions.StatusEffectsPovActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Panel-first inspector for {@link StatusEffectsPovActionClip}.
 */
public class UIStatusEffectsActionClip extends UIPovActionClip<StatusEffectsPovActionClip>
{
    public UIToggle visible;
    public UIButton addEffect;
    public UIElement effectsList;


    public UIStatusEffectsActionClip(StatusEffectsPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_status_effects_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.visible = new UIToggle(IKey.constant("Visible"), (b) -> this.writeChannelConstant(this.clip.visible, b.getValue()));
        this.bind(this.visible, () -> this.visible.setValue(this.clip.isEffectsVisible(this.getActionSampleTick())));

        this.addEffect = new UIButton(IKey.constant("+ Add Effect"), (b) -> this.openAddEffectMenu());

        this.effectsList = UI.column(4);
        this.bindOnDemand(this.effectsList, this::rebuildEffectsList);
    }


    private void openAddEffectMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (Identifier id : Registries.STATUS_EFFECT.getIds())
            {
                menu.action(Icons.HEART_ALT, IKey.constant(id.toString()), () ->
                {
                    float t = this.getActionSampleTick();
                    List<StatusEffectEntry> entries = new ArrayList<>(this.clip.getEffectsAt(t));

                    entries.add(new StatusEffectEntry(id.toString(), 0, 200, false, true, true));
                    this.clip.setEffectsAt(this.clip.effectsData.isEmpty() ? 0F : t, entries);
                    this.rebuildEffectsList();
                });
            }
        });
    }


    private void rebuildEffectsList()
    {
        this.effectsList.removeAll();

        float t = this.getActionSampleTick();
        List<StatusEffectEntry> entries = this.clip.getEffectsAt(t);

        for (int i = 0; i < entries.size(); i++)
        {
            int index = i;
            StatusEffectEntry entry = entries.get(i);

            UITrackpad amp = new UITrackpad((v) ->
            {
                List<StatusEffectEntry> updated = new ArrayList<>(this.clip.getEffectsAt(t));

                if (index < updated.size())
                {
                    updated.get(index).amplifier = Math.max(0, v.intValue());
                    this.clip.setEffectsAt(this.clip.effectsData.isEmpty() ? 0F : t, updated);
                }
            });
            amp.limit(0, 255, true).setValue(entry.amplifier);
            amp.tooltip(IKey.constant("Amplifier (0 = I)"));

            UITrackpad dur = new UITrackpad((v) ->
            {
                List<StatusEffectEntry> updated = new ArrayList<>(this.clip.getEffectsAt(t));

                if (index < updated.size())
                {
                    updated.get(index).durationTicks = v.intValue();
                    this.clip.setEffectsAt(this.clip.effectsData.isEmpty() ? 0F : t, updated);
                }
            });
            dur.limit(-1, Integer.MAX_VALUE, true).setValue(entry.durationTicks);
            dur.tooltip(IKey.constant("Duration ticks (-1 = infinite)"));

            UIButton remove = new UIButton(IKey.constant("X"), (b) ->
            {
                List<StatusEffectEntry> updated = new ArrayList<>(this.clip.getEffectsAt(t));

                if (index < updated.size())
                {
                    updated.remove(index);
                    this.clip.setEffectsAt(this.clip.effectsData.isEmpty() ? 0F : t, updated);
                    this.rebuildEffectsList();
                }
            });
            remove.w(20);

            this.effectsList.add(UI.label(IKey.constant(entry.effectId)), UI.row(amp, dur, remove));
        }

        this.resize();
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("Status Effects"),
            this.visible,
            this.addEffect,
            this.effectsList,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "Visible", Colors.WHITE, Icons.VISIBLE, this.clip.visible);
        this.addSheet(sheets, "Effects Snapshot", Colors.CYAN, Icons.HEART_ALT, this.clip.effectsData);
    }
}
