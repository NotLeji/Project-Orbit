package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.CensorForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

public class UICensorFormPanel extends UIFormPanel<CensorForm>
{
    public UICirculate mode;
    public UICirculate shape;
    public UIToggle billboard;
    public UIToggle alwaysOnTop;
    public UITrackpad cameraOffset;
    public UITrackpad strength;
    public UITrackpad width;
    public UITrackpad height;
    public UIColor color;
    public UIButton pickTexture;


    public UICensorFormPanel(UIForm editor)
    {
        super(editor);

        this.mode = new UICirculate((b) -> this.form.mode.set(b.getValue()));
        this.mode.addLabel(UIKeys.FORMS_EDITORS_CENSOR_MODE_PIXELATE);
        this.mode.addLabel(UIKeys.FORMS_EDITORS_CENSOR_MODE_BLUR);
        this.mode.addLabel(UIKeys.FORMS_EDITORS_CENSOR_MODE_BAR);
        this.mode.addLabel(UIKeys.FORMS_EDITORS_CENSOR_MODE_TEXTURE);

        this.shape = new UICirculate((b) -> this.form.shape.set(b.getValue()));
        this.shape.addLabel(UIKeys.FORMS_EDITORS_CENSOR_SHAPE_RECT);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_CENSOR_SHAPE_CIRCLE);

        this.billboard = new UIToggle(UIKeys.FORMS_EDITORS_BILLBOARD_TITLE, (b) -> this.form.billboard.set(b.getValue()));
        this.alwaysOnTop = new UIToggle(UIKeys.FORMS_EDITORS_CENSOR_ALWAYS_ON_TOP, (b) -> this.form.alwaysOnTop.set(b.getValue()));

        this.cameraOffset = new UITrackpad((v) -> this.form.cameraOffset.set(v.floatValue()));
        this.cameraOffset.limit(-4F, 16F).values(0.05F, 0.25F, 1F);
        this.cameraOffset.tooltip(UIKeys.FORMS_EDITORS_CENSOR_CAMERA_OFFSET);

        this.strength = new UITrackpad((v) -> this.form.strength.set(v.floatValue()));
        this.strength.limit(1F, 128F).values(0.5F, 2F, 8F);
        this.strength.tooltip(UIKeys.FORMS_EDITORS_CENSOR_STRENGTH);

        this.width = new UITrackpad((v) -> this.form.width.set(v.floatValue()));
        this.width.limit(0.05F, 32F).values(0.05F, 0.25F, 1F);

        this.height = new UITrackpad((v) -> this.form.height.set(v.floatValue()));
        this.height.limit(0.05F, 32F).values(0.05F, 0.25F, 1F);

        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c)));
        this.color.withAlpha();

        this.pickTexture = new UIButton(UIKeys.FORMS_EDITORS_CENSOR_PICK_TEXTURE, (b) ->
        {
            UITexturePicker.open(this.getContext(), this.form.texture.get(), (l) -> this.form.texture.set(l));
        });

        this.options.add(UI.label(UIKeys.FORMS_EDITORS_CENSOR_MODE), this.mode);
        this.options.add(UI.label(UIKeys.FORMS_EDITORS_CENSOR_SHAPE).marginTop(6), this.shape);
        this.options.add(this.billboard.marginTop(6));
        this.options.add(this.alwaysOnTop.marginTop(4));
        this.options.add(UI.label(UIKeys.FORMS_EDITORS_CENSOR_CAMERA_OFFSET).marginTop(6), this.cameraOffset);
        this.options.add(UI.label(UIKeys.FORMS_EDITORS_CENSOR_STRENGTH).marginTop(6), this.strength);
        this.options.add(UI.label(IKey.raw("Size (W / H)")).marginTop(6), UI.row(this.width, this.height));
        this.options.add(UI.label(IKey.raw("Color")).marginTop(6), this.color);
        this.options.add(UI.label(UIKeys.FORMS_EDITORS_CENSOR_TEXTURE).marginTop(6), this.pickTexture);
    }


    @Override
    public void startEdit(CensorForm form)
    {
        super.startEdit(form);

        this.mode.setValue(form.mode.get());
        this.shape.setValue(form.shape.get());
        this.billboard.setValue(form.billboard.get());
        this.alwaysOnTop.setValue(form.alwaysOnTop.get());
        this.cameraOffset.setValue(form.cameraOffset.get());
        this.strength.setValue(form.strength.get());
        this.width.setValue(form.width.get());
        this.height.setValue(form.height.get());
        this.color.setColor(form.color.get().getARGBColor());
    }
}
