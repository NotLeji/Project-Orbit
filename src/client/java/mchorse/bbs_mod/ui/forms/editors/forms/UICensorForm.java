package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.CensorForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UICensorFormPanel;

public class UICensorForm extends UIForm<CensorForm>
{
    public UICensorForm()
    {
        super();

        this.defaultPanel = new UICensorFormPanel(this);

        this.registerPanel(this.defaultPanel, UIKeys.FORMS_EDITORS_CENSOR_TITLE, CensorForm.ICON);
        this.registerDefaultPanels();
    }
}
