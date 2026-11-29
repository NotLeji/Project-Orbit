package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.controller.ReplayPlacementMath;
import mchorse.bbs_mod.ui.film.controller.ReplayPlacementTool;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Arrays;

/**
 * Right-hand properties panel for placement orientation (fixed Pitch/Yaw, Ctrl+R step) and brush settings.
 */
public class UIPlacementPropertiesPanel extends UIElement
{
    private final ReplayPlacementTool placement;

    private final UITrackpad yaw;
    private final UITrackpad pitch;
    private final UIButton stepButton;
    private final UIChoiceButton<ReplayPlacementMath.BrushMode> brushMode;
    private final UITrackpad radius;
    private final UITrackpad count;
    private final UITrackpad spacing;
    private final UIToggle snapToSurface;
    private final UIButton reseed;


    private static Icon brushIcon(ReplayPlacementMath.BrushMode mode)
    {
        return switch (mode)
        {
            case SINGLE -> Icons.POINTER;
            case SCATTER -> Icons.SPRAY;
            case RING -> Icons.OUTLINE_SPHERE;
            case GRID -> Icons.MAZE;
            case LINE -> Icons.LINE;
        };
    }


    private static IKey brushLabel(ReplayPlacementMath.BrushMode mode)
    {
        return switch (mode)
        {
            case SINGLE -> UIKeys.FILM_PLACEMENT_BRUSH_SINGLE;
            case SCATTER -> UIKeys.FILM_PLACEMENT_BRUSH_SCATTER;
            case RING -> UIKeys.FILM_PLACEMENT_BRUSH_RING;
            case GRID -> UIKeys.FILM_PLACEMENT_BRUSH_GRID;
            case LINE -> UIKeys.FILM_PLACEMENT_BRUSH_LINE;
        };
    }


