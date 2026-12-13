package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShape;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShapeData;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive preview gizmo for {@link ColorClip} spatial masks
 * (Rectangle, Ellipse, Gradient, Polygon, and B-Spline).
 */
public class UIColorMaskGizmo
{
    private static final int DRAG_NONE = 0;
    private static final int DRAG_CENTER = 1;
    private static final int DRAG_WIDTH = 2;
    private static final int DRAG_HEIGHT = 3;
    private static final int DRAG_ROTATE = 4;
    private static final int DRAG_FEATHER = 5;
    private static final int DRAG_VERTEX = 6;
    private static final int HANDLE_HIT_R2 = 64;

    private final UIFilmPanel panel;
    private final float[] evalBuf = new float[ColorMaskShapeData.MAX_GPU_VERTS * 2];

    private int dragMode = DRAG_NONE;
    private int activeVertexIndex = -1;


    public UIColorMaskGizmo(UIFilmPanel panel)
    {
        this.panel = panel;
    }


    public void reset()
    {
        this.dragMode = DRAG_NONE;
        this.activeVertexIndex = -1;
    }


    public boolean mouseClicked(UIContext context, Area area)
    {
        ColorClip clip = this.getActiveClip();

        if (clip == null || area.w <= 0 || area.h <= 0)
        {
            return false;
        }

        ColorMaskShape shape = ColorMaskShape.fromName(clip.maskShape.get());

        if (shape == ColorMaskShape.NONE)
        {
            return false;
        }

        MaskState s = this.readState(clip, context.getTransition());

        if (shape.isFreeform())
        {
            return this.tryClickFreeform(clip, s, context, area);
        }

        if (context.mouseButton != 0)
        {
            return false;
        }

        return this.tryClickParametric(clip, shape, s, context, area);
    }


    public boolean mouseReleased()
    {
        if (this.dragMode != DRAG_NONE)
        {
            this.dragMode = DRAG_NONE;
            this.activeVertexIndex = -1;
            this.panel.cameraEditor.markLastUndoNoMerging();

            return true;
        }

        return false;
    }


    public void render(UIContext context, Area area)
    {
        ColorClip clip = this.getActiveClip();

        if (clip == null || area.w <= 0 || area.h <= 0)
        {
            return;
        }

        ColorMaskShape shape = ColorMaskShape.fromName(clip.maskShape.get());

        if (shape == ColorMaskShape.NONE)
        {
            return;
        }

        if (this.dragMode != DRAG_NONE)
        {
            if (Window.isMouseButtonPressed(0))
            {
                this.applyDrag(clip, shape, area, context.mouseX, context.mouseY, context.getTransition());
            }
            else
            {
                this.dragMode = DRAG_NONE;
                this.activeVertexIndex = -1;
                this.panel.cameraEditor.markLastUndoNoMerging();
            }
        }

        MaskState s = this.readState(clip, context.getTransition());
        int color = BBSSettings.editorCircleGizmoColor == null ? Colors.WHITE : BBSSettings.editorCircleGizmoColor.get();
        int featherColor = Colors.mulA(color, 0.72F);
        int cageColor = Colors.mulA(color, 0.45F);

        context.batcher.clip(area, context);

        if (shape == ColorMaskShape.RECTANGLE)
        {
            this.renderRectGizmo(context, area, s, color, featherColor);
        }
        else if (shape == ColorMaskShape.ELLIPSE)
        {
            this.renderEllipseGizmo(context, area, s, color, featherColor);
        }
        else if (shape == ColorMaskShape.GRADIENT)
        {
            this.renderGradientGizmo(context, area, s, color, featherColor);
        }
        else if (shape.isFreeform())
        {
            this.renderFreeformGizmo(context, area, shape, s, color, cageColor);
        }

        int cxPx = (int) Math.round(area.x + s.cx() * area.w);
        int cyPx = (int) Math.round(area.y + s.cy() * area.h);

        this.renderCrosshair(context, cxPx, cyPx, color);
        context.batcher.unclip(context);

        String label = String.format("Mask: %s (%.2f, %.2f | F:%.2f)", shape.getLabel(), s.cx(), s.cy(), s.feather());

        context.batcher.text(label, cxPx + 9, cyPx - 8, color);
    }


