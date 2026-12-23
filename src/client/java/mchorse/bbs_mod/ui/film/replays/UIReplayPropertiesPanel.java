package mchorse.bbs_mod.ui.film.replays;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import mchorse.bbs_mod.vfx.ui.VfxUI;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.LightKeys;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.UINestedEdit;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.pov.UIPovHandEditor;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.categories.Category;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

public class UIReplayPropertiesPanel extends UIElement
{
    private static final List<BiFunction<UIFilmPanel, Supplier<Replay>, UIElement>> ACTIONS = new ArrayList<>();

    public static void registerAction(BiFunction<UIFilmPanel, Supplier<Replay>, UIElement> factory)
    {
        ACTIONS.add(Objects.requireNonNull(factory));
    }

    private final UIFilmPanel filmPanel;

    public UIElement properties;
    public UINestedEdit pickEdit;
    public UIToggle enabled;
    public UITextbox label;
    public UITextbox nameTag;
    public UISection povSection;
    public UINestedEdit povPickEdit;
    public UIToggle shadow;
    public UITrackpad shadowSize;
    public UIToggle shadowFollow;
    public UITrackpad shadowOffsetX;
    public UITrackpad shadowOffsetY;
    public UITrackpad shadowOffsetZ;
    public UITrackpad looping;
    public UIToggle actor;
    public UIToggle actorPickup;
    public UIToggle fp;
    public UIToggle povHandPhysics;
    public UIToggle relative;
    public UITrackpad relativeOffsetX;
    public UITrackpad relativeOffsetY;
    public UITrackpad relativeOffsetZ;
    public UIToggle axesPreview;
    public UIButton pickAxesPreviewBone;

    private UISection lightGroupsSection;
    private UIStringList lightGroupsList;
    private UIToggle lightGroupsFilter;
    private LightForm lightForm;

    private UIToggle vfxFollowEnabled;
    private UIButton vfxFollowCurve;
    private UIToggle vfxFollowAlign;
    private UITrackpad vfxFollowOffset;
    private int vfxFollowTarget = -1;

    private UIReplayList list;

    /** The replay whose values the fields show; writes still go to the whole selection. */
    private Replay replay;

    /**
     * Bind a field to the shown replay: the read runs on every frame the field is drawn, so the
     * panel stops showing what the replay held when it was last selected.
     */
    private <T extends UIElement> T bound(T element, Consumer<Replay> read)
    {
        element.valueBinding(() ->
        {
            if (this.replay != null)
            {
                read.accept(this.replay);
            }
        });

        return element;
    }

