package mchorse.bbs_mod.ui.vfx;

import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.forms.CurveForm;
import mchorse.bbs_mod.forms.forms.BeamForm;
import mchorse.bbs_mod.forms.forms.DomeForm;
import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import mchorse.bbs_mod.forms.forms.WindForm;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.vfx.VfxIcons;

import java.util.Collections;
import java.util.List;

/**
 * Form palette section hosting ported VFX forms.
 */
public class VfxFormSection extends FormSection
{
    private FormCategory vfxCategory;


    public VfxFormSection(FormCategories parent)
    {
        super(parent);
    }


    @Override
    public void initiate()
    {
        this.vfxCategory = new FormCategory(IKey.constant("VFX"), this.parent.preferences.visible("vfx"))
            .icon(VfxIcons.EXPLOSION);

        this.vfxCategory.addForm(new CurveForm());
        this.vfxCategory.addForm(new BeamForm());
        this.vfxCategory.addForm(new DomeForm());
        this.vfxCategory.addForm(new WindForm());
        this.vfxCategory.addForm(new DestructionBoxForm());
        this.vfxCategory.addForm(new ExplosionForm());
    }


    @Override
    public List<FormCategory> getCategories()
    {
        return this.vfxCategory != null ? Collections.singletonList(this.vfxCategory) : Collections.emptyList();
    }
}