    private ColorClip getActiveClip()
    {
        if (this.panel == null || !this.panel.cameraEditor.isVisible())
        {
            return null;
        }

        Clip clip = this.panel.cameraEditor.getClip();

        if (clip instanceof ColorClip colorClip && clip.enabled.get())
        {
            return colorClip;
        }

        return null;
    }


    private float relativeTick(ColorClip clip, float transition)
    {
        float cursor = this.panel.cameraEditor.getKeyframeCursor(transition);

        return MathUtils.clamp(cursor - clip.tick.get(), 0F, (float) clip.duration.get());
    }


    private MaskState readState(ColorClip clip, float transition)
    {
        float t = this.relativeTick(clip, transition);
        double cx = this.readPointAxis(clip, true, t);
        double cy = this.readPointAxis(clip, false, t);
        double w = this.readDouble(clip.maskWidth, ColorClip.DEFAULT_MASK_WIDTH, clip.maskWidthChannel, t);
        double h = this.readDouble(clip.maskHeight, ColorClip.DEFAULT_MASK_HEIGHT, clip.maskHeightChannel, t);
        double rot = this.readDouble(clip.maskRotation, 0D, clip.maskRotationChannel, t);
        double feather = this.readDouble(clip.maskFeather, ColorClip.DEFAULT_MASK_FEATHER, clip.maskFeatherChannel, t);
        ColorMaskShapeData points = clip.maskPointsChannel.isEmpty()
            ? clip.maskPoints.get()
            : clip.maskPointsChannel.interpolate(t);

        return new MaskState(t, cx, cy, Math.max(0.01D, w), Math.max(0.01D, h), rot, Math.max(0D, feather), points == null ? ColorMaskShapeData.createDefault() : points);
    }


    private double readPointAxis(ColorClip clip, boolean isX, float t)
    {
        KeyframeChannel<Double> ch = isX ? clip.maskCenterXChannel : clip.maskCenterYChannel;
        double base = isX ? clip.maskCenter.get().x : clip.maskCenter.get().y;
        double def = isX ? ColorClip.DEFAULT_MASK_CENTER_X : ColorClip.DEFAULT_MASK_CENTER_Y;

        return ch.isEmpty() ? base : (base - def) + ch.interpolate(t);
    }


    private double readDouble(ValueDouble base, double def, KeyframeChannel<Double> ch, float t)
    {
        return ch.isEmpty() ? base.get() : (base.get() - def) + ch.interpolate(t);
    }


    private void writeDouble(ColorClip clip, ValueDouble base, double def, KeyframeChannel<Double> ch, float t, double value)
    {
        boolean autoKeyframe = clip.autoTrack.get() || BBSSettings.autoKeyframe.get();

        if (autoKeyframe)
        {
            double chVal = value - (base.get() - def);

            this.panel.cameraEditor.editMultiple(ch, (channel) -> channel.insert(t, chVal));
        }
        else if (!ch.isEmpty())
        {
            double chOffset = ch.interpolate(t) - def;

            this.panel.cameraEditor.editMultiple(base, (v) -> v.set(value - chOffset));
        }
        else
        {
            this.panel.cameraEditor.editMultiple(base, (v) -> v.set(value));
        }
    }