    public UIReplayPropertiesPanel(UIFilmPanel filmPanel)
    {
        this.filmPanel = filmPanel;

        this.pickEdit = new UINestedEdit((editing) ->
        {
            if (this.list == null)
            {
                return;
            }

            Replay r = this.list.getSelectedReplayFirst();

            if (r != null)
            {
                this.list.openFormEditor(r.form, editing, this.pickEdit::setForm);
            }
        });
        this.pickEdit.pick.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PICK_FORM);
        this.pickEdit.edit.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_EDIT_FORM);
        this.enabled = this.bound(new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, (b) ->
        {
            this.edit((replay) -> replay.enabled.set(b.getValue()));
            filmPanel.getController().createEntities();
        }), (r) -> this.enabled.setValue(r.enabled.get()));
        this.label = this.bound(new UITextbox(1000, (s) -> this.edit((replay) -> replay.label.set(s))), (r) -> this.label.setText(r.label.get()));
        this.label.textbox.setPlaceholder(UIKeys.FILM_REPLAY_LABEL);
        this.nameTag = this.bound(new UITextbox(1000, (s) -> this.edit((replay) -> replay.nameTag.set(s))), (r) -> this.nameTag.setText(r.nameTag.get()));
        this.nameTag.textbox.setPlaceholder(UIKeys.FILM_REPLAY_NAME_TAG);
        this.povPickEdit = new UINestedEdit((editing) -> this.openPovBaseFormEditor(editing));
        this.povSection = new UISection(IKey.constant("POV"));
        this.povSection.fields.add(this.povPickEdit);
        this.povSection.setExpanded(false);
        this.shadow = this.bound(new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, (b) -> this.edit((replay) -> replay.shadow.set(b.getValue()))), (r) -> this.shadow.setValue(r.shadow.get()));
        this.shadowSize = this.bound(new UITrackpad((v) -> this.edit((replay) -> replay.shadowSize.set(v.floatValue()))), (r) -> this.shadowSize.setValue(r.shadowSize.get()));
        this.shadowSize.tooltip(UIKeys.FILM_REPLAY_SHADOW_SIZE);
        this.shadowFollow = this.bound(new UIToggle(UIKeys.FILM_REPLAY_SHADOW_FOLLOW, (b) -> this.edit((replay) -> replay.shadowFollow.set(b.getValue()))), (r) -> this.shadowFollow.setValue(r.shadowFollow.get()));
        this.shadowFollow.tooltip(UIKeys.FILM_REPLAY_SHADOW_FOLLOW_TOOLTIP);
        this.shadowOffsetX = this.bound(new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.shadowOffset, (value) -> value.get().x = v))), (r) -> this.shadowOffsetX.setValue(r.shadowOffset.get().x));
        this.shadowOffsetX.tooltip(UIKeys.FILM_REPLAY_SHADOW_OFFSET);
        this.shadowOffsetY = this.bound(new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.shadowOffset, (value) -> value.get().y = v))), (r) -> this.shadowOffsetY.setValue(r.shadowOffset.get().y));
        this.shadowOffsetY.tooltip(UIKeys.FILM_REPLAY_SHADOW_OFFSET);
        this.shadowOffsetZ = this.bound(new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.shadowOffset, (value) -> value.get().z = v))), (r) -> this.shadowOffsetZ.setValue(r.shadowOffset.get().z));
        this.shadowOffsetZ.tooltip(UIKeys.FILM_REPLAY_SHADOW_OFFSET);
        this.looping = this.bound(new UITrackpad((v) -> this.edit((replay) -> replay.looping.set(v.intValue()))), (r) -> this.looping.setValue(r.looping.get()));
        this.looping.limit(0).integer().tooltip(UIKeys.FILM_REPLAY_LOOPING_TOOLTIP);
        this.actor = this.bound(new UIToggle(UIKeys.FILM_REPLAY_ACTOR, (b) -> this.edit((replay) -> replay.actor.set(b.getValue()))), (r) -> this.actor.setValue(r.actor.get()));
        this.actor.tooltip(UIKeys.FILM_REPLAY_ACTOR_TOOLTIP);
        this.actorPickup = this.bound(new UIToggle(UIKeys.FILM_REPLAY_ACTOR_PICKUP, (b) -> this.edit((replay) -> replay.actorPickup.set(b.getValue()))), (r) -> this.actorPickup.setValue(r.actorPickup.get()));
        this.actorPickup.tooltip(UIKeys.FILM_REPLAY_ACTOR_PICKUP_TOOLTIP);
        this.fp = new UIToggle(UIKeys.FILM_REPLAY_FP, (b) ->
        {
            if (filmPanel.getData() != null)
            {
                for (Replay replay : filmPanel.getData().replays.getList())
                {
                    if (replay.fp.get())
                    {
                        replay.fp.set(false);
                    }
                }
            }

            Replay first = this.list == null ? null : this.list.getSelectedReplayFirst();

            if (first != null)
            {
                first.fp.set(b.getValue());
            }
        });
        this.bound(this.fp, (r) -> this.fp.setValue(r.fp.get()));
        this.povHandPhysics = this.bound(
            new UIToggle(UIKeys.FILM_REPLAY_POV_HAND_PHYSICS, (b) -> this.edit((replay) -> replay.povHandPhysics.set(b.getValue()))),
            (r) -> this.povHandPhysics.setValue(r.povHandPhysics.get())
        );
        this.povHandPhysics.tooltip(UIKeys.FILM_REPLAY_POV_HAND_PHYSICS_TOOLTIP);
        this.relative = this.bound(new UIToggle(UIKeys.CAMERA_PANELS_RELATIVE, (b) -> this.edit((replay) -> replay.relative.set(b.getValue()))), (r) -> this.relative.setValue(r.relative.get()));
        this.relative.tooltip(UIKeys.FILM_REPLAY_RELATIVE_TOOLTIP);
        this.relativeOffsetX = this.bound(new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.relativeOffset, (value) -> value.get().x = v))), (r) -> this.relativeOffsetX.setValue(r.relativeOffset.get().x));
        this.relativeOffsetY = this.bound(new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.relativeOffset, (value) -> value.get().y = v))), (r) -> this.relativeOffsetY.setValue(r.relativeOffset.get().y));
        this.relativeOffsetZ = this.bound(new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.relativeOffset, (value) -> value.get().z = v))), (r) -> this.relativeOffsetZ.setValue(r.relativeOffset.get().z));
        this.axesPreview = this.bound(new UIToggle(UIKeys.FILM_REPLAY_AXES_PREVIEW, (b) -> this.edit((replay) -> replay.axesPreview.set(b.getValue()))), (r) -> this.axesPreview.setValue(r.axesPreview.get()));
        this.pickAxesPreviewBone = new UIButton(UIKeys.FILM_REPLAY_PICK_AXES_PREVIEW, (b) ->
        {
            Replay replay = filmPanel.replayEditor.getReplay();

            if (replay != null && filmPanel.getData() != null)
            {
                UIAnchorKeyframeFactory.displayAttachments(filmPanel, replay.getId(), replay.axesPreviewBone.get(), (s) ->
                {
                    this.edit((r) -> r.axesPreviewBone.set(s));
                });
            }
        });

        UISection shadowSection = new UISection(UIKeys.FILM_REPLAY_SHADOW);

        shadowSection.fields.add(
            this.shadow, this.shadowSize,
            this.shadowFollow, UI.row(this.shadowOffsetX, this.shadowOffsetY, this.shadowOffsetZ)
        );

        UISection other = new UISection(UIKeys.FILM_REPLAY_SECTION_OTHER);

        other.fields.add(
            this.looping, this.actor, this.actorPickup, this.fp, this.povHandPhysics,
            this.relative, UI.row(this.relativeOffsetX, this.relativeOffsetY, this.relativeOffsetZ),
            this.axesPreview, this.pickAxesPreviewBone
        );

        shadowSection.setExpanded(false);
        other.setExpanded(false);

        this.properties = UI.scrollView(UIConstants.MARGIN, UIConstants.SCROLL_PADDING,
            this.pickEdit, this.enabled, this.label, this.nameTag,
            this.povSection,
            shadowSection,
            other
        );
        this.properties.relative(this).x(0).y(0).w(1F).h(1F);

        for (var factory : ACTIONS)
        {
            UIElement action = factory.apply(this.filmPanel, () -> this.replay);

            if (action != null) this.properties.add(action);
        }

        this.initLightGroups(filmPanel);
        this.properties.add(this.lightGroupsSection);
        this.initFollowCurveSection();
        this.properties.resize();

        this.add(this.properties);
        this.setReplay(null);
    }


    private void initLightGroups(UIFilmPanel filmPanel)
    {
        this.lightGroupsList = new UIStringList((selected) ->
        {
            if (this.lightForm != null)
            {
                this.lightForm.groups.set(new HashSet<>(selected));
                LightRegistry.clearPersisted(this.lightForm);
            }

            if (filmPanel != null && filmPanel.getController() != null)
            {
                filmPanel.getController().createEntities();
            }
        });
        this.lightGroupsList.multi();
        this.lightGroupsList.h(UIStringList.DEFAULT_HEIGHT);
        this.lightGroupsList.tooltip(LightKeys.GROUPS_TOOLTIP);

        this.lightGroupsFilter = new UIToggle(LightKeys.GROUPS_FILTER, (t) ->
        {
            if (this.lightForm != null)
            {
                this.lightForm.groupFilter.set(t.getValue());
                LightRegistry.clearPersisted(this.lightForm);

                if (filmPanel != null && filmPanel.getController() != null)
                {
                    filmPanel.getController().createEntities();
                }
            }
        });
        this.lightGroupsFilter.tooltip(LightKeys.GROUPS_FILTER_TOOLTIP);

        this.lightGroupsSection = new UISection(LightKeys.GROUPS);
        this.lightGroupsSection.fields.add(this.lightGroupsList, this.lightGroupsFilter);
        this.lightGroupsSection.setVisible(false);
    }

    public void attachReplayList(UIReplayList list)
    {
        this.list = list;
    }

    public Consumer<Form> getFormConsumer()
    {
        return this.pickEdit::setForm;
    }

    private void edit(Consumer<Replay> consumer)
    {
        if (consumer != null && this.list != null)
        {
            for (Replay replay : this.list.getSelectedReplays())
            {
                consumer.accept(replay);
            }
        }
    }

    public void setReplay(Replay replay)
    {
        this.replay = replay;
        this.properties.setVisible(replay != null);

        if (replay != null)
        {
            this.pickEdit.setForm(replay.form.get());
            this.povPickEdit.setForm(HandSampler.resolveBaseForm(replay));
        }

        this.lightForm = replay != null && replay.form.get() instanceof LightForm light ? light : null;

        if (this.lightGroupsSection != null)
        {
            this.lightGroupsSection.setVisible(this.lightForm != null);

            if (this.lightForm != null)
            {
                this.refillLightGroups();
            }

            this.properties.resize();
        }

        if (replay != null && this.vfxFollowEnabled != null)
        {
            if (replay.get("xavin_follow_enabled") instanceof ValueBoolean enabled)
            {
                this.vfxFollowEnabled.setValue(enabled.get());
            }

            if (replay.get("xavin_follow_align") instanceof ValueBoolean align)
            {
                this.vfxFollowAlign.setValue(align.get());
            }

            this.vfxFollowTarget = replay.get("xavin_follow_target") instanceof ValueInt target ? target.get() : -1;
            this.vfxFollowCurve.label = IKey.constant(this.vfxCurveLabel(this.vfxFollowTarget));

            if (this.vfxFollowOffset != null && replay.form.get() != null
                && replay.form.get().get("follow_offset") instanceof ValueFloat offset)
            {
                this.vfxFollowOffset.setValue(offset.get());
            }
        }
    }


    private void initFollowCurveSection()
    {
        this.vfxFollowEnabled = VfxUI.tip(new UIToggle(IKey.constant("Enabled"),
            (b) -> this.edit((replay) -> this.vfxSetBool(replay, "xavin_follow_enabled", b.getValue()))),
            "Attach this replay to a 3D Curve or another replay following one");
        this.vfxFollowCurve = VfxUI.tip(new UIButton(IKey.constant("(no target)"), (b) -> this.vfxCycleCurve()),
            "Target Curve or chained replay (cycles available targets)");
        this.vfxFollowAlign = VfxUI.tip(new UIToggle(IKey.constant("Align to curve"),
            (b) -> this.edit((replay) -> this.vfxSetBool(replay, "xavin_follow_align", b.getValue()))),
            "Rotate replay yaw/pitch/roll along the curve tangent");
        this.vfxFollowOffset = VfxUI.tip(this.bound(new UITrackpad((v) -> this.edit((replay) ->
        {
            if (replay.form.get() != null && replay.form.get().get("follow_offset") instanceof ValueFloat offset)
            {
                offset.set(v.floatValue());
            }
        })), (r) ->
        {
            if (r.form.get() != null && r.form.get().get("follow_offset") instanceof ValueFloat offset)
            {
                this.vfxFollowOffset.setValue(offset.get());
            }
        }), "Offset along curve (0..1 direct, negative trails behind followed replay)");
        this.vfxFollowOffset.limit(-1D, 1D).values(0.02D, 0.005D, 0.1D);

        this.properties.add(VfxUI.section(IKey.constant("Follow curve"),
            this.vfxFollowEnabled, this.vfxFollowCurve, this.vfxFollowAlign,
            UI.labelRow(IKey.constant("Offset"), this.vfxFollowOffset)));
    }


    private void vfxCycleCurve()
    {
        List<Integer> curves = this.vfxCurveActors();

        if (curves.isEmpty())
        {
            return;
        }

        int idx = curves.indexOf(this.vfxFollowTarget);
        int next = curves.get((idx + 1) % curves.size());

        this.vfxFollowTarget = next;
        this.edit((replay) ->
        {
            if (replay.get("xavin_follow_target") instanceof ValueInt target)
            {
                target.set(next);
            }
        });
        this.vfxFollowCurve.label = IKey.constant(this.vfxCurveLabel(next));
    }


    private List<Integer> vfxCurveActors()
    {
        List<Integer> out = new ArrayList<>();
        Film film = this.filmPanel.getData();

        if (film != null)
        {
            List<Replay> replays = film.replays.getList();
            int currentIndex = this.replay == null ? -1 : replays.indexOf(this.replay);

            for (int i = 0; i < replays.size(); i++)
            {
                if (i == currentIndex)
                {
                    continue;
                }

                if (replays.get(i).form.get() instanceof CurveForm
                    || this.vfxResolvesToCurve(replays, i, currentIndex))
                {
                    out.add(i);
                }
            }
        }

        return out;
    }


    private boolean vfxResolvesToCurve(List<Replay> replays, int startIndex, int forbiddenIndex)
    {
        boolean[] visited = new boolean[replays.size()];
        int cur = startIndex;

        while (cur >= 0 && cur < replays.size() && !visited[cur] && cur != forbiddenIndex)
        {
            visited[cur] = true;
            Replay r = replays.get(cur);

            if (r.form.get() instanceof CurveForm)
            {
                return true;
            }

            if (!(r.get("xavin_follow_enabled") instanceof ValueBoolean en) || !en.get()
                || !(r.get("xavin_follow_target") instanceof ValueInt tv))
            {
                return false;
            }

            cur = tv.get();
        }

        return false;
    }


    private String vfxCurveLabel(int index)
    {
        Film film = this.filmPanel.getData();

        if (film == null || index < 0 || index >= film.replays.getList().size())
        {
            return "(no target)";
        }

        Replay target = film.replays.getList().get(index);
        String label = target.label.get();

        if (target.form.get() instanceof CurveForm)
        {
            return (label == null || label.isEmpty() ? "Curve" : label) + " #" + index;
        }

        return (label == null || label.isEmpty() ? "Replay" : label) + " #" + index + " (chain)";
    }


    private void vfxSetBool(Replay replay, String key, boolean value)
    {
        if (replay.get(key) instanceof ValueBoolean v)
        {
            v.set(value);
        }
    }

    private void refillLightGroups()
    {
        Set<String> categories = new LinkedHashSet<>();

        if (this.filmPanel.getData() != null)
        {
            for (Category category : this.filmPanel.getData().replayCategories.getList())
            {
                addLightCategory(categories, category.path.get());
            }

            for (Replay r : this.filmPanel.getData().replays.getList())
            {
                addLightCategory(categories, r.category.get());
            }
        }

        this.lightGroupsList.clear();
        this.lightGroupsList.add(new ArrayList<>(categories));
        this.lightGroupsList.setCurrent(new ArrayList<>(this.lightForm.groups.get()));
        this.lightGroupsFilter.setValue(this.lightForm.groupFilter.get());
    }

    private static void addLightCategory(Set<String> categories, String name)
    {
        String normalized = Replay.normalizeCategory(name);

        if (!normalized.isEmpty())
        {
            categories.add(normalized);
        }
    }


    private void openPovBaseFormEditor(boolean editing)
    {
        Replay current = this.replay != null ? this.replay : (this.list != null ? this.list.getSelectedReplayFirst() : null);

        if (current == null || this.filmPanel == null)
        {
            return;
        }

        if (editing)
        {
            Form initial = HandSampler.resolveBaseForm(current);
            UIElement workspaceParent = this.filmPanel.dashboard != null ? this.filmPanel.dashboard.main : this.filmPanel;

            UIPovHandEditor.open(workspaceParent, current, initial, (f) -> this.applyPovBaseForm(f));
        }
        else
        {
            UIFormPalette palette = UIFormPalette.open(this.filmPanel, false, current.keyframes.hand.baseForm.get(), (f) -> this.applyPovBaseForm(f));

            if (palette != null)
            {
                palette.updatable();
            }
        }
    }


    private void applyPovBaseForm(Form form)
    {
        this.edit((r) -> r.keyframes.hand.baseForm.set(FormUtils.copy(form)));
        this.povPickEdit.setForm(this.replay == null ? form : HandSampler.resolveBaseForm(this.replay));
        this.filmPanel.getController().createEntities();

        if (this.filmPanel.replayEditor != null)
        {
            this.filmPanel.replayEditor.updateChannelsList();
        }

        if (this.filmPanel.povEditor != null)
        {
            this.filmPanel.povEditor.refreshBaseForm(this.replay);
        }
    }
}
