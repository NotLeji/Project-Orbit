package mchorse.bbs_mod.ui.skin;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.UIForms;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.resources.PlayerSkins;

import java.util.function.Consumer;

/**
 * Looks a Minecraft nickname up and shows the skin before it is used: the fetch, the cache and the
 * texture upload are {@link PlayerSkins}'s; this panel only asks, previews and hands the link on.
 *
 * <p>With an editor it applies the skin to the edited form, keeping a custom player rig's model and
 * only switching vanilla player models to Steve or Alex. Without one it hands the link to the
 * caller, which is what the texture browser does to select the fetched skin.</p>
 */
public class SkinSearchByNickPanel extends UIOverlayPanel
{
    private final UIFormEditor editor;
    private final Consumer<Link> applied;

    private String nickname = "";
    private UILabel result;
    private UIButton applyButton;
    private UIButton findButton;
    private SkinPreviewRenderer preview;

    private Link link;
    private boolean slim;

    public SkinSearchByNickPanel(UIFormEditor editor, Consumer<Link> applied)
    {
        super(UIKeys.SKIN_BY_NICKNAME);

        this.editor = editor;
        this.applied = applied;

        UITextbox input = new UITextbox((text) -> this.nickname = text);

        input.placeholder(UIKeys.SKIN_ENTER_NICKNAME);
        input.relative(this.content).x(0.5F).y(8).w(220).h(20).anchor(0.5F);
        input.resize();

        UIButton find = new UIButton(UIKeys.SKIN_FIND, (b) -> this.search());

        this.findButton = find;

        find.relative(this.content).x(0.5F).y(32).w(220).h(20).anchor(0.5F);

        this.result = UI.label(UIKeys.SKIN_ENTER_NICKNAME_PROMPT);
        this.result.relative(this.content).x(0.5F).y(56).w(260).h(16).anchor(0.5F);

        this.applyButton = new UIButton(UIKeys.SKIN_APPLY, (b) -> this.applySkin());

        this.applyButton.relative(this.content).x(0.5F).y(232).w(220).h(20).anchor(0.5F);
        this.applyButton.setEnabled(false);

        this.content.add(input, find, this.result, this.applyButton);
        this.content.resize();
    }

    private void search()
    {
        String name = this.nickname.trim();

        if (!PlayerSkins.isNickname(name))
        {
            this.setResult(UIKeys.SKIN_NOT_FOUND);

            return;
        }

        Link link = new Link(PlayerSkins.SOURCE, name + ".png");

        /* A skin already fetched is shown straight away; the network is only asked for a miss. */
        if (PlayerSkins.getFile(name) != null)
        {
            this.onFetched(link, name, true);

            return;
        }

        this.setResult(UIKeys.SKIN_SEARCHING);
        this.clearPreview();
        this.applyButton.setEnabled(false);
        this.findButton.setEnabled(false);

        PlayerSkins.request(link, name, (loaded) -> this.onFetched(link, name, loaded));
    }

    private void onFetched(Link link, String name, boolean loaded)
    {
        /* A late answer for a nickname the user has since typed over is not this panel's news. */
        if (!name.equalsIgnoreCase(this.nickname.trim()))
        {
            return;
        }

        this.findButton.setEnabled(true);

        if (!loaded)
        {
            this.setResult(UIKeys.SKIN_NOT_FOUND);

            return;
        }

        this.link = link;
        this.slim = PlayerSkins.isSlim(PlayerSkins.getFile(name));

        this.clearPreview();
        this.preview = new SkinPreviewRenderer(link, this.slim);
        this.preview.relative(this.content).x(0.5F).y(78).w(200).h(148).anchor(0.5F, 0F);
        this.content.add(this.preview);
        this.content.resize();

        this.applyButton.setEnabled(this.canApply());
        this.setResult(UIKeys.SKIN_FOUND);
    }

    private void applySkin()
    {
        if (this.link == null)
        {
            return;
        }

        Form target = this.targetForm();

        if (target != null)
        {
            this.applyToForm(target);
        }

        if (this.applied != null)
        {
            this.applied.accept(this.link);
        }

        this.close();
    }

    private void applyToForm(Form form)
    {
        if (form instanceof ModelForm model)
        {
            model.texture.set(this.link);

            /* A custom player rig keeps its model; only the vanilla player swaps body shape. */
            String current = model.model.get();

            if (current == null || current.isEmpty() || current.startsWith("player"))
            {
                model.model.set(this.slim ? "player/alex" : "player/steve");
            }
        }
        else if (form instanceof MobForm mob)
        {
            mob.texture.set(this.link);
            mob.slim.set(this.slim);
        }
    }

    /**
     * The form the editor is pointing at: the picked body part when there is one, the root form
     * otherwise. Null when the panel was opened without an editor.
     */
    private Form targetForm()
    {
        if (this.editor == null)
        {
            return null;
        }

        UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

        if (current != null && current.form != null)
        {
            return current.form;
        }

        return this.editor.form;
    }

    /** Whether the target can take a skin: the texture browser always can, an editor only some forms. */
    private boolean canApply()
    {
        Form target = this.targetForm();

        return target == null || target instanceof ModelForm || target instanceof MobForm;
    }

    private void setResult(IKey text)
    {
        this.result.label = text;
        this.result.resize();
        this.content.resize();
    }

    private void clearPreview()
    {
        if (this.preview != null)
        {
            this.preview.removeFromParent();
            this.preview = null;
        }
    }

    @Override
    public void close()
    {
        this.clearPreview();
        super.close();
    }
}