    private void writeCenter(ColorClip clip, float t, double nx, double ny)
    {
        boolean autoKeyframe = clip.autoTrack.get() || BBSSettings.autoKeyframe.get();

        if (autoKeyframe)
        {
            double chX = nx - (clip.maskCenter.get().x - ColorClip.DEFAULT_MASK_CENTER_X);
            double chY = ny - (clip.maskCenter.get().y - ColorClip.DEFAULT_MASK_CENTER_Y);

            this.panel.cameraEditor.editMultiple(clip.maskCenterXChannel, (ch) -> ch.insert(t, chX));
            this.panel.cameraEditor.editMultiple(clip.maskCenterYChannel, (ch) -> ch.insert(t, chY));
        }
        else if (!clip.maskCenterXChannel.isEmpty() || !clip.maskCenterYChannel.isEmpty())
        {
            double baseX = clip.maskCenterXChannel.isEmpty() ? nx : nx - (clip.maskCenterXChannel.interpolate(t) - ColorClip.DEFAULT_MASK_CENTER_X);
            double baseY = clip.maskCenterYChannel.isEmpty() ? ny : ny - (clip.maskCenterYChannel.interpolate(t) - ColorClip.DEFAULT_MASK_CENTER_Y);

            this.panel.cameraEditor.editMultiple(clip.maskCenter, (p) -> p.get().set(baseX, baseY, 0D));
        }
        else
        {
            this.panel.cameraEditor.editMultiple(clip.maskCenter, (p) -> p.get().set(nx, ny, 0D));
        }
    }


    private void writePoints(ColorClip clip, float t, ColorMaskShapeData data)
    {
        boolean autoKeyframe = clip.autoTrack.get() || BBSSettings.autoKeyframe.get();

        if (autoKeyframe)
        {
            this.panel.cameraEditor.editMultiple(clip.maskPointsChannel, (ch) -> ch.insert(t, data.copy()));
        }
        else
        {
            this.panel.cameraEditor.editMultiple(clip.maskPoints, (v) -> v.set(data.copy()));
        }
    }


    private boolean tryClickParametric(ColorClip clip, ColorMaskShape shape, MaskState s, UIContext context, Area area)
    {
        int mx = context.mouseX;
        int my = context.mouseY;
        double aspect = area.w / (double) area.h;
        double rad = Math.toRadians(s.rot());
        int cxPx = (int) Math.round(area.x + s.cx() * area.w);
        int cyPx = (int) Math.round(area.y + s.cy() * area.h);

        if (this.hit(mx, my, cxPx, cyPx, 144) || Screen.hasAltDown())
        {
            this.dragMode = DRAG_CENTER;
            this.applyDrag(clip, shape, area, mx, my, context.getTransition());

            return true;
        }

        if (shape == ColorMaskShape.GRADIENT)
        {
            double[] rotHandle = this.localToScreen(0.18D, 0D, s.cx(), s.cy(), rad, aspect, area);
            double[] featherHandle = this.localToScreen(s.feather() * 0.5D, 0D, s.cx(), s.cy(), rad, aspect, area);

            if (this.hit(mx, my, rotHandle[0], rotHandle[1], HANDLE_HIT_R2))
            {
                this.dragMode = DRAG_ROTATE;
                this.applyDrag(clip, shape, area, mx, my, context.getTransition());

                return true;
            }

            if (this.hit(mx, my, featherHandle[0], featherHandle[1], HANDLE_HIT_R2))
            {
                this.dragMode = DRAG_FEATHER;
                this.applyDrag(clip, shape, area, mx, my, context.getTransition());

                return true;
            }

            return false;
        }

        double halfW = s.w() * 0.5D * aspect;
        double halfH = s.h() * 0.5D;
        double[] wHandlePos = this.localToScreen(halfW, 0D, s.cx(), s.cy(), rad, aspect, area);
        double[] wHandleNeg = this.localToScreen(-halfW, 0D, s.cx(), s.cy(), rad, aspect, area);
        double[] hHandlePos = this.localToScreen(0D, halfH, s.cx(), s.cy(), rad, aspect, area);
        double[] hHandleNeg = this.localToScreen(0D, -halfH, s.cx(), s.cy(), rad, aspect, area);
        double[] rotHandle = this.localToScreen(0D, -(halfH + 0.08D), s.cx(), s.cy(), rad, aspect, area);
        double[] featherHandle = this.localToScreen(halfW + s.feather() * 0.5D, 0D, s.cx(), s.cy(), rad, aspect, area);

        if (this.hit(mx, my, rotHandle[0], rotHandle[1], HANDLE_HIT_R2))
        {
            this.dragMode = DRAG_ROTATE;
            this.applyDrag(clip, shape, area, mx, my, context.getTransition());

            return true;
        }

        if (this.hit(mx, my, wHandlePos[0], wHandlePos[1], HANDLE_HIT_R2) || this.hit(mx, my, wHandleNeg[0], wHandleNeg[1], HANDLE_HIT_R2))
        {
            this.dragMode = DRAG_WIDTH;
            this.applyDrag(clip, shape, area, mx, my, context.getTransition());

            return true;
        }

        if (this.hit(mx, my, hHandlePos[0], hHandlePos[1], HANDLE_HIT_R2) || this.hit(mx, my, hHandleNeg[0], hHandleNeg[1], HANDLE_HIT_R2))
        {
            this.dragMode = DRAG_HEIGHT;
            this.applyDrag(clip, shape, area, mx, my, context.getTransition());

            return true;
        }

        if (this.hit(mx, my, featherHandle[0], featherHandle[1], HANDLE_HIT_R2))
        {
            this.dragMode = DRAG_FEATHER;
            this.applyDrag(clip, shape, area, mx, my, context.getTransition());

            return true;
        }

        return false;
    }


