package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.BossBarPovActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Panel-first inspector for {@link BossBarPovActionClip}.
 */
public class UIBossBarActionClip extends UIPovActionClip<BossBarPovActionClip>
{
    public UIButton stateButton;
    public UITextbox name;
    public UITrackpad percent;
    public UIButton colorButton;
    public UIButton styleButton;


    public UIBossBarActionClip(BossBarPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_boss_bar_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.stateButton = new UIButton(IKey.constant("Preset: " + this.clip.state.get()), (b) -> this.openStateMenu());
        this.bind(this.stateButton, () -> this.stateButton.label = IKey.constant("Preset: " + this.clip.state.get()));

        this.name = new UITextbox(256, (text) -> this.writeChannelConstant(this.clip.name, text));
        this.bind(this.name, () ->
        {
            if (this.name.isFocused())
            {
                return;
            }

            this.name.setText(this.clip.resolveName(this.getActionSampleTick()));
        });

        this.percent = new UITrackpad((v) -> this.writeChannelLinear(this.clip.percent, v.floatValue()));
        this.percent.limit(0F, 1F);
        this.bind(this.percent, () ->
        {
            if (!this.percent.isUserEditing())
            {
                this.percent.setValue(this.clip.resolvePercent(this.getActionSampleTick()));
            }
        });

        this.colorButton = new UIButton(IKey.constant("Color: pink"), (b) -> this.openColorMenu());
        this.bind(this.colorButton, () -> this.colorButton.label = IKey.constant("Color: " + this.clip.resolveColor(this.getActionSampleTick())));

        this.styleButton = new UIButton(IKey.constant("Style: progress"), (b) -> this.openStyleMenu());
        this.bind(this.styleButton, () -> this.styleButton.label = IKey.constant("Style: " + this.clip.resolveStyle(this.getActionSampleTick())));
    }


    private void openStateMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String stateId : BossBarPovActionClip.STATES)
            {
                menu.action(Icons.EXCLAMATION, IKey.constant(stateId), () ->
                {
                    this.editor.editMultiple(this.clip.state, (v) -> v.set(stateId));
                    this.clip.applyStatePreset(stateId);
                    this.fillData();
                });
            }
        });
    }


    private void openColorMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String colorId : BossBarPovActionClip.COLORS)
            {
                menu.action(Icons.COLOR, IKey.constant(colorId), () -> this.writeChannelConstant(this.clip.color, colorId));
            }
        });
    }


    private void openStyleMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String styleId : BossBarPovActionClip.STYLES)
            {
                menu.action(Icons.PROPERTIES, IKey.constant(styleId), () -> this.writeChannelConstant(this.clip.style, styleId));
            }
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("Boss Bar"),
            this.stateButton,
            UI.label(IKey.constant("Name")),
            this.name,
            UI.label(IKey.constant("Percent")),
            this.percent,
            this.colorButton,
            this.styleButton,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "Name", Colors.WHITE, Icons.FONT, this.clip.name);
        this.addSheet(sheets, "Percent", Colors.RED, Icons.HEART, this.clip.percent);
        this.addSheet(sheets, "Color", Colors.MAGENTA, Icons.COLOR, this.clip.color);
        this.addSheet(sheets, "Style", Colors.CYAN, Icons.PROPERTIES, this.clip.style);
    }
}
