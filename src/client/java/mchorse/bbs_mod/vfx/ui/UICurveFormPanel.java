package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIBlockStateEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import mchorse.bbs_mod.vfx.forms.CurvePoint;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Editor panel for {@link CurveForm}.
 */
public class UICurveFormPanel extends UIFormPanel<CurveForm>
{
    private static final String[] TAPER_NAMES = {"Linear", "Ease In", "Ease Out", "Smooth"};

    public final UIColor color;
    public final UITrackpad width;
    public final UIToggle closed;
    public final UITrackpad resolution;
    public final UIToggle extrudeSolid;
    public final UIToggle extrudeBlocks;
    public final UIBlockStateEditor extrudeBlock;
    public final UITrackpad extrudeSpacing;
    public final UITrackpad extrudeScale;
    public final UIToggle extrudeAlign;
    public final UIToggle extrudeConnect;
    public final UIToggle taperEnabled;
    public final UITrackpad taperStart;
    public final UITrackpad taperEnd;
    public UIButton taperCurve;
    public final UITrackpad trimStart;
    public final UITrackpad trimEnd;

    public final UIStringList pointsList;
    public final UIButton addPoint;
    public final UIButton removePoint;
    public final UITrackpad pointWidth;
    public final UIElement pointWidthLabel;


    public UICurveFormPanel(UIForm editor)
    {
        super(editor);

        this.color = VfxUI.tip(new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha(), "Ribbon base color and alpha");
        this.width = VfxUI.tip(new UITrackpad((v) -> this.form.width.set(v.floatValue())), "Ribbon width in blocks");
        this.width.limit(0.001F, Float.POSITIVE_INFINITY).values(0.01F).increment(0.05F);
        this.closed = VfxUI.tip(new UIToggle(IKey.constant("Closed"), (b) -> this.form.closed.set(b.getValue())), "Connect the last point back to the first point");
        this.resolution = VfxUI.tip(new UITrackpad((v) -> this.form.resolution.set(v.intValue())), "Spline subdivision segments per span");
        this.resolution.limit(1, 256, true).increment(1);

        this.extrudeSolid = VfxUI.tip(new UIToggle(IKey.constant("Extrude Solid"), (b) -> this.form.extrudeSolid.set(b.getValue())), "Render a solid tube/ribbon along the curve");
        this.extrudeBlocks = VfxUI.tip(new UIToggle(IKey.constant("Extrude Block"), (b) -> this.form.extrudeBlocks.set(b.getValue())), "Stamp Minecraft blocks along the curve path");
        this.extrudeBlock = new UIBlockStateEditor((s) -> this.form.extrudeBlock.set(s));
        this.extrudeSpacing = VfxUI.tip(new UITrackpad((v) -> this.form.extrudeSpacing.set(v.floatValue())), "Spacing between extruded blocks");
        this.extrudeSpacing.limit(0.05F, Float.POSITIVE_INFINITY).values(0.1F);
        this.extrudeScale = VfxUI.tip(new UITrackpad((v) -> this.form.extrudeScale.set(v.floatValue())), "Scale of extruded blocks");
        this.extrudeScale.limit(0.01F, Float.POSITIVE_INFINITY).values(0.05F);
        this.extrudeAlign = VfxUI.tip(new UIToggle(IKey.constant("Align to curve"), (b) -> this.form.extrudeAlign.set(b.getValue())), "Rotate extruded blocks to face curve tangent");
        this.extrudeConnect = VfxUI.tip(new UIToggle(IKey.constant("Connect (no gaps)"), (b) -> this.form.extrudeConnect.set(b.getValue())), "Stretch extruded segments so no gaps appear");

        this.taperEnabled = VfxUI.tip(new UIToggle(IKey.constant("Enable taper"), (b) -> this.form.taperEnabled.set(b.getValue())), "Taper ribbon width at start and end");
        this.taperStart = VfxUI.tip(new UITrackpad((v) -> this.form.taperStart.set(v.floatValue())), "Start taper fraction (0..1)");
        this.taperStart.limit(0F, 1F).values(0.05F);
        this.taperEnd = VfxUI.tip(new UITrackpad((v) -> this.form.taperEnd.set(v.floatValue())), "End taper fraction (0..1)");
        this.taperEnd.limit(0F, 1F).values(0.05F);
        this.taperCurve = VfxUI.tip(new UIButton(IKey.constant("Linear"), (b) ->
        {
            int next = (this.form.taperCurve.get() + 1) % TAPER_NAMES.length;

            this.form.taperCurve.set(next);
            this.taperCurve.label = IKey.constant(TAPER_NAMES[next]);
        }), "Easing curve for taper falloff");

        this.trimStart = VfxUI.tip(new UITrackpad((v) -> this.form.trimStart.set(v.floatValue())), "Clip start of the curve (0..1)");
        this.trimStart.limit(0F, 1F).values(0.05F);
        this.trimEnd = VfxUI.tip(new UITrackpad((v) -> this.form.trimEnd.set(v.floatValue())), "Clip end of the curve (0..1)");
        this.trimEnd.limit(0F, 1F).values(0.05F);

        this.pointsList = new UIStringList((l) -> this.onPickPoint());
        this.pointsList.background().h(UIStringList.DEFAULT_HEIGHT * 6);
        this.addPoint = VfxUI.tip(new UIButton(IKey.constant("Add point"), (b) -> this.addPoint()), "Append a control point along the path");
        this.removePoint = VfxUI.tip(new UIButton(IKey.constant("Remove"), (b) -> this.removePoint()), "Delete the selected control point");
        this.pointWidth = VfxUI.tip(new UITrackpad((v) ->
        {
            CurvePoint point = this.selectedPoint();

            if (point != null)
            {
                point.width.set(v.floatValue());
            }
        }), "Per-point ribbon width multiplier");
        this.pointWidth.limit(0.001F, Float.POSITIVE_INFINITY).values(0.05F);
        this.pointWidthLabel = UI.label(IKey.constant("Point width"));

        this.options.add(VfxUI.section("Curve (Essentials)", true,
            UI.label(IKey.constant("Tip: Add Follow Curve clip on Camera -> pick this actor -> keyframe Offset 0..1")),
            this.color, this.width, this.closed, this.resolution));
        this.options.add(VfxUI.section("Points", true, UI.row(this.addPoint, this.removePoint), this.pointsList,
            ((UICurveForm) this.editor).pointGizmo(), this.pointWidthLabel, this.pointWidth));
        this.options.add(VfxUI.section("Extrude (Advanced)", false, this.extrudeSolid, this.extrudeBlocks, this.extrudeBlock,
            UI.row(this.extrudeSpacing, this.extrudeScale), UI.row(this.extrudeAlign, this.extrudeConnect)));
        this.options.add(VfxUI.section("Taper (Advanced)", false, this.taperEnabled, UI.row(this.taperStart, this.taperEnd), this.taperCurve));
        this.options.add(VfxUI.section("Trim (Advanced)", false, UI.row(this.trimStart, this.trimEnd)));
    }