    private boolean tryClickFreeform(ColorClip clip, MaskState s, UIContext context, Area area)
    {
        int mx = context.mouseX;
        int my = context.mouseY;
        List<ColorMaskShapeData.Point> pts = s.points().getPoints();
        int n = pts.size();

        for (int i = 0; i < n; i++)
        {
            double[] sp = this.controlPointToScreen(pts.get(i), s, area);

            if (this.hit(mx, my, sp[0], sp[1], HANDLE_HIT_R2))
            {
                if (context.mouseButton == 1 || (context.mouseButton == 0 && Screen.hasAltDown()))
                {
                    if (n > ColorMaskShapeData.MIN_CONTROL_POINTS)
                    {
                        ColorMaskShapeData next = s.points().copy();

                        next.getPoints().remove(i);
                        this.writePoints(clip, s.t(), next);
                        this.panel.cameraEditor.markLastUndoNoMerging();
                    }

                    return true;
                }

                if (context.mouseButton == 0)
                {
                    this.dragMode = DRAG_VERTEX;
                    this.activeVertexIndex = i;
                    this.applyDrag(clip, ColorMaskShape.fromName(clip.maskShape.get()), area, mx, my, context.getTransition());

                    return true;
                }
            }
        }

        if (context.mouseButton != 0)
        {
            return false;
        }

        int cxPx = (int) Math.round(area.x + s.cx() * area.w);
        int cyPx = (int) Math.round(area.y + s.cy() * area.h);

        if (this.hit(mx, my, cxPx, cyPx, 144))
        {
            this.dragMode = DRAG_CENTER;
            this.applyDrag(clip, ColorMaskShape.fromName(clip.maskShape.get()), area, mx, my, context.getTransition());

            return true;
        }

        if (n < ColorMaskShapeData.MAX_CONTROL_POINTS)
        {
            for (int i = 0; i < n; i++)
            {
                double[] a = this.controlPointToScreen(pts.get(i), s, area);
                double[] b = this.controlPointToScreen(pts.get((i + 1) % n), s, area);

                if (this.distToSegmentSq(mx, my, a[0], a[1], b[0], b[1]) <= 36D)
                {
                    double[] local = this.screenToControlPoint(mx, my, s, area);
                    ColorMaskShapeData next = s.points().copy();
                    List<ColorMaskShapeData.Point> updated = new ArrayList<>(next.getPoints());

                    updated.add(i + 1, new ColorMaskShapeData.Point((float) local[0], (float) local[1]));
                    next.setPoints(updated);
                    this.writePoints(clip, s.t(), next);
                    this.dragMode = DRAG_VERTEX;
                    this.activeVertexIndex = i + 1;

                    return true;
                }
            }
        }

        return false;
    }


