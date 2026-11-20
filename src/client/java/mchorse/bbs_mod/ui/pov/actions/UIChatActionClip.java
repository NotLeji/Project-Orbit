package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Panel-first inspector for {@link ChatPovActionClip} with {@code Pop up on HUD} toggle,
 * {@link UIFormattedTextarea} rich text input, and embedded {@code Edit Keyframes}.
 */
public class UIChatActionClip extends UIPovActionClip<ChatPovActionClip>
{
    public UIToggle chatBarVisible;
    public UIToggle showRecommendations;
    public UITextbox chatInput;
    public UIToggle popUpOnHud;
    public UIFormattedTextarea executedMessage;


    public UIChatActionClip(ChatPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_chat_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.chatBarVisible = new UIToggle(IKey.constant("Chat bar visible"), (b) -> this.writeChannelConstant(this.clip.chatBarVisible, b.getValue()));
        this.bind(this.chatBarVisible, () ->
        {
            float t = this.getActionSampleTick();

            this.chatBarVisible.setValue(!this.clip.chatBarVisible.isEmpty() && Boolean.TRUE.equals(this.clip.chatBarVisible.interpolate(t)));
        });

        this.showRecommendations = new UIToggle(IKey.constant("Show recommendations"), (b) -> this.writeChannelConstant(this.clip.showRecommendations, b.getValue()));
        this.bind(this.showRecommendations, () ->
        {
            float t = this.getActionSampleTick();

            this.showRecommendations.setValue(this.clip.showRecommendations.isEmpty() || Boolean.TRUE.equals(this.clip.showRecommendations.interpolate(t)));
        });

        this.chatInput = new UITextbox(512, (text) -> this.writeChannelConstant(this.clip.chatText, text));
        this.bind(this.chatInput, () ->
        {
            if (this.chatInput.isFocused())
            {
                return;
            }

            String text = this.clip.chatText.isEmpty() ? "" : this.clip.chatText.interpolate(this.getActionSampleTick());

            this.chatInput.setText(text == null ? "" : text);
        });

        this.popUpOnHud = new UIToggle(IKey.constant("Pop up on HUD"), (b) -> this.emitExecutedText());
        this.bind(this.popUpOnHud, () ->
        {
            String raw = this.clip.executedText.isEmpty() ? "" : this.clip.executedText.interpolate(this.getActionSampleTick());

            this.popUpOnHud.setValue(!ChatPovActionClip.isHiddenFromHud(raw));
        });

        this.executedMessage = new UIFormattedTextarea((text) -> this.emitExecutedText());
        this.bind(this.executedMessage, () ->
        {
            if (this.executedMessage.isUserEditing())
            {
                return;
            }

            String raw = this.clip.executedText.isEmpty() ? "" : this.clip.executedText.interpolate(this.getActionSampleTick());

            this.executedMessage.setText(ChatPovActionClip.stripHideHudPrefix(raw));
        });
    }


    private void emitExecutedText()
    {
        boolean hideHud = !this.popUpOnHud.getValue();
        String combined = ChatPovActionClip.withHideHudPrefix(this.executedMessage.getText(), hideHud);

        this.writeChannelConstant(this.clip.executedText, combined);
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("Chat"),
            this.chatBarVisible,
            this.showRecommendations,
            UI.label(IKey.constant("Input Bar Text")),
            this.chatInput,
            this.popUpOnHud,
            UI.label(IKey.constant("Executed Message")),
            this.executedMessage,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "Chat Bar Visible", Colors.WHITE, Icons.VISIBLE, this.clip.chatBarVisible);
        this.addSheet(sheets, "Chat Text", Colors.YELLOW, Icons.FONT, this.clip.chatText);
        this.addSheet(sheets, "Cursor Pos", Colors.CYAN, Icons.POINTER, this.clip.chatCursorPos);
        this.addSheet(sheets, "Sel Start", Colors.GREEN, Icons.LEFT_HANDLE, this.clip.chatSelStart);
        this.addSheet(sheets, "Sel End", Colors.GREEN, Icons.RIGHT_HANDLE, this.clip.chatSelEnd);
        this.addSheet(sheets, "Executed Text", Colors.ORANGE, Icons.BUBBLE, this.clip.executedText);
        this.addSheet(sheets, "Chat Scroll", Colors.LIGHTEST_GRAY, Icons.MOVE_UP, this.clip.chatScroll);
        this.addSheet(sheets, "Recommendations", Colors.MAGENTA, Icons.SEARCH, this.clip.showRecommendations);
    }
}
