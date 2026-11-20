package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.ToastPovActionClip;
import mchorse.bbs_mod.pov.actions.ToastPresets;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Panel-first inspector for {@link ToastPovActionClip} with access to all 43 {@link ToastPresets}.
 */
public class UIToastActionClip extends UIPovActionClip<ToastPovActionClip>
{
    public UIButton presetButton;
    public UIButton frameTypeButton;
    public UITextbox title;
    public UITextbox description;
    public UIItemStack iconItem;
    public UIButton customTextureButton;
    public UIButton clearTextureButton;
    public UIButton tutorialIconButton;
    public UIToggle toastVisible;


    public UIToastActionClip(ToastPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_toast_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.presetButton = new UIButton(IKey.constant("Preset..."), (b) -> this.openPresetMenu());
        this.frameTypeButton = new UIButton(IKey.constant("Frame: " + this.clip.frameType.get()), (b) -> this.openFrameTypeMenu());
        this.bind(this.frameTypeButton, () -> this.frameTypeButton.label = IKey.constant("Frame: " + this.clip.frameType.get()));

        this.title = new UITextbox(256, (text) -> this.writeChannelConstant(this.clip.title, text));
        this.bind(this.title, () ->
        {
            if (!this.title.isFocused())
            {
                this.title.setText(this.clip.resolveTitle(this.getActionSampleTick()));
            }
        });

        this.description = new UITextbox(512, (text) -> this.writeChannelConstant(this.clip.description, text));
        this.bind(this.description, () ->
        {
            if (!this.description.isFocused())
            {
                this.description.setText(this.clip.resolveDescription(this.getActionSampleTick()));
            }
        });

        this.iconItem = new UIItemStack((stack) -> this.writeChannelConstant(this.clip.iconItem, stack == null ? ItemStack.EMPTY : stack.copy()));
        this.bindOnDemand(this.iconItem, () -> this.iconItem.setStack(this.clip.resolveIconItem(this.getActionSampleTick())));

        this.customTextureButton = new UIButton(IKey.constant("Pick Texture"), (b) ->
        {
            UITexturePicker.open(this.getContext(), this.clip.customTexture.get(), (link) ->
            {
                this.editor.editMultiple(this.clip.customTexture, (v) -> v.set(link));
            });
        });

        this.clearTextureButton = new UIButton(IKey.constant("Clear"), (b) ->
        {
            this.editor.editMultiple(this.clip.customTexture, (v) -> v.set(null));
        });

        this.tutorialIconButton = new UIButton(IKey.constant("Tutorial Icon: " + this.clip.tutorialIcon.get()), (b) -> this.openTutorialIconMenu());
        this.bind(this.tutorialIconButton, () -> this.tutorialIconButton.label = IKey.constant("Tutorial Icon: " + this.clip.tutorialIcon.get()));

        this.toastVisible = new UIToggle(IKey.constant("Visible"), (b) -> this.writeChannelConstant(this.clip.toastVisible, b.getValue()));
        this.bind(this.toastVisible, () -> this.toastVisible.setValue(this.clip.isToastVisible(this.getActionSampleTick())));
    }


    private void openPresetMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (ToastPresets.ToastPreset preset : ToastPresets.getAll())
            {
                menu.action(Icons.FIVE_STAR, IKey.constant(preset.category() + ": " + preset.title()), () ->
                {
                    ToastPresets.apply(this.clip, preset.id());
                    this.fillData();
                });
            }
        });
    }


    private void openFrameTypeMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String type : ToastPovActionClip.FRAME_TYPES)
            {
                menu.action(Icons.PROPERTIES, IKey.constant(type), () -> this.editor.editMultiple(this.clip.frameType, (v) -> v.set(type)));
            }
        });
    }


    private void openTutorialIconMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String iconId : ToastPovActionClip.TUTORIAL_ICONS)
            {
                menu.action(Icons.HELP, IKey.constant(iconId), () -> this.editor.editMultiple(this.clip.tutorialIcon, (v) -> v.set(iconId)));
            }
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("Toast"),
            this.presetButton,
            this.frameTypeButton,
            this.toastVisible,
            UI.label(IKey.constant("Title")),
            this.title,
            UI.label(IKey.constant("Description")),
            this.description,
            UI.label(IKey.constant("Icon Item")),
            this.iconItem,
            UI.row(this.customTextureButton, this.clearTextureButton),
            this.tutorialIconButton,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "Visible", Colors.WHITE, Icons.VISIBLE, this.clip.toastVisible);
        this.addSheet(sheets, "Title", Colors.YELLOW, Icons.FONT, this.clip.title);
        this.addSheet(sheets, "Description", Colors.LIGHTEST_GRAY, Icons.FILE, this.clip.description);
        this.addSheet(sheets, "Icon Item", Colors.ORANGE, Icons.BLOCK, this.clip.iconItem);
    }
}