    private void applyDrag(ColorClip clip, ColorMaskShape shape, Area area, int mouseX, int mouseY, float transition)
    {
        MaskState s = this.readState(clip, transition);
        double aspect = area.w / (double) area.h;
        double rad = Math.toRadians(s.rot());

        if (this.dragMode == DRAG_CENTER)
        {
            double nx = MathUtils.clamp((mouseX - area.x) / (double) area.w, -0.5D, 1.5D);
            double ny = MathUtils.clamp((mouseY - area.y) / (double) area.h, -0.5D, 1.5D);

            this.writeCenter(clip, s.t(), nx, ny);
        }
        else if (this.dragMode == DRAG_WIDTH)
        {
            double[] local = this.screenToLocal(mouseX, mouseY, s.cx(), s.cy(), rad, aspect, area);
            double newW = MathUtils.clamp((Math.abs(local[0]) * 2D) / aspect, 0.01D, 4D);

            this.writeDouble(clip, clip.maskWidth, ColorClip.DEFAULT_MASK_WIDTH, clip.maskWidthChannel, s.t(), newW);
        }
        else if (this.dragMode == DRAG_HEIGHT)
        {
            double[] local = this.screenToLocal(mouseX, mouseY, s.cx(), s.cy(), rad, aspect, area);
            double newH = MathUtils.clamp(Math.abs(local[1]) * 2D, 0.01D, 4D);

            this.writeDouble(clip, clip.maskHeight, ColorClip.DEFAULT_MASK_HEIGHT, clip.maskHeightChannel, s.t(), newH);
        }
        else if (this.dragMode == DRAG_ROTATE)
        {
            double dx = ((mouseX - area.x) / (double) area.w - s.cx()) * aspect;
            double dy = (mouseY - area.y) / (double) area.h - s.cy();
            double angle = Math.toDegrees(Math.atan2(dy, dx));
            double deg = shape == ColorMaskShape.GRADIENT ? angle : angle + 90D;

            while (deg > 180D)
            {
                deg -= 360D;
            }

            while (deg < -180D)
            {
                deg += 360D;
            }

            this.writeDouble(clip, clip.maskRotation, 0D, clip.maskRotationChannel, s.t(), deg);
        }
        else if (this.dragMode == DRAG_FEATHER)
        {
            double[] local = this.screenToLocal(mouseX, mouseY, s.cx(), s.cy(), rad, aspect, area);
            double edgeOffset = shape == ColorMaskShape.GRADIENT ? Math.abs(local[0]) : Math.max(0D, Math.abs(local[0]) - s.w() * 0.5D * aspect);
            double newFeather = MathUtils.clamp(edgeOffset * 2D, 0D, 2D);

            this.writeDouble(clip, clip.maskFeather, ColorClip.DEFAULT_MASK_FEATHER, clip.maskFeatherChannel, s.t(), newFeather);
        }
        else if (this.dragMode == DRAG_VERTEX && this.activeVertexIndex >= 0)
        {
            ColorMaskShapeData copy = s.points().copy();

            if (this.activeVertexIndex < copy.getPoints().size())
            {
                double[] pt = this.screenToControlPoint(mouseX, mouseY, s, area);

                copy.getPoints().get(this.activeVertexIndex).x = MathUtils.clamp((float) pt[0], -1F, 2F);
                copy.getPoints().get(this.activeVertexIndex).y = MathUtils.clamp((float) pt[1], -1F, 2F);
                this.writePoints(clip, s.t(), copy);
            }
        }
    }


    private void renderRectGizmo(UIContext context, Area area, MaskState s, int color, int featherColor)
    {
        double aspect = area.w / (double) area.h;
        double rad = Math.toRadians(s.rot());
        double hw = s.w() * 0.5D * aspect;
        double hh = s.h() * 0.5D;

        this.renderRotatedBox(context, area, s, hw, hh, rad, aspect, color, false);

        if (s.feather() > 0.002D)
        {
            double fh = s.feather() * 0.5D;

            this.renderRotatedBox(context, area, s, hw + fh, hh + fh, rad, aspect, featherColor, true);
        }

        this.renderParametricHandles(context, area, s, hw, hh, rad, aspect, color, featherColor);
    }


