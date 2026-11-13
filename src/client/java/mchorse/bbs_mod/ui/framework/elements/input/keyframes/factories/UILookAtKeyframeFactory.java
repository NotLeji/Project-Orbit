package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.LookAtTarget;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UISliderTrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.function.Consumer;

/**
 * Keyframe inspector UI for {@link LookAtTarget} channels ({@code bbs:look_at}).
 */
public class UILookAtKeyframeFactory extends UIKeyframeFactory<LookAtTarget>
{
    private UIButton actor;
    private UISliderTrackpad weight;
    private UIToggle pitch;
    private boolean syncing;


    public UILookAtKeyframeFactory(Keyframe<LookAtTarget> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.actor = new UIButton(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ACTOR, (b) -> this.displayActors());
        UIIcon pickActor = new UIIcon(Icons.EYEDROPPER, (b) -> this.pickTarget(b));

        pickActor.wh(16, 16);
        pickActor.highlight(() -> this.getPanel() != null && this.getPanel().getController().picker.isPickingTarget(pickActor), Direction.BOTTOM);
        pickActor.tooltip(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ACTOR);

        this.weight = new UISliderTrackpad((v) -> this.editTarget((target) -> target.weight = Math.max(0D, Math.min(1D, v))));
        this.weight.limit(0D, 1D, false);
        this.weight.tooltip(UIKeys.GENERIC_KEYFRAMES_LOOK_AT_WEIGHT);
        this.weight.getEvents().register(UITrackpadDragStartEvent.class, (e) -> this.editor.cacheKeyframes());
        this.weight.getEvents().register(UITrackpadDragEndEvent.class, (e) -> this.editor.submitKeyframes());

        this.pitch = new UIToggle(UIKeys.GENERIC_KEYFRAMES_LOOK_AT_PITCH, (b) -> this.editTarget((target) -> target.pitch = b.getValue()));

        this.scroll.add(UI.row(this.actor, pickActor), UI.labelRow(UIKeys.GENERIC_KEYFRAMES_LOOK_AT_WEIGHT, this.weight), this.pitch);
        this.display();
    }


    private void display()
    {
        LookAtTarget value = this.getDisplayValue();

        if (value == null)
        {
            value = new LookAtTarget();
        }

        this.syncing = true;

        try
        {
            this.actor.label = this.resolveActorLabel(value.replay);
            this.weight.setValue(value.weight);
            this.pitch.setValue(value.pitch);
        }
        finally
        {
            this.syncing = false;
        }
    }


    private IKey resolveActorLabel(String id)
    {
        if (id == null || id.isEmpty())
        {
            return UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ACTOR;
        }

        UIFilmPanel panel = this.getPanel();

        if (panel != null && panel.getData() != null)
        {
            for (Replay replay : panel.getData().replays.getList())
            {
                if (id.equals(replay.getId()))
                {
                    return IKey.constant(replay.getName());
                }
            }
        }

        return IKey.constant(id);
    }


    private void displayActors()
    {
        UIFilmPanel panel = this.getPanel();

        if (panel == null)
        {
            return;
        }

        panel.getController().picker.cancelTargetPick();
        LookAtTarget current = this.getDisplayValue();
        String currentId = current == null ? "" : current.replay;

        UIAnchorKeyframeFactory.displayActors(this.getContext(), panel.getController().getEntities(), currentId, (actorId) ->
        {
            this.editTarget((target) -> target.replay = actorId == null ? "" : actorId);
        });
    }


    private void pickTarget(UIIcon owner)
    {
        UIFilmPanel panel = this.getPanel();
        Replay replay = panel == null ? null : panel.replayEditor.getReplay();

        if (replay == null)
        {
            return;
        }

        panel.getController().picker.toggleTargetPick(owner, replay.getId(), (actorId, pair) ->
        {
            this.editTarget((target) -> target.replay = actorId == null ? "" : actorId);
        });
    }


    private void editTarget(Consumer<LookAtTarget> mutator)
    {
        if (this.syncing)
        {
            return;
        }

        Keyframe<LookAtTarget> targetKeyframe = this.getEditTarget();

        if (targetKeyframe == null)
        {
            return;
        }

        if (this.followsPlayhead())
        {
            BaseValue.edit(targetKeyframe, (kf) -> mutator.accept(kf.getValue()));
        }
        else
        {
            UIReplaysEditorUtils.forEachSelectedKeyframe(this.editor, targetKeyframe, (selected) ->
            {
                BaseValue.edit(selected, (kf) -> mutator.accept((LookAtTarget) kf.getValue()));
            });
        }

        this.display();
    }


    private UIFilmPanel getPanel()
    {
        return this.getParent(UIFilmPanel.class);
    }


    @Override
    public void update()
    {
        super.update();
        this.display();
    }
}
