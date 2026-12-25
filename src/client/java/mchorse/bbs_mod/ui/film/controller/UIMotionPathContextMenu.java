package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.settings.values.ui.ValueMotionPath;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.context.UISearchListContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.pose.PoseBones;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.StringUtils;

import java.util.ArrayList;
import java.util.List;

public class UIMotionPathContextMenu extends UIContextMenu
{
    public UIIcon enable;
    public UIIcon pin;
    public UIIcon bones;
    public UIIcon around;

    public UIIcon frames;
    public UITrackpad frameSize;

    public UIIcon keyframes;
    public UIColor keyframeColor;
    public UITrackpad keyframeSize;

    public UIIcon current;
    public UIColor currentColor;
    public UITrackpad currentSize;

    public UITrackpad before;
    public UITrackpad after;

    private UIElement column;

    private UIProjectPanel panel;
    private ValueMotionPath motionPath;


    private static void collectBones(Form form, List<String> out)
    {
        IBoneHierarchy hierarchy = FormUtilsClient.getBoneHierarchy(form);

        if (hierarchy != null)
        {
            ModelInstance model = form instanceof ModelForm modelForm ? ModelFormRenderer.getModel(modelForm) : null;
            String path = FormUtils.getPath(form);

            for (String bone : hierarchy.getGroupKeysInHierarchyOrder())
            {
                if (!PoseBones.isHidden(model == null ? null : model.getDisabledBones(), bone))
                {
                    out.add(StringUtils.combinePaths(path, bone));
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collectBones(part.getForm(), out);
            }
        }
    }


    public UIMotionPathContextMenu(UIProjectPanel panel, ValueMotionPath motionPath)
    {
        this.panel = panel;
        this.motionPath = motionPath;

        this.enable = new UIIcon(() -> this.motionPath.enabled.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.enabled.toggle());
        this.enable.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_TITLE);
        this.pin = new UIIcon(() -> this.panel.getController().motionPathPin.isPinned() ? Icons.LOCKED : Icons.UNLOCKED, (b) -> this.panel.getController().motionPathPin.toggle());
        this.pin.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_PIN);
        this.bones = new UIIcon(Icons.LIMB, (b) -> this.pickBones());
        this.bones.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_BONES);
        this.bones.highlight(this::hasTrackedBones, Direction.BOTTOM);
        this.around = new UIIcon(Icons.MAXIMIZE, (b) -> this.motionPath.aroundCurrent.toggle());
        this.around.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_AROUND);
        this.around.highlight(this.motionPath.aroundCurrent::get, Direction.BOTTOM);

        this.frames = new UIIcon(() -> this.motionPath.frames.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.frames.toggle());
        this.frames.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_FRAMES);
        this.frameSize = new UITrackpad((v) -> this.motionPath.frameSize.set(v.floatValue()));
        this.frameSize.limit(0.005D, 0.5D, false).setValue(this.motionPath.frameSize.get());

        this.keyframes = new UIIcon(() -> this.motionPath.keyframes.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.keyframes.toggle());
        this.keyframes.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_KEYFRAMES);
        this.keyframeColor = new UIColor((c) -> this.motionPath.keyframeColor.set(c));
        this.keyframeColor.setColor(this.motionPath.keyframeColor.get());
        this.keyframeSize = new UITrackpad((v) -> this.motionPath.keyframeSize.set(v.floatValue()));
        this.keyframeSize.limit(0.005D, 0.5D, false).setValue(this.motionPath.keyframeSize.get());

        this.current = new UIIcon(() -> this.motionPath.current.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.current.toggle());
        this.current.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_CURRENT);
        this.currentColor = new UIColor((c) -> this.motionPath.currentColor.set(c));
        this.currentColor.setColor(this.motionPath.currentColor.get());
        this.currentSize = new UITrackpad((v) -> this.motionPath.currentSize.set(v.floatValue()));
        this.currentSize.limit(0.005D, 0.5D, false).setValue(this.motionPath.currentSize.get());

        this.before = new UITrackpad((v) -> this.motionPath.before.set(v.intValue()));
        this.before.limit(1, 1000, true).setValue(this.motionPath.before.get());
        this.after = new UITrackpad((v) -> this.motionPath.after.set(v.intValue()));
        this.after.limit(1, 1000, true).setValue(this.motionPath.after.get());

        this.column = UI.column(4, 8,
            UI.row(this.enable, this.pin, this.bones, this.around),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_FRAMES), UI.row(this.frames, this.frameSize),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_KEYFRAMES), UI.row(this.keyframes, this.keyframeColor, this.keyframeSize),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_CURRENT), UI.row(this.current, this.currentColor, this.currentSize),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_RANGE), UI.row(this.before, this.after)
        );
        this.column.relative(this).w(190);

        this.add(this.column);
        this.column.resize();
    }


    private boolean hasTrackedBones()
    {
        UIProjectController controller = this.panel.getController();

        return !controller.motionPathBones.get(controller.getMotionPathReplay()).isEmpty();
    }


    /** Multi-select the extra bones whose paths are drawn for the shown replay. */
    private void pickBones()
    {
        UIProjectController controller = this.panel.getController();
        Character replay = controller.getMotionPathReplay();
        Form form = replay == null ? null : replay.form.get();

        if (form == null)
        {
            return;
        }

        List<String> bones = new ArrayList<>();

        collectBones(form, bones);

        this.getContext().replaceContextMenu(UISearchListContextMenu.multiStrings(
            UIKeys.FILM_CONTROLLER_MOTION_PATH_BONES,
            bones,
            controller.motionPathBones.get(replay),
            (picked) -> controller.motionPathBones.set(replay, picked)
        ));
    }


    @Override
    public boolean isEmpty()
    {
        return false;
    }


    @Override
    public void setMouse(UIContext context)
    {
        this.xy(context.mouseX(), context.mouseY())
            .wh(this.column.area.w, this.column.area.h)
            .bounds(context.menu.overlay, 5);
    }
}