    private void renderEllipseGizmo(UIContext context, Area area, MaskState s, int color, int featherColor)
    {
        double aspect = area.w / (double) area.h;
        double rad = Math.toRadians(s.rot());
        double hw = s.w() * 0.5D * aspect;
        double hh = s.h() * 0.5D;

        this.renderRotatedEllipse(context, area, s, hw, hh, rad, aspect, color, false);

        if (s.feather() > 0.002D)
        {
            double fh = s.feather() * 0.5D;

            this.renderRotatedEllipse(context, area, s, hw + fh, hh + fh, rad, aspect, featherColor, true);
        }

        this.renderParametricHandles(context, area, s, hw, hh, rad, aspect, color, featherColor);
    }


    private void renderGradientGizmo(UIContext context, Area area, MaskState s, int color, int featherColor)
    {
        double aspect = area.w / (double) area.h;
        double rad = Math.toRadians(s.rot());
        double halfSpan = 0.6D;
        double fh = s.feather() * 0.5D;

        double[] a = this.localToScreen(0D, -halfSpan, s.cx(), s.cy(), rad, aspect, area);
        double[] b = this.localToScreen(0D, halfSpan, s.cx(), s.cy(), rad, aspect, area);

        this.renderLine(context, a[0], a[1], b[0], b[1], color, false);

        if (fh > 0.001D)
        {
            double[] p1 = this.localToScreen(fh, -halfSpan, s.cx(), s.cy(), rad, aspect, area);
            double[] p2 = this.localToScreen(fh, halfSpan, s.cx(), s.cy(), rad, aspect, area);
            double[] n1 = this.localToScreen(-fh, -halfSpan, s.cx(), s.cy(), rad, aspect, area);
            double[] n2 = this.localToScreen(-fh, halfSpan, s.cx(), s.cy(), rad, aspect, area);

            this.renderLine(context, p1[0], p1[1], p2[0], p2[1], featherColor, true);
            this.renderLine(context, n1[0], n1[1], n2[0], n2[1], featherColor, true);
        }

        double[] c = this.localToScreen(0D, 0D, s.cx(), s.cy(), rad, aspect, area);
        double[] rotH = this.localToScreen(0.18D, 0D, s.cx(), s.cy(), rad, aspect, area);
        double[] fH = this.localToScreen(fh, 0D, s.cx(), s.cy(), rad, aspect, area);

        this.renderLine(context, c[0], c[1], rotH[0], rotH[1], color, false);
        this.renderHandle(context, rotH[0], rotH[1], color);
        this.renderHandle(context, fH[0], fH[1], featherColor);
    }


    private void renderFreeformGizmo(UIContext context, Area area, ColorMaskShape shape, MaskState s, int color, int cageColor)
    {
        int count = s.points().evaluateVertices(
            shape == ColorMaskShape.BSPLINE,
            (float) s.cx(),
            (float) s.cy(),
            (float) s.w(),
            (float) s.h(),
            (float) s.rot(),
            this.evalBuf
        );

        for (int i = 0; i < count; i++)
        {
            int next = (i + 1) % count;
            double x1 = area.x + this.evalBuf[i * 2] * area.w;
            double y1 = area.y + this.evalBuf[i * 2 + 1] * area.h;
            double x2 = area.x + this.evalBuf[next * 2] * area.w;
            double y2 = area.y + this.evalBuf[next * 2 + 1] * area.h;

            this.renderLine(context, x1, y1, x2, y2, color, false);
        }

        List<ColorMaskShapeData.Point> pts = s.points().getPoints();
        int n = pts.size();

        if (shape == ColorMaskShape.BSPLINE)
        {
            for (int i = 0; i < n; i++)
            {
                double[] a = this.controlPointToScreen(pts.get(i), s, area);
                double[] b = this.controlPointToScreen(pts.get((i + 1) % n), s, area);

                this.renderLine(context, a[0], a[1], b[0], b[1], cageColor, true);
            }
        }

        for (int i = 0; i < n; i++)
        {
            double[] sp = this.controlPointToScreen(pts.get(i), s, area);
            int handleColor = i == this.activeVertexIndex ? Colors.A100 | Colors.GREEN : color;

            this.renderHandle(context, sp[0], sp[1], handleColor);
        }
    }


