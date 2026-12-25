package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.CharacterPlacementTool;
import mchorse.bbs_mod.ui.forms.IUIFormList;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.UITimelineCategoryBar;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * Main placement editor tab docked alongside Camera, Replay, and POV editors in {@link UIProjectPanel}.
 */
public class UIPlacementEditor extends UIElement implements IUIFormList
{
    private final UIProjectPanel filmPanel;
    private final UITimelineCategoryBar iconBar = new UITimelineCategoryBar(0);
    private final UIElement content = new UIElement();
    private final UIFormList formList;
    private final UIPlacementPropertiesPanel propertiesPanel;

    private final UIIcon formMode;
    private final UIIcon cloneMode;
    private final UIIcon editTemplate;
    private final UIIcon tickMode;

    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;
    private long lastCategoriesUpdate = -1L;


    public UIPlacementEditor(UIProjectPanel filmPanel)
    {
        this.filmPanel = filmPanel;
        this.formList = new UIFormList(this);
        this.formList.close.removeFromParent();
        this.formList.full(this.content);

        CharacterPlacementTool placement = this.filmPanel.getController().placement;

        this.propertiesPanel = new UIPlacementPropertiesPanel(placement);
        this.propertiesPanel.full(this.filmPanel.editArea).setVisible(false);
        this.filmPanel.editArea.add(this.propertiesPanel);

        this.formMode = new UIIcon(Icons.SCENE, (b) ->
        {
            placement.selectFormMode();
            this.syncSelection();
        });
        this.formMode.tooltip(UIKeys.FILM_PLACEMENT_MODE_FORM, Direction.RIGHT);
        this.formMode.highlight(() -> placement.getSourceMode() == CharacterPlacementTool.SourceMode.FORM, Direction.LEFT);

        this.cloneMode = new UIIcon(Icons.DUPE, (b) ->
        {
            if (placement.selectCloneSelected())
            {
                this.syncSelection();
            }
        });
        this.cloneMode.tooltip(UIKeys.FILM_PLACEMENT_MODE_CLONE, Direction.RIGHT);
        this.cloneMode.highlight(() -> placement.getSourceMode() == CharacterPlacementTool.SourceMode.CLONE_REPLAY, Direction.LEFT);

        this.editTemplate = new UIIcon(Icons.EDIT, (b) -> this.toggleEditor());
        this.editTemplate.tooltip(UIKeys.FILM_PLACEMENT_EDIT_TEMPLATE, Direction.RIGHT);

        this.tickMode = new UIIcon(Icons.TIME, (b) -> placement.togglePlaceAtCurrentTick());
        this.tickMode.tooltip(() -> (placement.isPlaceAtCurrentTick()
            ? UIKeys.FILM_PLACEMENT_TICK_CURRENT
            : UIKeys.FILM_PLACEMENT_TICK_ZERO).get(), Direction.RIGHT);
        this.tickMode.highlight(placement::isPlaceAtCurrentTick, Direction.LEFT);

        this.iconBar.relative(this).x(0).y(0).w(UITimelineCategoryBar.BUTTON_SIZE).h(1F);
        this.iconBar.add(this.editTemplate, this.formMode, this.cloneMode, this.tickMode);

        this.content.relative(this).x(UITimelineCategoryBar.BUTTON_SIZE).y(0).w(1F, -UITimelineCategoryBar.BUTTON_SIZE).h(1F);
        this.content.add(this.formList);

        this.add(this.iconBar, this.content);
        this.markContainer();
        this.updateVisibility();
    }


    public void setFilm(Project film)
    {
        this.filmPanel.getController().placement.setFilm(film);
        this.syncSelection();
    }


    public void setActive(boolean active)
    {
        this.filmPanel.getController().placement.setActive(active);

        if (active)
        {
            FormCategories categories = BBSModClient.getFormCategories();

            if (this.lastCategoriesUpdate != categories.getLastUpdate())
            {
                this.formList.setupForms(categories);
                this.lastCategoriesUpdate = categories.getLastUpdate();
            }

            this.syncSelection();
        }
    }


    public void setTimelineVisible(boolean visible)
    {
        this.timelineVisible = visible;
        this.updateVisibility();
    }


    public void setPropertiesVisible(boolean visible)
    {
        this.propertiesVisible = visible;
        this.updateVisibility();
    }


    public void syncSelection()
    {
        this.formList.setSelected(this.filmPanel.getController().placement.getActiveForm());
    }


    private void updateVisibility()
    {
        this.iconBar.setVisible(this.timelineVisible);
        this.content.setVisible(this.timelineVisible);
        this.propertiesPanel.setVisible(this.propertiesVisible);
    }


    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        int width = this.iconBar.getWidthForHeight(this.area.h);

        this.iconBar.w(width);
        this.content.x(width).w(1F, -width);
    }


    @Override
    public void render(UIContext context)
    {
        this.cloneMode.setEnabled(this.filmPanel.getReplay() != null);
        this.editTemplate.setEnabled(this.filmPanel.getController().placement.getActiveForm() != null);

        super.render(context);
    }


    @Override
    public void exit()
    {
        this.filmPanel.exitPlacementEditor();
    }


    @Override
    public void toggleEditor()
    {
        this.filmPanel.getController().placement.openFormEditor();
    }


    @Override
    public void accept(Form form)
    {
        this.filmPanel.getController().placement.selectForm(form);
    }


    @Override
    public void confirm()
    {
        this.toggleEditor();
    }
}
