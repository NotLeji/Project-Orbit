package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.api.client.editor.ProjectEditorTool;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import java.util.function.Function;

public class RegisterProjectToolsEvent
{
    public void register(Function<UIProjectController, ProjectEditorTool> factory)
    {
        UIProjectController.registerTool(factory);
    }
}