    private void renderParametricHandles(UIContext context, Area area, MaskState s, double hw, double hh, double rad, double aspect, int color, int featherColor)
    {
        double[] wPos = this.localToScreen(hw, 0D, s.cx(), s.cy(), rad, aspect, area);
        double[] wNeg = this.localToScreen(-hw, 0D, s.cx(), s.cy(), rad, aspect, area);
        double[] hPos = this.localToScreen(0D, hh, s.cx(), s.cy(), rad, aspect, area);
        double[] hNeg = this.localToScreen(0D, -hh, s.cx(), s.cy(), rad, aspect, area);
        double[] rotH = this.localToScreen(0D, -(hh + 0.08D), s.cx(), s.cy(), rad, aspect, area);
        double[] featherH = this.localToScreen(hw + s.feather() * 0.5D, 0D, s.cx(), s.cy(), rad, aspect, area);

        this.renderLine(context, hNeg[0], hNeg[1], rotH[0], rotH[1], color, false);
        this.renderHandle(context, wPos[0], wPos[1], color);
        this.renderHandle(context, wNeg[0], wNeg[1], color);
        this.renderHandle(context, hPos[0], hPos[1], color);
        this.renderHandle(context, hNeg[0], hNeg[1], color);
        this.renderHandle(context, rotH[0], rotH[1], color);
        this.renderHandle(context, featherH[0], featherH[1], featherColor);
    }


    private void renderRotatedBox(UIContext context, Area area, MaskState s, double hw, double hh, double rad, double aspect, int color, boolean dashed)
    {
        double[] tl = this.localToScreen(-hw, -hh, s.cx(), s.cy(), rad, aspect, area);
        double[] tr = this.localToScreen(hw, -hh, s.cx(), s.cy(), rad, aspect, area);
        double[] br = this.localToScreen(hw, hh, s.cx(), s.cy(), rad, aspect, area);
        double[] bl = this.localToScreen(-hw, hh, s.cx(), s.cy(), rad, aspect, area);

        this.renderLine(context, tl[0], tl[1], tr[0], tr[1], color, dashed);
        this.renderLine(context, tr[0], tr[1], br[0], br[1], color, dashed);
        this.renderLine(context, br[0], br[1], bl[0], bl[1], color, dashed);
        this.renderLine(context, bl[0], bl[1], tl[0], tl[1], color, dashed);
    }


    private void renderRotatedEllipse(UIContext context, Area area, MaskState s, double hw, double hh, double rad, double aspect, int color, boolean dashed)
    {
        int segments = 64;
        double[] prev = this.localToScreen(hw, 0D, s.cx(), s.cy(), rad, aspect, area);

        for (int i = 1; i <= segments; i++)
        {
            double a = (i / (double) segments) * Math.PI * 2D;
            double[] cur = this.localToScreen(Math.cos(a) * hw, Math.sin(a) * hh, s.cx(), s.cy(), rad, aspect, area);

            if (!dashed || (i % 2 == 1))
            {
                this.renderLine(context, prev[0], prev[1], cur[0], cur[1], color, false);
            }

            prev = cur;
        }
    }


    private void renderLine(UIContext context, double x1, double y1, double x2, double y2, int color, boolean dashed)
    {
        double dx = x2 - x1;
        double dy = y2 - y1;
        int steps = Math.max(1, (int) Math.ceil(Math.hypot(dx, dy)));

        for (int i = 0; i <= steps; i++)
        {
            if (dashed && (i / 6) % 2 == 1)
            {
                continue;
            }

            int px = (int) Math.round(x1 + dx * (i / (double) steps));
            int py = (int) Math.round(y1 + dy * (i / (double) steps));

            context.batcher.box(px, py, px + 1, py + 1, color);
        }
    }


