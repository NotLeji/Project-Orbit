package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.ScreenEffectPovActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Panel-first inspector for {@link ScreenEffectPovActionClip} covering all 13 effects.
 */
public class UIScreenEffectActionClip extends UIPovActionClip<ScreenEffectPovActionClip>
{
    public UIButton effectButton;
    public UITrackpad intensity;
    public UITrackpad progress;
    public UITrackpad pulse;
    public UIItemStack blockItem;


    public UIScreenEffectActionClip(ScreenEffectPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_screen_effect_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.effectButton = new UIButton(IKey.constant("Effect: " + this.clip.effectType.get()), (b) -> this.openEffectMenu());
        this.bind(this.effectButton, () -> this.effectButton.label = IKey.constant("Effect: " + this.clip.effectType.get()));

        this.intensity = new UITrackpad((v) -> this.writeChannelLinear(this.clip.intensity, v.floatValue()));
        this.intensity.limit(0F, 1F);
        this.bind(this.intensity, () ->
        {
            if (!this.intensity.isUserEditing())
            {
                this.intensity.setValue(this.clip.resolveIntensity(this.getActionSampleTick()));
            }
        });

        this.progress = new UITrackpad((v) -> this.writeChannelLinear(this.clip.progress, v.floatValue()));
        this.progress.limit(0F, 1F);
        this.bind(this.progress, () ->
        {
            if (!this.progress.isUserEditing())
            {
                this.progress.setValue(this.clip.resolveProgress(this.getActionSampleTick()));
            }
        });

        this.pulse = new UITrackpad((v) -> this.writeChannelLinear(this.clip.pulse, v.floatValue()));
        this.pulse.limit(0F, 1F);
        this.bind(this.pulse, () ->
        {
            if (!this.pulse.isUserEditing())
            {
                this.pulse.setValue(this.clip.resolvePulse(this.getActionSampleTick()));
            }
        });

        this.blockItem = new UIItemStack((stack) -> this.writeChannelConstant(this.clip.blockItem, stack == null ? ItemStack.EMPTY : stack.copy()));
        this.bindOnDemand(this.blockItem, () -> this.blockItem.setStack(this.clip.resolveBlockItem(this.getActionSampleTick())));
    }


    private void openEffectMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String effectId : ScreenEffectPovActionClip.ALL_EFFECTS)
            {
                menu.action(Icons.FADING, IKey.constant(effectId), () ->
                {
                    this.editor.editMultiple(this.clip.effectType, (v) -> v.set(effectId));
                    this.fillData();
                });
            }
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("Screen Effect"),
            this.effectButton,
            UI.label(IKey.constant("Intensity")),
            this.intensity,
            UI.label(IKey.constant("Progress")),
            this.progress,
            UI.label(IKey.constant("Pulse")),
            this.pulse,
            UI.label(IKey.constant("Block / Totem Item")),
            this.blockItem,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "Intensity", Colors.RED, Icons.FADING, this.clip.intensity);
        this.addSheet(sheets, "Progress", Colors.YELLOW, Icons.TIME, this.clip.progress);
        this.addSheet(sheets, "Pulse", Colors.MAGENTA, Icons.LIGHT, this.clip.pulse);
        this.addSheet(sheets, "Block / Item", Colors.ORANGE, Icons.BLOCK, this.clip.blockItem);
    }
}
