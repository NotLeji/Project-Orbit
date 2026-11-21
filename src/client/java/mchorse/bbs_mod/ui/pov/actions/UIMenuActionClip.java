package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.MenuPovActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Panel-first inspector for {@link MenuPovActionClip}.
 * Hides {@code Edit Keyframes} strictly when {@code menu_type} is {@code game_menu}.
 */
public class UIMenuActionClip extends UIPovActionClip<MenuPovActionClip>
{
    public UIButton menuTypeButton;
    public UITrackpad bgOpacity;
    public UILabel deathMessageLabel;
    public UITextbox deathMessage;
    public UILabel scoreLabel;
    public UITrackpad score;
    public UIToggle buttonsActive;
    public UIToggle leaveBed;
    public UILabel sleepProgressLabel;
    public UITrackpad sleepProgress;
    public UIToggle cursorVisible;


    public UIMenuActionClip(MenuPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_menu_keyframes";
    }


    @Override
    protected boolean isKeyframesAllowed()
    {
        return !MenuPovActionClip.MENU_GAME_MENU.equals(this.clip.menuType.get());
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.menuTypeButton = new UIButton(IKey.constant("Menu: " + this.clip.menuType.get()), (b) -> this.openMenuTypeMenu());
        this.bind(this.menuTypeButton, () -> this.menuTypeButton.label = IKey.constant("Menu: " + this.clip.menuType.get()));

        this.bgOpacity = new UITrackpad((v) -> this.writeChannelLinear(this.clip.bgOpacity, v.floatValue()));
        this.bgOpacity.limit(0F, 1F);
        this.bind(this.bgOpacity, () ->
        {
            if (!this.bgOpacity.isUserEditing())
            {
                this.bgOpacity.setValue(this.clip.resolveBgOpacity(this.getActionSampleTick()));
            }
        });

        this.deathMessage = new UITextbox(512, (text) -> this.writeChannelConstant(this.clip.deathMessage, text));
        this.deathMessage.placeholder(IKey.constant("Custom death message..."));
        this.deathMessage.tooltip(IKey.constant("Custom message shown below 'You Died!' on the Death Screen"));
        this.bind(this.deathMessage, () ->
        {
            if (!this.deathMessage.isFocused())
            {
                this.deathMessage.setText(this.clip.resolveDeathMessage(this.getActionSampleTick()));
            }
        });

        this.score = this.trackpad(this.clip.score);
        this.score.limit(0, Integer.MAX_VALUE, true);

        this.buttonsActive = new UIToggle(IKey.constant("Buttons active"), (b) -> this.writeChannelConstant(this.clip.buttonsActive, b.getValue()));
        this.bind(this.buttonsActive, () -> this.buttonsActive.setValue(this.clip.isButtonsActive(this.getActionSampleTick())));

        this.leaveBed = new UIToggle(IKey.constant("Leave bed"), (b) -> this.writeChannelConstant(this.clip.leaveBed, b.getValue()));
        this.bind(this.leaveBed, () -> this.leaveBed.setValue(this.clip.isLeaveBedVisible(this.getActionSampleTick())));

        this.sleepProgress = new UITrackpad((v) -> this.writeChannelLinear(this.clip.sleepProgress, v.floatValue()));
        this.sleepProgress.limit(0F, 1F);
        this.bind(this.sleepProgress, () ->
        {
            if (!this.sleepProgress.isUserEditing())
            {
                this.sleepProgress.setValue(this.clip.resolveSleepProgress(this.getActionSampleTick()));
            }
        });

        this.cursorVisible = new UIToggle(IKey.constant("Cursor visible"), (b) -> this.writeChannelConstant(this.clip.cursorVisible, b.getValue()));
        this.bind(this.cursorVisible, () -> this.cursorVisible.setValue(this.clip.isCursorVisible(this.getActionSampleTick())));
    }


    private void openMenuTypeMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String type : MenuPovActionClip.MENU_TYPES)
            {
                menu.action(Icons.PROPERTIES, IKey.constant(type), () ->
                {
                    this.editor.editMultiple(this.clip.menuType, (v) -> v.set(type));
                    this.fillData();
                });
            }
        });
    }


    private void updateModeVisibility()
    {
        String type = this.clip.menuType.get();
        boolean isDeath = MenuPovActionClip.MENU_DEATH.equals(type);
        boolean isSleep = MenuPovActionClip.MENU_SLEEP.equals(type);

        if (this.deathMessageLabel != null)
        {
            this.deathMessageLabel.setVisible(isDeath);
        }

        this.deathMessage.setVisible(isDeath);

        if (this.scoreLabel != null)
        {
            this.scoreLabel.setVisible(isDeath);
        }

        this.score.setVisible(isDeath);
        this.buttonsActive.setVisible(isDeath);
        this.leaveBed.setVisible(isSleep);

        if (this.sleepProgressLabel != null)
        {
            this.sleepProgressLabel.setVisible(isSleep);
        }

        this.sleepProgress.setVisible(isSleep);

        if (this.editKeyframes != null)
        {
            this.editKeyframes.setVisible(this.isKeyframesAllowed());
        }

        this.resize();
    }


    @Override
    public void fillData()
    {
        super.fillData();
        this.updateModeVisibility();
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.deathMessageLabel = UI.label(IKey.constant("Death Message"));
        this.scoreLabel = UI.label(IKey.constant("Score"));
        this.sleepProgressLabel = UI.label(IKey.constant("Sleep Progress"));

        this.panels.add(this.section(
            IKey.constant("Menu"),
            this.menuTypeButton,
            UI.label(IKey.constant("Background Opacity")),
            this.bgOpacity,
            this.cursorVisible,
            this.deathMessageLabel,
            this.deathMessage,
            this.scoreLabel,
            this.score,
            this.buttonsActive,
            this.leaveBed,
            this.sleepProgressLabel,
            this.sleepProgress,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "BG Opacity", Colors.LIGHTEST_GRAY, Icons.FADING, this.clip.bgOpacity);
        this.addSheet(sheets, "Cursor Visible", Colors.WHITE, Icons.POINTER, this.clip.cursorVisible);

        if (MenuPovActionClip.MENU_DEATH.equals(this.clip.menuType.get()))
        {
            this.addSheet(sheets, "Death Message", Colors.RED, Icons.SKULL, this.clip.deathMessage);
            this.addSheet(sheets, "Buttons Active", Colors.GREEN, Icons.CHECKMARK, this.clip.buttonsActive);
        }
        else if (MenuPovActionClip.MENU_SLEEP.equals(this.clip.menuType.get()))
        {
            this.addSheet(sheets, "Leave Bed", Colors.CYAN, Icons.VISIBLE, this.clip.leaveBed);
            this.addSheet(sheets, "Sleep Progress", Colors.BLUE, Icons.TIME, this.clip.sleepProgress);
        }
    }
}