    private void renderHandle(UIContext context, double x, double y, int color)
    {
        int px = (int) Math.round(x);
        int py = (int) Math.round(y);

        context.batcher.box(px - 3, py - 3, px + 4, py + 4, Colors.A100);
        context.batcher.box(px - 2, py - 2, px + 3, py + 3, color);
    }


    private void renderCrosshair(UIContext context, int px, int py, int color)
    {
        context.batcher.outline(px - 4, py - 4, px + 5, py + 5, color);
        context.batcher.box(px - 8, py, px - 4, py + 1, color);
        context.batcher.box(px + 5, py, px + 9, py + 1, color);
        context.batcher.box(px, py - 8, px + 1, py - 4, color);
        context.batcher.box(px, py + 5, px + 1, py + 9, color);
    }


    private double[] localToScreen(double lx, double ly, double cx, double cy, double rad, double aspect, Area area)
    {
        double cosA = Math.cos(rad);
        double sinA = Math.sin(rad);
        double rx = lx * cosA - ly * sinA;
        double ry = lx * sinA + ly * cosA;
        double sx = area.x + (cx + rx / aspect) * area.w;
        double sy = area.y + (cy + ry) * area.h;

        return new double[] {sx, sy};
    }


    private double[] screenToLocal(int mx, int my, double cx, double cy, double rad, double aspect, Area area)
    {
        double dx = ((mx - area.x) / (double) area.w - cx) * aspect;
        double dy = (my - area.y) / (double) area.h - cy;
        double cosA = Math.cos(-rad);
        double sinA = Math.sin(-rad);

        return new double[] {dx * cosA - dy * sinA, dx * sinA + dy * cosA};
    }


    private double[] controlPointToScreen(ColorMaskShapeData.Point pt, MaskState s, Area area)
    {
        double rad = Math.toRadians(s.rot());
        double cosA = Math.cos(rad);
        double sinA = Math.sin(rad);
        double lx = (pt.x - 0.5D) * (s.w() * 2D);
        double ly = (pt.y - 0.5D) * (s.h() * 2D);
        double rx = lx * cosA - ly * sinA;
        double ry = lx * sinA + ly * cosA;

        return new double[] {area.x + (s.cx() + rx) * area.w, area.y + (s.cy() + ry) * area.h};
    }


    private double[] screenToControlPoint(int mx, int my, MaskState s, Area area)
    {
        double rad = Math.toRadians(-s.rot());
        double cosA = Math.cos(rad);
        double sinA = Math.sin(rad);
        double dx = (mx - area.x) / (double) area.w - s.cx();
        double dy = (my - area.y) / (double) area.h - s.cy();
        double lx = dx * cosA - dy * sinA;
        double ly = dx * sinA + dy * cosA;

        return new double[]
        {
            0.5D + lx / Math.max(0.01D, s.w() * 2D),
            0.5D + ly / Math.max(0.01D, s.h() * 2D)
        };
    }


    private boolean hit(int mx, int my, double tx, double ty, double r2)
    {
        double dx = mx - tx;
        double dy = my - ty;

        return dx * dx + dy * dy <= r2;
    }


    private double distToSegmentSq(double px, double py, double x1, double y1, double x2, double y2)
    {
        double vx = x2 - x1;
        double vy = y2 - y1;
        double len2 = vx * vx + vy * vy;

        if (len2 < 1.0e-6D)
        {
            return (px - x1) * (px - x1) + (py - y1) * (py - y1);
        }

        double t = MathUtils.clamp(((px - x1) * vx + (py - y1) * vy) / len2, 0D, 1D);
        double cx = x1 + vx * t;
        double cy = y1 + vy * t;

        return (px - cx) * (px - cx) + (py - cy) * (py - cy);
    }


    private static record MaskState(
        float t,
        double cx,
        double cy,
        double w,
        double h,
        double rot,
        double feather,
        ColorMaskShapeData points
    )
    {}
}