    private void onPickPoint()
    {
        this.selectPoint(this.pointsList.getIndex());
    }


    private CurvePoint selectedPoint()
    {
        List<CurvePoint> pts = this.form.points.getAllTyped();
        int index = this.pointsList.getIndex();

        return index >= 0 && index < pts.size() ? pts.get(index) : null;
    }


    private void rebuildList()
    {
        List<CurvePoint> pts = this.form.points.getAllTyped();
        List<String> names = new ArrayList<>();

        for (int i = 0; i < pts.size(); i++)
        {
            names.add("Point " + i);
        }

        this.pointsList.clear();
        this.pointsList.add(names);
    }


    private void selectPoint(int index)
    {
        List<CurvePoint> pts = this.form.points.getAllTyped();

        if (index < 0 || index >= pts.size())
        {
            this.pointsList.deselect();
            ((UICurveForm) this.editor).selectPoint(null);

            return;
        }

        this.pointsList.setIndex(index);

        CurvePoint point = pts.get(index);

        ((UICurveForm) this.editor).selectPoint(point);
        this.pointWidth.setValue(point.width.get());
    }


    private void addPoint()
    {
        List<CurvePoint> pts = this.form.points.getAllTyped();

        if (pts.isEmpty())
        {
            this.form.addPoint(0F, 0F, 0F, 0.2F);
        }
        else
        {
            Vector3f last = this.form.pointPosition(pts.get(pts.size() - 1));

            this.form.addPoint(last.x + 0.5F, last.y, last.z, 0.2F);
        }

        this.rebuildList();
        this.selectPoint(this.form.points.getAllTyped().size() - 1);
    }


    private void removePoint()
    {
        int index = this.pointsList.getIndex();

        if (index < 0)
        {
            return;
        }

        this.form.removePoint(index);
        this.rebuildList();

        List<CurvePoint> pts = this.form.points.getAllTyped();

        this.selectPoint(pts.isEmpty() ? -1 : Math.min(index, pts.size() - 1));
    }


    @Override
    public void startEdit(CurveForm form)
    {
        super.startEdit(form);

        this.color.setColor(form.color.get().getARGBColor());
        this.width.setValue(form.width.get());
        this.closed.setValue(form.closed.get());
        this.resolution.setValue(form.resolution.get());
        this.extrudeSolid.setValue(form.extrudeSolid.get());
        this.extrudeBlocks.setValue(form.extrudeBlocks.get());
        this.extrudeBlock.setBlockState(form.extrudeBlock.get());
        this.extrudeSpacing.setValue(form.extrudeSpacing.get());
        this.extrudeScale.setValue(form.extrudeScale.get());
        this.extrudeAlign.setValue(form.extrudeAlign.get());
        this.extrudeConnect.setValue(form.extrudeConnect.get());
        this.taperEnabled.setValue(form.taperEnabled.get());
        this.taperStart.setValue(form.taperStart.get());
        this.taperEnd.setValue(form.taperEnd.get());
        this.taperCurve.label = IKey.constant(TAPER_NAMES[Math.max(0, Math.min(TAPER_NAMES.length - 1, form.taperCurve.get()))]);
        this.trimStart.setValue(form.trimStart.get());
        this.trimEnd.setValue(form.trimEnd.get());

        this.rebuildList();
        this.selectPoint(this.form.points.getAllTyped().isEmpty() ? -1 : 0);
    }
}
