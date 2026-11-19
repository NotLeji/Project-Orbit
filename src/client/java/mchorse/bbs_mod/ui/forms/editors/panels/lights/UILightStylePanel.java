package mchorse.bbs_mod.ui.forms.editors.panels.lights;

import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightStyle;
import mchorse.bbs_mod.forms.forms.lights.values.LightToon;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.LightKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UISliderTrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Style tab controlling rim light, outlines, translucency, toon shading, and lens flare.
 */
public class UILightStylePanel <T extends LightForm> extends UILightPanelBase<T>
{
    private static final List<IKey> FLARE_STYLES = Arrays.asList(
        LightKeys.FLARE_STAR, LightKeys.FLARE_ANAMORPHIC, LightKeys.FLARE_CLEAN, LightKeys.FLARE_JJ,
        LightKeys.FLARE_SUN, LightKeys.FLARE_SEARCHLIGHT, LightKeys.FLARE_TACTICAL,
        LightKeys.FLARE_VINTAGE, LightKeys.FLARE_BOKEH);
    private static final List<IKey> OUTLINE_TARGETS = Arrays.asList(
        LightKeys.OUTLINE_TARGET_BOTH, LightKeys.OUTLINE_TARGET_MODELS, LightKeys.OUTLINE_TARGET_WORLD);
    private static final List<IKey> OUTLINE_BLENDS = Arrays.asList(
        LightKeys.OUTLINE_BLEND_ADD, LightKeys.OUTLINE_BLEND_SCREEN, LightKeys.OUTLINE_BLEND_OVERLAY);

    public final UISliderTrackpad rim;
    public final UISliderTrackpad rimWidth;
    public final UISliderTrackpad specRim;
    public final UISliderTrackpad translucency;
    public final UITrackpad outline;
    public final UITrackpad outlineWidth;
    public final UISliderTrackpad outlineBlur;
    public final UITrackpad outlineInner;
    public final UIButton outlineTarget;
    public final UIButton outlineBlend;
    public final UIToggle cel;
    public final UISliderTrackpad celSoftness;
    public final UISliderTrackpad celShadowShift;
    public final UISliderTrackpad celShadowLevel;
    public final UITrackpad flare;
    public final UIButton flareStyle;


    private static IKey choiceLabel(List<IKey> choices, int index)
    {
        return choices.get(Math.max(0, Math.min(choices.size() - 1, index)));
    }


