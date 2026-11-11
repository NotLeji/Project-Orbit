package mchorse.bbs_mod.ui.skin;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;

/**
 * A player skin on the vanilla player model, in the film editor's own 3D preview: the same renderer
 * the form editors use, so it rotates and zooms like every other preview in BBS.
 */
public class SkinPreviewRenderer extends UIFormRenderer
{
    public SkinPreviewRenderer(Link texture, boolean slim)
    {
        ModelForm model = new ModelForm();

        model.model.set(slim ? "player/alex" : "player/steve");
        model.texture.set(texture);

        this.form = model;
        this.grid = false;
        this.setDistance(2.25F);
        this.setPosition(0F, 1F, 0F);
        this.setRotation(0F, 0F);
    }
}
