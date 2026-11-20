package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * Keyframe factory for {@code executed_text} providing a {@code Pop up on HUD} toggle
 * ({@code \u0001HIDE_HUD\u0001} prefix) and {@link UIFormattedTextarea} rich formatting editor.
 */
public class UIExecutedTextKeyframeFactory extends UIKeyframeFactory<String>
{
    private static boolean registered;

    public final UIToggle popUpOnHud;
    public final UIFormattedTextarea formattedText;


    /**
     * Registers {@code executed_text} property editor in {@link UIKeyframeFactory}.
     */
    public static void register()
    {
        if (registered)
        {
            return;
        }

        registered = true;
        UIKeyframeFactory.registerProperty("executed_text", UIExecutedTextKeyframeFactory::new);
    }


    public UIExecutedTextKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        String raw = keyframe.getValue();
        boolean popUp = !ChatPovActionClip.isHiddenFromHud(raw);

        this.popUpOnHud = new UIToggle(IKey.constant("Pop up on HUD"), (b) -> this.emitValue());
        this.popUpOnHud.setValue(popUp);

        this.formattedText = new UIFormattedTextarea((text) -> this.emitValue());
        this.formattedText.setText(ChatPovActionClip.stripHideHudPrefix(raw));

        this.scroll.add(this.popUpOnHud, this.formattedText);
    }


    private void emitValue()
    {
        boolean hideHud = !this.popUpOnHud.getValue();
        String combined = ChatPovActionClip.withHideHudPrefix(this.formattedText.getText(), hideHud);

        this.setValue(combined);
    }


    @Override
    public void update()
    {
        super.update();

        String raw = this.getDisplayValue();
        boolean popUp = !ChatPovActionClip.isHiddenFromHud(raw);

        this.popUpOnHud.setValue(popUp);

        if (!this.formattedText.isUserEditing())
        {
            this.formattedText.setText(ChatPovActionClip.stripHideHudPrefix(raw));
        }
    }
}