    public UILightStylePanel(UIForm editor)
    {
        super(editor);

        this.rim = this.slider((f) -> f.style, (v) -> this.form.style.getOriginalValue().rim = v.floatValue(), 0F, 2F, 0.02F, LightKeys.RIM_TOOLTIP);
        this.rimWidth = this.slider((f) -> f.style, (v) -> this.form.style.getOriginalValue().rimWidth = v.floatValue(), 0F, 1F, 0.02F, LightKeys.RIM_WIDTH_TOOLTIP);
        this.specRim = this.slider((f) -> f.style, (v) -> this.form.style.getOriginalValue().sheen = v.floatValue(), 0F, 2F, 0.02F, LightKeys.GRAZING_SHEEN_TOOLTIP);
        this.translucency = this.slider((f) -> f.style, (v) -> this.form.style.getOriginalValue().translucency = v.floatValue(), 0F, 1F, 0.02F, LightKeys.TRANSLUCENCY_TOOLTIP);
        this.outline = this.trackpad((f) -> f.style, (v) -> this.form.style.getOriginalValue().outline = v.floatValue(), 0F, 0.02F, LightKeys.OUTLINE_TOOLTIP);
        this.outlineWidth = this.trackpad((f) -> f.style, (v) -> this.form.style.getOriginalValue().outlineWidth = v.floatValue(), 1F, 4F, 0.5F, LightKeys.OUTLINE_WIDTH_TOOLTIP);
        this.outlineBlur = this.slider((f) -> f.style, (v) -> this.form.style.getOriginalValue().outlineBlur = v.floatValue(), 0F, 1F, 0.02F, LightKeys.OUTLINE_BLUR_TOOLTIP);
        this.outlineInner = this.trackpad((f) -> f.style, (v) -> this.form.style.getOriginalValue().outlineInner = v.floatValue(), 0F, 0.02F, LightKeys.OUTLINE_INNER_TOOLTIP);

        this.outlineTarget = new UIButton(OUTLINE_TARGETS.get(0), (b) ->
            this.openChoiceList(LightKeys.OUTLINE_TARGET_TITLE, OUTLINE_TARGETS,
                this.form.style.getOriginalValue().outlineTarget,
                this.dial((f) -> f.style, (v) -> this.form.style.getOriginalValue().outlineTarget = v.intValue()),
                b));
        this.outlineTarget.tooltip(LightKeys.OUTLINE_TARGET_TOOLTIP);

        this.outlineBlend = new UIButton(OUTLINE_BLENDS.get(0), (b) ->
            this.openChoiceList(LightKeys.OUTLINE_BLEND_TITLE, OUTLINE_BLENDS,
                this.form.style.getOriginalValue().outlineBlend,
                this.dial((f) -> f.style, (v) -> this.form.style.getOriginalValue().outlineBlend = v.intValue()),
                b));
        this.outlineBlend.tooltip(LightKeys.OUTLINE_BLEND_TOOLTIP);

        this.cel = this.toggle(LightKeys.TOON_SHADING, (f) -> f.toon, (t) -> this.form.toon.getOriginalValue().enabled = t.getValue(), LightKeys.TOON_SHADING_TOOLTIP);
        this.celSoftness = this.slider((f) -> f.toon, (v) -> this.form.toon.getOriginalValue().softness = v.floatValue(), 0F, 0.5F, 0.01F, LightKeys.EDGE_SOFTNESS_TOOLTIP);
        this.celShadowShift = this.slider((f) -> f.toon, (v) -> this.form.toon.getOriginalValue().shadowTint = v.floatValue(), 0F, 1F, 0.02F, LightKeys.SHADOW_TINT_TOOLTIP);
        this.celShadowLevel = this.slider((f) -> f.toon, (v) -> this.form.toon.getOriginalValue().shadowLevel = v.floatValue(), 0F, 1F, 0.02F, LightKeys.SHADOW_BRIGHTNESS_TOOLTIP);
        this.flare = this.trackpad((v) -> this.form.flare.set(v.floatValue()), 0F, 1F, 0.02F, LightKeys.LENS_FLARE_TOOLTIP);

        this.flareStyle = new UIButton(FLARE_STYLES.get(0), (b) ->
            this.openChoiceList(LightKeys.FLARE_STYLE_TITLE, FLARE_STYLES,
                this.form.flareStyle.get(),
                this.dial((v) -> this.form.flareStyle.set(v.intValue())),
                b));
        this.flareStyle.tooltip(LightKeys.FLARE_STYLE_TOOLTIP);

        UILightSection surfaces = this.section(LightKeys.SECTION_SURFACES);

        surfaces.row(row(LightKeys.RIM, this.rim));
        surfaces.row(() -> this.form.style.getOriginalValue().rim > 0F, row(LightKeys.RIM_WIDTH, this.rimWidth));
        surfaces.row(row(LightKeys.TRANSLUCENCY, this.translucency));
        surfaces.row(advancedOr(() -> this.form.style.getOriginalValue().sheen != 1F), row(LightKeys.GRAZING_SHEEN, this.specRim));
        surfaces.row(row(LightKeys.OUTLINE, this.outline));
        surfaces.row(() -> this.form.style.getOriginalValue().outline > 0F, row(LightKeys.OUTLINE_WIDTH, this.outlineWidth));
        surfaces.row(() -> this.form.style.getOriginalValue().outline > 0F, row(LightKeys.OUTLINE_BLUR, this.outlineBlur));
        surfaces.row(row(LightKeys.OUTLINE_INNER, this.outlineInner));
        surfaces.row(() -> this.form.style.getOriginalValue().outline > 0F
            || this.form.style.getOriginalValue().outlineInner > 0F, row(LightKeys.OUTLINE_TARGET, this.outlineTarget));
        surfaces.row(() -> this.form.style.getOriginalValue().outline > 0F
            || this.form.style.getOriginalValue().outlineInner > 0F, row(LightKeys.OUTLINE_BLEND, this.outlineBlend));

        UILightSection toon = this.section(LightKeys.SECTION_TOON);

        toon.row(this.cel);
        toon.row(() -> this.form.toon.getOriginalValue().enabled, row(LightKeys.EDGE_SOFTNESS, this.celSoftness));
        toon.row(() -> this.form.toon.getOriginalValue().enabled, row(LightKeys.SHADOW_TINT, this.celShadowShift));
        toon.row(() -> this.form.toon.getOriginalValue().enabled, row(LightKeys.SHADOW_BRIGHTNESS, this.celShadowLevel));

        UILightSection flareSection = this.section(LightKeys.SECTION_FLARE);

        flareSection.row(row(LightKeys.LENS_FLARE, this.flare));
        flareSection.row(() -> this.form.flare.get() > 0F, row(LightKeys.FLARE_STYLE, this.flareStyle));

        this.options.add(surfaces.section, toon.section, flareSection.section);
    }


    @Override
    public void startEdit(T form)
    {
        LightStyle style = form.style.getOriginalValue();
        LightToon toon = form.toon.getOriginalValue();

        this.rim.setValue(style.rim);
        this.rimWidth.setValue(style.rimWidth);
        this.specRim.setValue(style.sheen);
        this.translucency.setValue(style.translucency);
        this.outline.setValue(style.outline);
        this.outlineWidth.setValue(style.outlineWidth);
        this.outlineBlur.setValue(style.outlineBlur);
        this.outlineInner.setValue(style.outlineInner);
        this.outlineTarget.label = choiceLabel(OUTLINE_TARGETS, style.outlineTarget);
        this.outlineBlend.label = choiceLabel(OUTLINE_BLENDS, style.outlineBlend);
        this.cel.setValue(toon.enabled);
        this.celSoftness.setValue(toon.softness);
        this.celShadowShift.setValue(toon.shadowTint);
        this.celShadowLevel.setValue(toon.shadowLevel);
        this.flare.setValue(form.flare.get());
        this.flareStyle.label = choiceLabel(FLARE_STYLES, form.flareStyle.get());

        super.startEdit(form);
    }


    private void openChoiceList(IKey title, List<IKey> choices, int currentIndex,
        Consumer<Number> setter, UIButton button)
    {
        if (this.form == null)
        {
            return;
        }

        List<String> names = new ArrayList<>();

        for (IKey choice : choices)
        {
            names.add(choice.get());
        }

        UIListOverlayPanel list = new UIListOverlayPanel(title, (label) ->
        {
            int index = names.indexOf(label);

            if (index >= 0)
            {
                setter.accept(index);
                button.label = choices.get(index);
            }
        });

        list.addValues(names);
        list.setValue(choiceLabel(choices, currentIndex).get());

        UIOverlay.addOverlay(this.getContext(), list, 200, 0.6F);
    }
}
