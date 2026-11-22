package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.utils.UITimelineCategoryBar;
import mchorse.bbs_mod.ui.pov.section.ActionsEditorSection;
import mchorse.bbs_mod.ui.pov.section.BodyPartEditorSection;
import mchorse.bbs_mod.ui.pov.section.HandEditorSection;
import mchorse.bbs_mod.ui.pov.section.HudEditorSection;
import mchorse.bbs_mod.ui.pov.section.PovClipEditorSection;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.Pair;

/**
 * Main POV editor panel docked alongside Camera and Replay editors in {@link UIFilmPanel}.
 */
public class UIPovEditor extends UIElement
{
    private static final int CATEGORY_BAR_WIDTH = 20;

    private final UIFilmPanel filmPanel;
    private final UITimelineCategoryBar iconBar = new UITimelineCategoryBar(0);
    private final UIElement content = new UIElement();

    public final HudEditorSection hudSection;
    public final HandEditorSection handSection;
    public final BodyPartEditorSection bodyPartSection;
    public final ActionsEditorSection actionsSection;
    public final PovClipEditorSection clipSection;

    private Section activeSection = Section.HAND;
    private Replay replay;
    private boolean active;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;
    private boolean directCursorDrag;


    public UIPovEditor(UIFilmPanel filmPanel)
    {
        this.filmPanel = filmPanel;
        this.hudSection = new HudEditorSection(filmPanel);
        this.handSection = new HandEditorSection(filmPanel);
        this.bodyPartSection = new BodyPartEditorSection(filmPanel);
        this.actionsSection = new ActionsEditorSection(filmPanel);
        this.clipSection = new PovClipEditorSection(filmPanel);

        this.iconBar.relative(this).x(0).y(0).w(CATEGORY_BAR_WIDTH).h(1F);
        this.content.relative(this).x(CATEGORY_BAR_WIDTH).y(0).w(1F, -CATEGORY_BAR_WIDTH).h(1F);

        this.addTab(Section.HOTBAR, Icons.HOTBAR, "Hotbar");
        this.addTab(Section.HAND, Icons.LIMB, "Hand");
        this.addTab(Section.BODY_PART, Icons.POSE, "Body parts");
        this.addTab(Section.ACTIONS, Icons.ACTION, "Actions");
        this.addTab(Section.CLIP, Icons.CAMERA, "POV Clip");

        UIIcon cursorDragButton = new UIIcon(Icons.CURSOR, (b) -> this.setDirectCursorDragEnabled(!this.directCursorDrag));

        cursorDragButton.tooltip(() -> this.directCursorDrag
            ? "Direct Cursor Drag in Preview: ON (drag preview to move Cursor Layout)"
            : "Direct Cursor Drag in Preview: OFF (enable to drag cursor directly in preview)", Direction.RIGHT);
        cursorDragButton.highlight(() -> this.directCursorDrag, Direction.LEFT);
        this.iconBar.add(cursorDragButton);

        this.add(this.iconBar, this.content);
        this.markContainer();
        this.setSection(Section.HAND);
    }


    private void addTab(Section section, Icon icon, String label)
    {
        UIIcon button = new UIIcon(icon, (b) -> this.setSection(section));

        button.tooltip(IKey.constant(label), Direction.RIGHT);
        button.highlight(() -> this.activeSection == section, Direction.LEFT);
        this.iconBar.add(button);
    }


    public Section getActiveSection()
    {
        return this.activeSection;
    }


    public boolean isDirectCursorDragEnabled()
    {
        return this.directCursorDrag;
    }


    public void setDirectCursorDragEnabled(boolean enabled)
    {
        this.directCursorDrag = enabled;
    }


    public void setSection(Section section)
    {
        this.activeSection = section == null ? Section.HAND : section;
        this.content.removeAll();

        UIElement view = switch (this.activeSection)
        {
            case HOTBAR -> this.hudSection;
            case HAND -> this.handSection;
            case BODY_PART -> this.bodyPartSection;
            case ACTIONS -> this.actionsSection;
            case CLIP -> this.clipSection;
        };

        view.relative(this.content).full(this.content);
        this.content.add(view);
        this.resize();

        if (this.activeSection == Section.CLIP)
        {
            this.clipSection.refresh();
        }

        this.syncReplayEditorKeyframeDelegate();
        this.updateVisibility();
        this.resize();
    }


    public void setActive(boolean active)
    {
        if (this.active == active)
        {
            this.syncReplayEditorKeyframeDelegate();

            return;
        }

        this.active = active;
        this.syncReplayEditorKeyframeDelegate();
    }


    public boolean isActive()
    {
        return this.active;
    }


    public void setFilm(Film film)
    {
        Replay current = this.filmPanel.getReplay();

        this.setReplay(current);
    }


    public void setReplay(Replay replay)
    {
        this.replay = replay;
        this.hudSection.setReplay(replay);
        this.handSection.setReplay(replay);

        String partPath = this.filmPanel.replayEditor != null ? this.filmPanel.replayEditor.getSelectedPovPart() : "";

        this.bodyPartSection.setReplay(replay, partPath);
        this.actionsSection.setReplay(replay);
        this.clipSection.refresh();
        this.updateVisibility();
        this.syncReplayEditorKeyframeDelegate();
    }


