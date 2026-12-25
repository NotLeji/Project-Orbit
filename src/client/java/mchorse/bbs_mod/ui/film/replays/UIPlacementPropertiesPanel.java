package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.controller.CharacterPlacementMath;
import mchorse.bbs_mod.ui.film.controller.CharacterPlacementTool;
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
    private static final IKey STEP_15 = IKey.constant("15°");
    private static final IKey STEP_45 = IKey.constant("45°");
    private static final IKey STEP_90 = IKey.constant("90°");

    private final CharacterPlacementTool placement;

    private final UIElement scroll;
    private final UITrackpad yaw;
    private final UITrackpad pitch;
    private final UIButton stepButton;
    private final UIChoiceButton<CharacterPlacementMath.BrushMode> brushMode;
    private final UILabel radiusLabel;
    private final UITrackpad radius;
    private final UILabel countLabel;
    private final UITrackpad count;
    private final UILabel spacingLabel;
    private final UITrackpad spacing;
    private final UIToggle snapToSurface;
    private final UIButton reseed;
    private CharacterPlacementMath.BrushMode lastVisibleMode;

    private float lastBoundYaw = Float.NaN;
    private float lastBoundPitch = Float.NaN;
    private float lastBoundStep = Float.NaN;
    private CharacterPlacementMath.BrushMode lastBoundMode;
    private float lastBoundRadius = Float.NaN;
    private int lastBoundCount = Integer.MIN_VALUE;
    private float lastBoundSpacing = Float.NaN;
    private boolean lastBoundSnap;
    private boolean snapBoundInit;


    private static Icon brushIcon(CharacterPlacementMath.BrushMode mode)
    {
        return switch (mode)
        {
            case SINGLE -> Icons.POINTER;
            case CIRCLE -> Icons.CIRCLE;
            case RING -> Icons.OUTLINE_SPHERE;
            case ARC -> Icons.ARC;
            case SQUARE -> Icons.SQUARE;
            case GRID -> Icons.MAZE;
            case LINE -> Icons.LINE;
            case SPIRAL -> Icons.REFRESH;
            case SCATTER -> Icons.SPRAY;
        };
    }


    private static IKey brushLabel(CharacterPlacementMath.BrushMode mode)
    {
        return switch (mode)
        {
            case SINGLE -> UIKeys.FILM_PLACEMENT_BRUSH_SINGLE;
            case CIRCLE -> UIKeys.FILM_PLACEMENT_BRUSH_CIRCLE;
            case RING -> UIKeys.FILM_PLACEMENT_BRUSH_RING;
            case ARC -> UIKeys.FILM_PLACEMENT_BRUSH_ARC;
            case SQUARE -> UIKeys.FILM_PLACEMENT_BRUSH_SQUARE;
            case GRID -> UIKeys.FILM_PLACEMENT_BRUSH_GRID;
            case LINE -> UIKeys.FILM_PLACEMENT_BRUSH_LINE;
            case SPIRAL -> UIKeys.FILM_PLACEMENT_BRUSH_SPIRAL;
            case SCATTER -> UIKeys.FILM_PLACEMENT_BRUSH_SCATTER;
        };
    }


    public UIPlacementPropertiesPanel(CharacterPlacementTool placement)
    {
        this.placement = placement;

        this.yaw = new UITrackpad((v) -> this.placement.setTargetYaw(v.floatValue()));
        this.yaw.limit(-180D, 180D).tooltip(UIKeys.FILM_PLACEMENT_YAW);
        this.yaw.valueBinding(() ->
        {
            float v = this.placement.getTargetYaw();

            if (this.lastBoundYaw != v)
            {
                this.lastBoundYaw = v;
                this.yaw.setValue(v);
            }
        });

        this.pitch = new UITrackpad((v) -> this.placement.setTargetPitch(v.floatValue()));
        this.pitch.limit(-90D, 90D).tooltip(UIKeys.FILM_PLACEMENT_PITCH);
        this.pitch.valueBinding(() ->
        {
            float v = this.placement.getTargetPitch();

            if (this.lastBoundPitch != v)
            {
                this.lastBoundPitch = v;
                this.pitch.setValue(v);
            }
        });

        UIButton rotateCCW = new UIButton(IKey.constant("-"), (b) -> this.placement.stepRotate(false));
        UIButton rotateCW = new UIButton(IKey.constant("+"), (b) -> this.placement.stepRotate(true));

        this.stepButton = new UIButton(IKey.EMPTY, (b) -> this.cycleRotationStep());
        this.stepButton.tooltip(UIKeys.FILM_PLACEMENT_ROTATION_STEP);
        this.stepButton.valueBinding(() ->
        {
            float step = this.placement.getRotationStep();

            if (this.lastBoundStep != step)
            {
                this.lastBoundStep = step;
                int rounded = (int) step;

                this.stepButton.label = rounded == 15 ? STEP_15 : (rounded == 45 ? STEP_45 : (rounded == 90 ? STEP_90 : IKey.constant(rounded + "°")));
            }
        });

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
            Arrays.asList(CharacterPlacementMath.BrushMode.values()),
            UIPlacementPropertiesPanel::brushIcon,
            UIPlacementPropertiesPanel::brushLabel
        ).callback(this.placement::setBrushMode);
        this.brushMode.valueBinding(() ->
        {
            CharacterPlacementMath.BrushMode mode = this.placement.getBrushMode();

            if (this.lastBoundMode != mode)
            {
                this.lastBoundMode = mode;
                this.brushMode.setValue(mode);
            }
        });

        this.radius = new UITrackpad((v) -> this.placement.setBrushRadius(v.floatValue()));
        this.radius.limit(0.5D, 32D).tooltip(UIKeys.FILM_PLACEMENT_RADIUS);
        this.radius.valueBinding(() ->
        {
            float v = this.placement.getBrushRadius();

            if (this.lastBoundRadius != v)
            {
                this.lastBoundRadius = v;
                this.radius.setValue(v);
            }
        });

        this.count = new UITrackpad((v) -> this.placement.setBrushCount(v.intValue()));
        this.count.limit(1D, CharacterPlacementMath.MAX_BRUSH_POINTS).integer().tooltip(UIKeys.FILM_PLACEMENT_COUNT);
        this.count.valueBinding(() ->
        {
            int v = this.placement.getBrushCount();

            if (this.lastBoundCount != v)
            {
                this.lastBoundCount = v;
                this.count.setValue(v);
            }
        });

        this.spacing = new UITrackpad((v) -> this.placement.setBrushSpacing(v.floatValue()));
        this.spacing.limit(0.5D, 16D).tooltip(UIKeys.FILM_PLACEMENT_SPACING);
        this.spacing.valueBinding(() ->
        {
            float v = this.placement.getBrushSpacing();

            if (this.lastBoundSpacing != v)
            {
                this.lastBoundSpacing = v;
                this.spacing.setValue(v);
            }
        });

        this.snapToSurface = new UIToggle(UIKeys.FILM_PLACEMENT_SNAP_SURFACE, (b) -> this.placement.setSnapToSurface(b.getValue()));
        this.snapToSurface.valueBinding(() ->
        {
            boolean v = this.placement.isSnapToSurface();

            if (!this.snapBoundInit || this.lastBoundSnap != v)
            {
                this.snapBoundInit = true;
                this.lastBoundSnap = v;
                this.snapToSurface.setValue(v);
            }
        });

        this.reseed = new UIButton(UIKeys.FILM_PLACEMENT_RESEED, (b) -> this.placement.reseedScatter());

        this.radiusLabel = UI.label(UIKeys.FILM_PLACEMENT_RADIUS, 12, Colors.LIGHTEST_GRAY);
        this.countLabel = UI.label(UIKeys.FILM_PLACEMENT_COUNT, 12, Colors.LIGHTEST_GRAY);
        this.spacingLabel = UI.label(UIKeys.FILM_PLACEMENT_SPACING, 12, Colors.LIGHTEST_GRAY);

        UISection brushSection = new UISection(UIKeys.FILM_PLACEMENT_SECTION_BRUSH);

        brushSection.fields.add(
            this.brushMode,
            this.radiusLabel, this.radius,
            this.countLabel, this.count,
            this.spacingLabel, this.spacing,
            this.snapToSurface,
            this.reseed
        );

        this.scroll = UI.scrollView(UIConstants.MARGIN, UIConstants.SCROLL_PADDING, orientationSection, brushSection);

        this.scroll.relative(this).x(0).y(0).w(1F).h(1F);
        this.add(this.scroll);
        this.updateBrushFieldVisibility(this.placement.getBrushMode(), false);
    }


    private void updateBrushFieldVisibility(CharacterPlacementMath.BrushMode mode, boolean relayout)
    {
        boolean showRadius = mode != CharacterPlacementMath.BrushMode.SINGLE && mode != CharacterPlacementMath.BrushMode.LINE;
        boolean showCount = mode != CharacterPlacementMath.BrushMode.SINGLE && mode != CharacterPlacementMath.BrushMode.GRID;
        boolean showSpacing = mode == CharacterPlacementMath.BrushMode.GRID || mode == CharacterPlacementMath.BrushMode.LINE;
        boolean showSnap = mode != CharacterPlacementMath.BrushMode.SINGLE;
        boolean showReseed = mode == CharacterPlacementMath.BrushMode.SCATTER;

        this.radiusLabel.setVisible(showRadius);
        this.radius.setVisible(showRadius);
        this.countLabel.setVisible(showCount);
        this.count.setVisible(showCount);
        this.spacingLabel.setVisible(showSpacing);
        this.spacing.setVisible(showSpacing);
        this.snapToSurface.setVisible(showSnap);
        this.reseed.setVisible(showReseed);
        this.lastVisibleMode = mode;

        if (relayout)
        {
            this.scroll.resize();
        }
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
        CharacterPlacementMath.BrushMode mode = this.placement.getBrushMode();

        if (mode != this.lastVisibleMode)
        {
            this.updateBrushFieldVisibility(mode, true);
        }

        super.render(context);
    }
}
