package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.film.FilmTarget;
import mchorse.bbs_mod.film.replays.MotionPathValue;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.ui.ValueMotionPath;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UISliderTrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class UIMotionPathContextMenu extends UIContextMenu
{
    public UIIcon enable;
    public UIIcon pin;
    public UIIcon trackedBones;
    public UIIcon gradient;
    public UIIcon around;

    public UIMotionPathList paths;
    public UIIcon addPath;
    public UIIcon removePath;
    public UIIcon clearPaths;

    public UIColor color;
    public UISliderTrackpad width;

    public UIColor pastColor;
    public UIColor futureColor;

    public UIIcon frames;
    public UISliderTrackpad frameSize;

    public UIIcon keyframes;
    public UIColor keyframeColor;
    public UISliderTrackpad keyframeSize;

    public UIIcon current;
    public UIColor currentColor;
    public UISliderTrackpad currentSize;

    public UITrackpad before;
    public UITrackpad after;

    private UIElement column;

    private UIFilmPanel panel;
    private ValueMotionPath motionPath;

    public UIMotionPathContextMenu(UIFilmPanel panel, ValueMotionPath motionPath)
    {
        this.panel = panel;
        this.motionPath = motionPath;

        this.enable = new UIIcon(() -> this.motionPath.enabled.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.enabled.toggle());
        this.enable.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_TITLE);
        this.pin = new UIIcon(() -> this.panel.getController().motionPathPin.isPinned() ? Icons.LOCKED : Icons.UNLOCKED, (b) -> this.togglePin());
        this.pin.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_PIN);
        this.trackedBones = new UIIcon(Icons.LIMB, (b) -> this.openTrackedBones());
        this.trackedBones.highlight(this::hasTrackedBones, Direction.BOTTOM);
        this.trackedBones.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_TRACKED_BONES);
        this.gradient = new UIIcon(Icons.GRAPH, (b) -> this.motionPath.gradient.toggle());
        this.gradient.highlight(this.motionPath.gradient::get, Direction.BOTTOM);
        this.gradient.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_GRADIENT);
        this.around = new UIIcon(Icons.MAXIMIZE, (b) -> this.motionPath.aroundCurrent.toggle());
        this.around.highlight(this.motionPath.aroundCurrent::get, Direction.BOTTOM);
        this.around.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_AROUND);

        this.paths = new UIMotionPathList((picked) -> this.updatePathButtons());
        this.paths.background().h(UIConstants.LIST_ITEM_HEIGHT * 4);
        this.addPath = new UIIcon(Icons.ADD, (b) -> this.openTrackedBones());
        this.addPath.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_TRACKED_BONES);
        this.removePath = new UIIcon(Icons.REMOVE, (b) -> this.removeSelectedPath());
        this.clearPaths = new UIIcon(Icons.TRASH, (b) -> this.clearAllPaths());

        this.color = new UIColor((c) -> this.motionPath.color.set(c));
        this.color.setColor(this.motionPath.color.get());
        this.width = new UISliderTrackpad((v) -> this.motionPath.width.set(v.floatValue()));
        this.width.limit(0.005D, 0.5D, false).setValue(this.motionPath.width.get());

        this.pastColor = new UIColor((c) -> this.motionPath.pastColor.set(c));
        this.pastColor.setColor(this.motionPath.pastColor.get());
        this.futureColor = new UIColor((c) -> this.motionPath.futureColor.set(c));
        this.futureColor.setColor(this.motionPath.futureColor.get());

        this.frames = new UIIcon(() -> this.motionPath.frames.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.frames.toggle());
        this.frames.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_FRAMES);
        this.frameSize = new UISliderTrackpad((v) -> this.motionPath.frameSize.set(v.floatValue()));
        this.frameSize.limit(0.005D, 0.5D, false).setValue(this.motionPath.frameSize.get());

        this.keyframes = new UIIcon(() -> this.motionPath.keyframes.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.keyframes.toggle());
        this.keyframes.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_KEYFRAMES);
        this.keyframeColor = new UIColor((c) -> this.motionPath.keyframeColor.set(c));
        this.keyframeColor.setColor(this.motionPath.keyframeColor.get());
        this.keyframeSize = new UISliderTrackpad((v) -> this.motionPath.keyframeSize.set(v.floatValue()));
        this.keyframeSize.limit(0.005D, 0.5D, false).setValue(this.motionPath.keyframeSize.get());

        this.current = new UIIcon(() -> this.motionPath.current.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.motionPath.current.toggle());
        this.current.tooltip(UIKeys.FILM_CONTROLLER_MOTION_PATH_CURRENT);
        this.currentColor = new UIColor((c) -> this.motionPath.currentColor.set(c));
        this.currentColor.setColor(this.motionPath.currentColor.get());
        this.currentSize = new UISliderTrackpad((v) -> this.motionPath.currentSize.set(v.floatValue()));
        this.currentSize.limit(0.005D, 0.5D, false).setValue(this.motionPath.currentSize.get());

        this.before = new UITrackpad((v) -> this.motionPath.before.set(v.intValue()));
        this.before.limit(1, 1000, true).setValue(this.motionPath.before.get());
        this.after = new UITrackpad((v) -> this.motionPath.after.set(v.intValue()));
        this.after.limit(1, 1000, true).setValue(this.motionPath.after.get());

        this.column = UI.column(4, 8,
            UI.row(this.enable, this.pin, this.trackedBones, this.gradient, this.around),
            UI.row(UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_TRACKED_BONES).labelAnchor(0F, 0.5F), this.addPath, this.removePath, this.clearPaths),
            this.paths,
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_LINE), UI.row(this.color, this.width),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_GRADIENT), UI.row(this.pastColor, this.futureColor),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_FRAMES), UI.row(this.frames, this.frameSize),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_KEYFRAMES), UI.row(this.keyframes, this.keyframeColor, this.keyframeSize),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_CURRENT), UI.row(this.current, this.currentColor, this.currentSize),
            UI.label(UIKeys.FILM_CONTROLLER_MOTION_PATH_RANGE), UI.row(this.before, this.after)
        );
        this.column.relative(this).w(190);

        this.add(this.column);
        this.fillPaths();
        this.column.resize();
    }

    private Replay activeReplay()
    {
        UIFilmController controller = this.panel.getController();

        return controller.motionPathPin.isPinned() ? controller.motionPathPin.getReplay() : controller.getReplay();
    }

    private boolean hasTrackedBones()
    {
        Replay replay = this.activeReplay();

        return (replay != null && !replay.motionPaths.getAllTyped().isEmpty())
            || this.panel.getController().motionPathPin.hasTrackedBones(replay);
    }

    private void togglePin()
    {
        this.panel.getController().motionPathPin.toggle();
        this.fillPaths();
    }

    private void fillPaths()
    {
        List<UIMotionPathList.Entry> entries = new ArrayList<>();
        Replay replay = this.activeReplay();

        if (replay != null)
        {
            for (MotionPathValue path : replay.motionPaths.getAllTyped())
            {
                entries.add(new UIMotionPathList.Entry(replay, path));
            }
        }

        this.paths.setList(entries);
        this.addPath.setEnabled(replay != null);
        this.updatePathButtons();
    }

    private void updatePathButtons()
    {
        Replay replay = this.activeReplay();

        this.removePath.setEnabled(this.paths.getCurrentFirst() != null);
        this.clearPaths.setEnabled(replay != null && !replay.motionPaths.getAllTyped().isEmpty());
    }

    private void removeSelectedPath()
    {
        UIMotionPathList.Entry entry = this.paths.getCurrentFirst();

        if (entry != null)
        {
            MotionPath.remove(entry.replay(), entry.path());
            this.paths.deselect();
            this.fillPaths();
        }
    }

    private void clearAllPaths()
    {
        Replay replay = this.activeReplay();

        if (replay != null)
        {
            MotionPath.clear(replay);
            this.panel.getController().motionPathPin.clearTrackedBones(replay);
        }

        this.paths.deselect();
        this.fillPaths();
    }

    private void openTrackedBones()
    {
        UIFilmController controller = this.panel.getController();
        Replay replay = this.activeReplay();

        if (replay == null)
        {
            return;
        }

        IEntity entity = controller.getEntities().get(replay.getId());
        Form form = entity == null ? replay.form.get() : entity.getForm();

        if (entity == null || form == null)
        {
            return;
        }

        Set<String> rawBones = FormUtilsClient.getRenderer(form).collectMatrices(entity, 0F).keySet();
        List<String> bones = new ArrayList<>();

        for (String bone : rawBones)
        {
            if (bone != null && !bone.isEmpty())
            {
                bones.add(bone);
            }
        }

        if (bones.isEmpty())
        {
            return;
        }

        Set<String> tracked = new HashSet<>();

        for (MotionPathValue path : replay.motionPaths.getAllTyped())
        {
            String key = path.target.get();

            if (key != null && key.startsWith("bone:"))
            {
                tracked.add(key.substring("bone:".length()));
            }
        }

        UITrackedBonesContextMenu menu = new UITrackedBonesContextMenu(bones, tracked, (selected) ->
        {
            Set<String> wanted = new HashSet<>(selected);

            for (MotionPathValue existing : new ArrayList<>(replay.motionPaths.getAllTyped()))
            {
                String key = existing.target.get();

                if (key != null && key.startsWith("bone:") && !wanted.contains(key.substring("bone:".length())))
                {
                    MotionPath.remove(replay, existing);
                }
            }

            for (String bone : selected)
            {
                MotionPath.add(replay, MotionPath.key(FilmTarget.bone(bone, null)));
            }

            if (!selected.isEmpty() && !this.motionPath.enabled.get())
            {
                this.motionPath.enabled.set(true);
            }
        });

        this.getContext().replaceContextMenu(menu);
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

    /**
     * The selected replay's saved motion paths: a row names the bone after a colour swatch matching
     * its line in the viewport, turning red when the path's bone cannot be sampled.
     */
    private static class UIMotionPathList extends UIList<UIMotionPathList.Entry>
    {
        private static final int SWATCH = 6;
        private static final int SWATCH_GAP = 4;

        private UIMotionPathList(Consumer<List<Entry>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = UIConstants.LIST_ITEM_HEIGHT;
            this.emptyState(UIKeys.FILM_CONTROLLER_MOTION_PATH_EMPTY);
        }

        @Override
        protected String elementToString(UIContext context, int i, Entry element)
        {
            String key = element.path().target.get();

            if (MotionPath.ROOT.equals(key))
            {
                return UIKeys.FILM_CONTROLLER_MOTION_PATH_ROOT.get();
            }

            if (MotionPath.ANCHOR.equals(key))
            {
                return UIKeys.FILM_CONTROLLER_MOTION_PATH_ANCHOR.get();
            }

            return MotionPath.shortName(key);
        }

        @Override
        protected void renderElementPart(UIContext context, Entry element, int i, int x, int y, boolean hover, boolean selected)
        {
            FontRenderer font = context.batcher.getFont();
            int swatchX = x + 4;
            int swatchY = y + (this.scroll.scrollItemSize - SWATCH) / 2;
            int textX = swatchX + SWATCH + SWATCH_GAP;
            int maxWidth = Math.max(0, this.area.w - (textX - x) - 4);
            String label = font.limitToWidth(this.elementToString(context, i, element), maxWidth);
            int textColor = MotionPath.isBroken(element.replay(), element.path())
                ? Colors.RED
                : (hover || selected ? Colors.WHITE : Colors.LIGHTEST_GRAY);

            context.batcher.box(swatchX, swatchY, swatchX + SWATCH, swatchY + SWATCH, Colors.A100 | element.path().color.get());
            context.batcher.textShadow(label, textX, y + (this.scroll.scrollItemSize - font.getHeight()) / 2, textColor);
        }

        private record Entry(Replay replay, MotionPathValue path)
        {}
    }

    /**
     * Searchable multi-toggle bone picker popup for selecting one or more tracked motion-path bones.
     */
    private static class UITrackedBonesContextMenu extends UIContextMenu
    {
        private final UISearchList<String> search;
        private final UITrackedBoneList list;

        private UITrackedBonesContextMenu(List<String> bones, Set<String> tracked, Consumer<List<String>> callback)
        {
            this.list = new UITrackedBoneList(callback);
            this.list.multi().background();
            this.list.setList(bones);
            this.list.sort();

            List<String> sorted = this.list.getList();

            for (int i = 0; i < sorted.size(); i++)
            {
                if (tracked.contains(sorted.get(i)))
                {
                    this.list.addIndex(i);
                }
            }

            this.search = new UISearchList<>(this.list);
            this.search.label(UIKeys.GENERAL_SEARCH);
            this.search.full(this);

            this.add(this.search);
        }

        @Override
        public boolean isEmpty()
        {
            return this.list.getList().isEmpty();
        }

        @Override
        public void setMouse(UIContext context)
        {
            int rows = Math.min(Math.max(this.list.getList().size(), 4), 10);
            int height = 20 + rows * this.list.rowHeight() + 4;

            this.xy(context.mouseX(), context.mouseY())
                .wh(170, height)
                .bounds(context.menu.overlay, 5);
        }
    }

    private static class UITrackedBoneList extends UIStringList
    {
        private UITrackedBoneList(Consumer<List<String>> callback)
        {
            super(callback);
        }

        @Override
        protected void applySelectionOnClick(int index)
        {
            this.toggleIndex(index);
        }

        @Override
        protected void release()
        {
            /* Keep all toggled bones selected on mouse release instead of narrowing to one row. */
        }
    }
}