    /**
     * Refreshes hand and bodypart sheets after editing {@code pov_base_form} without rebuilding
     * unrelated hotbar or action timelines.
     */
    public void refreshBaseForm(Replay replay)
    {
        this.replay = replay;
        this.handSection.setReplay(replay);

        String partPath = this.filmPanel.replayEditor != null ? this.filmPanel.replayEditor.getSelectedPovPart() : "";

        this.bodyPartSection.setReplay(replay, partPath);
        this.updateVisibility();
        this.syncReplayEditorKeyframeDelegate();
    }


    public void selectBodyPart(String path)
    {
        this.bodyPartSection.selectBodyPart(path);

        if (this.active && path != null && !path.isEmpty() && this.activeSection != Section.BODY_PART)
        {
            this.setSection(Section.BODY_PART);
        }
        else
        {
            this.syncReplayEditorKeyframeDelegate();
        }
    }


    /**
     * Picks the POV bodypart or hand bone matching {@code form} and {@code bone} from a viewport click.
     */
    public boolean pickFormFromViewport(Form form, String bone, boolean insert)
    {
        if (this.replay == null || form == null)
        {
            return false;
        }

        Form baseForm = HandSampler.resolveBaseForm(this.replay);
        String formPath = FormUtils.getPath(form);

        if (baseForm != null && form != baseForm && !formPath.isEmpty())
        {
            if (this.filmPanel.replayEditor != null)
            {
                this.filmPanel.replayEditor.selectPovBodyPart(formPath);
            }

            this.setSection(Section.BODY_PART);
            this.bodyPartSection.selectBodyPart(formPath);

            return true;
        }

        if (bone != null && !bone.isEmpty())
        {
            this.setSection(Section.HAND);
            this.handSection.selectBone(bone, insert);

            return true;
        }

        return false;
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


    private void updateVisibility()
    {
        boolean visible = this.isVisible();
        boolean hotbarActive = visible && this.activeSection == Section.HOTBAR;
        boolean handActive = visible && this.activeSection == Section.HAND;
        boolean bodyPartActive = visible && this.activeSection == Section.BODY_PART;
        boolean actionsActive = visible && this.activeSection == Section.ACTIONS;
        boolean clipActive = visible && this.activeSection == Section.CLIP;

        this.hudSection.setTimelineVisible(this.timelineVisible && hotbarActive);
        this.hudSection.setPropertiesVisible(this.propertiesVisible && hotbarActive);
        this.handSection.setTimelineVisible(this.timelineVisible && handActive);
        this.handSection.setPropertiesVisible(this.propertiesVisible && handActive);
        this.bodyPartSection.setTimelineVisible(this.timelineVisible && bodyPartActive);
        this.bodyPartSection.setPropertiesVisible(this.propertiesVisible && bodyPartActive);
        this.actionsSection.setTimelineVisible(this.timelineVisible && actionsActive);
        this.actionsSection.setPropertiesVisible(this.propertiesVisible && actionsActive);
        this.clipSection.setTimelineVisible(this.timelineVisible && clipActive);
        this.clipSection.setPropertiesVisible(this.propertiesVisible && clipActive);
    }


    public UIKeyframeEditor getActiveKeyframeEditor()
    {
        if (this.activeSection == Section.HOTBAR)
        {
            return this.hudSection.keyframeEditor;
        }

        if (this.activeSection == Section.HAND)
        {
            return this.handSection.keyframeEditor;
        }

        if (this.activeSection == Section.BODY_PART)
        {
            return this.bodyPartSection.keyframeEditor;
        }

        if (this.activeSection == Section.CLIP)
        {
            return this.clipSection.keyframeEditor;
        }

        return null;
    }


    public Pair<String, TransformSpace> getSelectedTargetBone()
    {
        if (this.activeSection == Section.HAND)
        {
            return this.handSection.getSelectedBone();
        }

        if (this.activeSection == Section.BODY_PART)
        {
            return this.bodyPartSection.getSelectedBone();
        }

        return null;
    }


    public UIPropTransform getEditableTransform()
    {
        if (this.activeSection == Section.HOTBAR)
        {
            return this.hudSection.getEditableTransform();
        }

        if (this.activeSection == Section.HAND)
        {
            return this.handSection.getEditableTransform();
        }

        if (this.activeSection == Section.BODY_PART)
        {
            return this.bodyPartSection.getEditableTransform();
        }

        return null;
    }


    private void syncReplayEditorKeyframeDelegate()
    {
        if (this.filmPanel.replayEditor == null)
        {
            return;
        }

        if (this.active)
        {
            this.filmPanel.replayEditor.setExternalKeyframeEditor(this.getActiveKeyframeEditor());
        }
        else
        {
            this.filmPanel.replayEditor.setExternalKeyframeEditor(null);
        }
    }


    @Override
    public void render(UIContext context)
    {
        context.batcher.box(this.iconBar.area.x, this.iconBar.area.y, this.iconBar.area.ex(), this.iconBar.area.ey(), BBSSettings.chromeSurface());
        super.render(context);
    }


    /**
     * Left-rail section tabs of {@link UIPovEditor}.
     */
    public enum Section
    {
        HOTBAR,
        HAND,
        BODY_PART,
        ACTIONS,
        CLIP
    }
}
