package mchorse.bbs_mod.ui.forms.editors.panels.lights;

import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.LightKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Function;

/**
 * Form-editor shell shared by all four light forms.
 */
public class UILightForm <T extends LightForm> extends UIForm<T>
{
    private final UILightFormPanel<T> lightPanel;


    public UILightForm(Function<UIForm, UILightFormPanel<T>> panelFactory, IKey title, Icon icon, boolean atmosphere)
    {
        super();

        this.lightPanel = panelFactory.apply(this);
        this.defaultPanel = this.lightPanel;

        this.registerPanel(this.defaultPanel, title, icon);

        if (atmosphere)
        {
            this.registerPanel(new UILightAirPanel<>(this), LightKeys.TAB_AIR, Icons.SPRAY);
            this.registerPanel(new UILightStylePanel<>(this), LightKeys.TAB_STYLE, Icons.SHAPES);
        }

        this.registerDefaultPanels();
    }


    /**
     * Refreshes the Light tab's preset label when another tab modifies a dial.
     */
    public void refreshPreset()
    {
        this.lightPanel.refreshPreset();
    }
}