    public UIPlacementPropertiesPanel(ReplayPlacementTool placement)
    {
        this.placement = placement;

        this.yaw = new UITrackpad((v) -> this.placement.setTargetYaw(v.floatValue()));
        this.yaw.limit(-180D, 180D).tooltip(UIKeys.FILM_PLACEMENT_YAW);
        this.yaw.valueBinding(() -> this.yaw.setValue(this.placement.getTargetYaw()));

        this.pitch = new UITrackpad((v) -> this.placement.setTargetPitch(v.floatValue()));
        this.pitch.limit(-90D, 90D).tooltip(UIKeys.FILM_PLACEMENT_PITCH);
        this.pitch.valueBinding(() -> this.pitch.setValue(this.placement.getTargetPitch()));

        UIButton rotateCCW = new UIButton(IKey.constant("-"), (b) -> this.placement.stepRotate(false));
        UIButton rotateCW = new UIButton(IKey.constant("+"), (b) -> this.placement.stepRotate(true));

        this.stepButton = new UIButton(IKey.EMPTY, (b) -> this.cycleRotationStep());
        this.stepButton.tooltip(UIKeys.FILM_PLACEMENT_ROTATION_STEP);
        this.stepButton.valueBinding(() -> this.stepButton.label = IKey.constant(((int) this.placement.getRotationStep()) + "°"));

        UIButton faceCamera = new UIButton(UIKeys.FILM_PLACEMENT_FACE_CAMERA, (b) -> this.placement.faceCamera());
        UIButton resetOrientation = new UIButton(UIKeys.FILM_PLACEMENT_RESET_ORIENTATION, (b) -> this.placement.resetOrientation());

        UISection orientationSection = new UISection(UIKeys.FILM_PLACEMENT_SECTION_ORIENTATION);

        orientationSection.fields.add(
            UI.label(UIKeys.FILM_PLACEMENT_YAW, 12, Colors.LIGHTEST_GRAY), this.yaw,
            UI.label(UIKeys.FILM_PLACEMENT_PITCH, 12, Colors.LIGHTEST_GRAY), this.pitch,
            UI.row(rotateCCW, this.stepButton, rotateCW),
            UI.row(faceCamera, resetOrientation)
        );

        this.brushMode = new UIChoiceButton<>(
            Arrays.asList(ReplayPlacementMath.BrushMode.values()),
            UIPlacementPropertiesPanel::brushIcon,
            UIPlacementPropertiesPanel::brushLabel
        ).callback(this.placement::setBrushMode);
        this.brushMode.valueBinding(() -> this.brushMode.setValue(this.placement.getBrushMode()));

        this.radius = new UITrackpad((v) -> this.placement.setBrushRadius(v.floatValue()));
        this.radius.limit(0.5D, 32D).tooltip(UIKeys.FILM_PLACEMENT_RADIUS);
        this.radius.valueBinding(() -> this.radius.setValue(this.placement.getBrushRadius()));

        this.count = new UITrackpad((v) -> this.placement.setBrushCount(v.intValue()));
        this.count.limit(1D, ReplayPlacementMath.MAX_BRUSH_POINTS).integer().tooltip(UIKeys.FILM_PLACEMENT_COUNT);
        this.count.valueBinding(() -> this.count.setValue(this.placement.getBrushCount()));

        this.spacing = new UITrackpad((v) -> this.placement.setBrushSpacing(v.floatValue()));
        this.spacing.limit(0.5D, 16D).tooltip(UIKeys.FILM_PLACEMENT_SPACING);
        this.spacing.valueBinding(() -> this.spacing.setValue(this.placement.getBrushSpacing()));

        this.snapToSurface = new UIToggle(UIKeys.FILM_PLACEMENT_SNAP_SURFACE, (b) -> this.placement.setSnapToSurface(b.getValue()));
        this.snapToSurface.valueBinding(() -> this.snapToSurface.setValue(this.placement.isSnapToSurface()));

        this.reseed = new UIButton(UIKeys.FILM_PLACEMENT_RESEED, (b) -> this.placement.reseedScatter());

        UILabel radiusLabel = UI.label(UIKeys.FILM_PLACEMENT_RADIUS, 12, Colors.LIGHTEST_GRAY);
        UILabel countLabel = UI.label(UIKeys.FILM_PLACEMENT_COUNT, 12, Colors.LIGHTEST_GRAY);
        UILabel spacingLabel = UI.label(UIKeys.FILM_PLACEMENT_SPACING, 12, Colors.LIGHTEST_GRAY);

        UISection brushSection = new UISection(UIKeys.FILM_PLACEMENT_SECTION_BRUSH);

        brushSection.fields.add(
            this.brushMode,
            radiusLabel, this.radius,
            countLabel, this.count,
            spacingLabel, this.spacing,
            this.snapToSurface,
            this.reseed
        );

        UIElement scroll = UI.scrollView(UIConstants.MARGIN, UIConstants.SCROLL_PADDING, orientationSection, brushSection);

        scroll.relative(this).x(0).y(0).w(1F).h(1F);
        this.add(scroll);
    }


    private void cycleRotationStep()
    {
        float current = this.placement.getRotationStep();

        if (current < 30F)
        {
            this.placement.setRotationStep(45F);
        }
        else if (current < 60F)
        {
            this.placement.setRotationStep(90F);
        }
        else
        {
            this.placement.setRotationStep(15F);
        }
    }


    @Override
    public void render(UIContext context)
    {
        ReplayPlacementMath.BrushMode mode = this.placement.getBrushMode();

        this.radius.setEnabled(mode == ReplayPlacementMath.BrushMode.SCATTER || mode == ReplayPlacementMath.BrushMode.RING || mode == ReplayPlacementMath.BrushMode.GRID);
        this.count.setEnabled(mode == ReplayPlacementMath.BrushMode.SCATTER || mode == ReplayPlacementMath.BrushMode.RING || mode == ReplayPlacementMath.BrushMode.LINE);
        this.spacing.setEnabled(mode == ReplayPlacementMath.BrushMode.GRID || mode == ReplayPlacementMath.BrushMode.LINE);
        this.snapToSurface.setEnabled(mode != ReplayPlacementMath.BrushMode.SINGLE);
        this.reseed.setEnabled(mode == ReplayPlacementMath.BrushMode.SCATTER);

        super.render(context);
    }
}
