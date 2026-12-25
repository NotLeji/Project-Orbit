package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.replays.UICharacterPropertiesPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/** Additional controls in actor properties. The supplier returns the currently displayed
 * actor (the first actor for a multiple selection), or null. Resolve it when acting;
 * do not capture its initial value while constructing the control. */
public class RegisterCharacterActionsEvent
{
    public void register(BiFunction<UIProjectPanel, Supplier<Character>, UIElement> factory)
    {
        UICharacterPropertiesPanel.registerAction(factory);
    }
}
