package mchorse.bbs_mod.ui.forms.editors.panels.lights;

import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightBarn;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.LightKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;

/**
 * Form editor panel for {@link AreaLightForm}.
 */
public class UIAreaLightFormPanel extends UILightFormPanel<AreaLightForm> implements LightGuideDrag.GuideSync
{
    public final UICirculate shape;
    public final UITrackpad width;
    public final UITrackpad height;
    public final UITrackpad thickness;
    public final UIToggle twoSided;
    public final UITrackpad spread;
    public final UITrackpad barnTop;
    public final UITrackpad barnBottom;
    public final UITrackpad barnLeft;
    public final UITrackpad barnRight;
    public final UITrackpad barnSoftness;
    private final UILabel widthLabel;


    public UIAreaLightFormPanel(UIForm editor)
    {
        super(editor);

        this.shape = this.circulate((b) ->
        {
            this.form.shape.set(b.getValue());
            this.updateShapeLabel();
        }, LightKeys.SHAPE_TOOLTIP, LightKeys.SHAPE_RECT, LightKeys.SHAPE_DISC, LightKeys.SHAPE_TUBE, LightKeys.SHAPE_SPHERE);

        this.widthLabel = label(LightKeys.WIDTH);

        this.width = this.trackpad((v) -> this.form.width.set(v.floatValue()), 0.01F, 128F, 0.05F, LightKeys.WIDTH_TOOLTIP);
        this.height = this.trackpad((v) -> this.form.height.set(v.floatValue()), 0.01F, 128F, 0.05F, LightKeys.HEIGHT_TOOLTIP);
        this.thickness = this.trackpad((v) -> this.form.thickness.set(v.floatValue()), 0.001F, 16F, 0.01F, LightKeys.TUBE_RADIUS_TOOLTIP);
        this.twoSided = this.toggle(LightKeys.TWO_SIDED, (t) -> this.form.twoSided.set(t.getValue()), LightKeys.TWO_SIDED_TOOLTIP);
        this.spread = this.trackpad((v) -> this.form.spread.set(v.floatValue()), 0.01F, 1F, 0.01F, LightKeys.SPREAD_TOOLTIP);
        this.barnTop = this.trackpad((f) -> f.barn, (v) -> this.form.barn.getOriginalValue().top = v.floatValue(), 0F, 1F, 0.01F, LightKeys.BARN_TOP_TOOLTIP);
        this.barnBottom = this.trackpad((f) -> f.barn, (v) -> this.form.barn.getOriginalValue().bottom = v.floatValue(), 0F, 1F, 0.01F, LightKeys.BARN_BOTTOM_TOOLTIP);
        this.barnLeft = this.trackpad((f) -> f.barn, (v) -> this.form.barn.getOriginalValue().left = v.floatValue(), 0F, 1F, 0.01F, LightKeys.BARN_LEFT_TOOLTIP);
        this.barnRight = this.trackpad((f) -> f.barn, (v) -> this.form.barn.getOriginalValue().right = v.floatValue(), 0F, 1F, 0.01F, LightKeys.BARN_RIGHT_TOOLTIP);
        this.barnSoftness = this.trackpad((f) -> f.barn, (v) -> this.form.barn.getOriginalValue().softness = v.floatValue(), 0F, 8F, 0.05F, LightKeys.BARN_SOFTNESS_TOOLTIP);

        UILightSection emitter = this.section(LightKeys.SECTION_EMITTER);

        emitter.row(this.shape);
        emitter.row(row(this.widthLabel, this.width));
        emitter.row(() -> this.form.getShape() == AreaLightForm.Shape.RECT, row(LightKeys.HEIGHT, this.height));
        emitter.row(() -> this.form.getShape() == AreaLightForm.Shape.TUBE, row(LightKeys.TUBE_RADIUS, this.thickness));
        emitter.row(advancedOr(() -> this.form.twoSided.get()), this.twoSided);
        emitter.row(advancedOr(() -> this.form.spread.get() != 1F), row(LightKeys.SPREAD, this.spread));

        UILightSection barnDoors = this.section(LightKeys.SECTION_BARN).collapsed();

        barnDoors.row(row(LightKeys.BARN_TOP, this.barnTop));
        barnDoors.row(row(LightKeys.BARN_BOTTOM, this.barnBottom));
        barnDoors.row(row(LightKeys.BARN_LEFT, this.barnLeft));
        barnDoors.row(row(LightKeys.BARN_RIGHT, this.barnRight));
        barnDoors.row(row(LightKeys.SOFTNESS, this.barnSoftness));

        this.buildLightTab(emitter, barnDoors);
    }


    @Override
    protected boolean supportsFalloffToggle()
    {
        return false;
    }


    @Override
    public void startEdit(AreaLightForm form)
    {
        LightGuideDrag.bindPanel(this);

        this.shape.setValue(form.shape.get());
        this.width.setValue(form.width.get());
        this.height.setValue(form.height.get());
        this.thickness.setValue(form.thickness.get());
        this.twoSided.setValue(form.twoSided.get());
        this.spread.setValue(form.spread.get());

        LightBarn barn = form.barn.getOriginalValue();

        this.barnTop.setValue(barn.top);
        this.barnBottom.setValue(barn.bottom);
        this.barnLeft.setValue(barn.left);
        this.barnRight.setValue(barn.right);
        this.barnSoftness.setValue(barn.softness);

        super.startEdit(form);
        this.updateShapeLabel();
    }


    @Override
    public void syncShape(LightForm form)
    {
        if (form != this.form)
        {
            return;
        }

        this.width.setValue(this.form.width.get());
        this.height.setValue(this.form.height.get());
        this.range.setValue(this.form.range.get());
    }


    private void updateShapeLabel()
    {
        this.widthLabel.label = switch (this.form.getShape())
        {
            case RECT -> LightKeys.WIDTH;
            case TUBE -> LightKeys.LENGTH;
            default -> LightKeys.DIAMETER;
        };
    }
}
