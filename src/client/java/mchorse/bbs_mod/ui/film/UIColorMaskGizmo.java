package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShape;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.gui.screen.Screen;

/**
 * Interactive preview gizmo for {@link ColorClip} 2D shape masks
 * (center, X/Y size, rotation, and feather with Auto Keyframe support).
 */
public class UIColorMaskGizmo
{
    private static final int MODE_NONE = 0;
    private static final int MODE_CENTER = 1;
    private static final int MODE_SIZE_X = 2;
    private static final int MODE_SIZE_Y = 3;
    private static final int MODE_ROTATE = 4;
    private static final int MODE_FEATHER = 5;

    private final UIFilmPanel panel;
    private int dragMode;
    private double startRatio = 1D;


    public UIColorMaskGizmo(UIFilmPanel panel)
    {
        this.panel = panel;
    }


    public void reset()
    {
        this.dragMode = MODE_NONE;
    }


    public boolean mouseClicked(UIContext context, Area area)
    {
        ColorClip clip = this.getActiveClip();

        if (clip != null && context.mouseButton == 0 && area.h > 0)
        {
            return this.tryClick(clip, context, area);
        }

        return false;
    }


    public boolean mouseReleased()
    {
        if (this.dragMode != MODE_NONE)
        {
            this.dragMode = MODE_NONE;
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

        if (this.dragMode != MODE_NONE)
        {
            if (Window.isMouseButtonPressed(0))
            {
                this.applyDrag(clip, area, context.mouseX, context.mouseY, context.getTransition());
            }
            else
            {
                this.dragMode = MODE_NONE;
                this.panel.cameraEditor.markLastUndoNoMerging();
            }
        }

        MaskMetrics m = this.computeMetrics(clip, area, context.getTransition());
        int color = BBSSettings.editorCircleGizmoColor == null ? Colors.WHITE : BBSSettings.editorCircleGizmoColor.get();
        int featherColor = Colors.mulA(color, 0.85F);

        context.batcher.clip(area, context);

        if (m.shape() == ColorMaskShape.ELLIPSE)
        {
            this.renderEllipse(context, m, m.sizeX() * area.h, m.sizeY() * area.h, color, false);

            if (m.feather() > 0.001D)
            {
                this.renderEllipse(context, m, (m.sizeX() + m.feather()) * area.h, (m.sizeY() + m.feather()) * area.h, featherColor, true);
            }
        }
        else if (m.shape() == ColorMaskShape.RECTANGLE)
        {
            this.renderRect(context, m, m.sizeX() * area.h, m.sizeY() * area.h, color, false);

            if (m.feather() > 0.001D)
            {
                this.renderRect(context, m, (m.sizeX() + m.feather()) * area.h, (m.sizeY() + m.feather()) * area.h, featherColor, true);
            }
        }
        else if (m.shape() == ColorMaskShape.LINEAR)
        {
            double span = Math.hypot(area.w, area.h);

            this.renderSegment(context, m, -span, 0D, span, 0D, color, false);

            if (m.feather() > 0.001D)
            {
                double fPx = m.feather() * area.h;

                this.renderSegment(context, m, -span, fPx, span, fPx, featherColor, true);
            }

            /* Tick on -Y side indicating graded region */
            this.renderSegment(context, m, 0D, 0D, 0D, -12D, color, false);
        }

        if (m.shape() != ColorMaskShape.LINEAR)
        {
            this.drawHandle(context, m.sizeXHandleX(), m.sizeXHandleY(), color);
            this.drawHandle(context, m.sizeYHandleX(), m.sizeYHandleY(), color);
            this.renderSegment(context, m, 0D, -Math.max(14D, m.sizeY() * area.h), 0D, -(Math.max(14D, m.sizeY() * area.h) + 18D), color, false);
        }

        this.drawHandle(context, m.rotHandleX(), m.rotHandleY(), color);
        this.drawHandle(context, m.featherHandleX(), m.featherHandleY(), featherColor);

        context.batcher.outline(m.px() - 5, m.py() - 5, m.px() + 6, m.py() + 6, color);
        context.batcher.box(m.px() - 9, m.py(), m.px() - 5, m.py() + 1, color);
        context.batcher.box(m.px() + 6, m.py(), m.px() + 10, m.py() + 1, color);
        context.batcher.box(m.px(), m.py() - 9, m.px() + 1, m.py() - 5, color);
        context.batcher.box(m.px(), m.py() + 6, m.px() + 1, m.py() + 10, color);
        context.batcher.box(m.px() - 1, m.py() - 1, m.px() + 2, m.py() + 2, color);
        context.batcher.unclip(context);

        String label = m.shape() == ColorMaskShape.LINEAR
            ? String.format("Mask %s (%.2f, %.2f | %.0f deg F:%.2f)", m.shape().getLabel(), m.cx(), m.cy(), m.rot(), m.feather())
            : String.format("Mask %s (%.2f, %.2f | %.2fx%.2f %.0f deg F:%.2f)", m.shape().getLabel(), m.cx(), m.cy(), m.sizeX(), m.sizeY(), m.rot(), m.feather());

        context.batcher.text(label, m.px() + 9, m.py() - 8, color);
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
            if (ColorMaskShape.fromName(colorClip.maskShape.get()) != ColorMaskShape.NONE)
            {
                return colorClip;
            }
        }

        return null;
    }


    private float relativeTick(ColorClip clip, float transition)
    {
        float cursor = this.panel.cameraEditor.getKeyframeCursor(transition);

        return MathUtils.clamp(cursor - clip.tick.get(), 0F, (float) clip.duration.get());
    }


    private double readAxis(ColorClip clip, boolean isX, float relTick)
    {
        KeyframeChannel<Double> channel = isX ? clip.maskCenterXChannel : clip.maskCenterYChannel;
        double base = isX ? clip.maskCenter.get().x : clip.maskCenter.get().y;
        double def = isX ? ColorClip.DEFAULT_MASK_CENTER_X : ColorClip.DEFAULT_MASK_CENTER_Y;

        return channel.isEmpty() ? base : (base - def) + channel.interpolate(relTick);
    }


    private double readDouble(ValueDouble base, double def, KeyframeChannel<Double> channel, float relTick)
    {
        return channel.isEmpty() ? base.get() : (base.get() - def) + channel.interpolate(relTick);
    }


    private void writeDouble(ValueDouble base, double def, KeyframeChannel<Double> channel, float relTick, boolean autoKeyframe, double value)
    {
        if (autoKeyframe)
        {
            double chVal = value - (base.get() - def);

            this.panel.cameraEditor.editMultiple(channel, (ch) -> ch.insert(relTick, chVal));
        }
        else if (!channel.isEmpty())
        {
            double chOffset = channel.interpolate(relTick) - def;

            this.panel.cameraEditor.editMultiple(base, (v) -> v.set(value - chOffset));
        }
        else
        {
            this.panel.cameraEditor.editMultiple(base, (v) -> v.set(value));
        }
    }


    private MaskMetrics computeMetrics(ColorClip clip, Area area, float transition)
    {
        float relTick = this.relativeTick(clip, transition);
        ColorMaskShape shape = ColorMaskShape.fromName(clip.maskShape.get());
        double cx = this.readAxis(clip, true, relTick);
        double cy = this.readAxis(clip, false, relTick);
        double sizeX = Math.max(0D, this.readDouble(clip.maskSizeX, ColorClip.DEFAULT_MASK_SIZE_X, clip.maskSizeXChannel, relTick));
        double sizeY = Math.max(0D, this.readDouble(clip.maskSizeY, ColorClip.DEFAULT_MASK_SIZE_Y, clip.maskSizeYChannel, relTick));
        double rot = this.readDouble(clip.maskRotation, ColorClip.DEFAULT_MASK_ROTATION, clip.maskRotationChannel, relTick);
        double feather = Math.max(0D, this.readDouble(clip.maskFeather, ColorClip.DEFAULT_MASK_FEATHER, clip.maskFeatherChannel, relTick));

        int px = (int) Math.round(area.x + cx * area.w);
        int py = (int) Math.round(area.y + cy * area.h);
        double rad = Math.toRadians(rot);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        double rX = Math.max(14D, sizeX * area.h);
        double rY = Math.max(14D, sizeY * area.h);
        double fPx = feather * area.h;

        int sxX = (int) Math.round(px + rX * cos);
        int sxY = (int) Math.round(py + rX * sin);
        int syX = (int) Math.round(px - rY * sin);
        int syY = (int) Math.round(py + rY * cos);

        int rotX;
        int rotY;
        int fX;
        int fY;

        if (shape == ColorMaskShape.LINEAR)
        {
            double rotDist = Math.max(40D, area.h * 0.25D);
            double fDist = Math.max(16D, fPx);

            rotX = (int) Math.round(px + rotDist * cos);
            rotY = (int) Math.round(py + rotDist * sin);
            fX = (int) Math.round(px - fDist * sin);
            fY = (int) Math.round(py + fDist * cos);
        }
        else
        {
            double rotDist = rY + 18D;
            double fDist = Math.max(22D, rX + fPx);

            rotX = (int) Math.round(px + rotDist * sin);
            rotY = (int) Math.round(py - rotDist * cos);
            fX = (int) Math.round(px - fDist * cos);
            fY = (int) Math.round(py - fDist * sin);
        }

        return new MaskMetrics(shape, cx, cy, sizeX, sizeY, rot, feather, px, py, cos, sin, sxX, sxY, syX, syY, rotX, rotY, fX, fY);
    }


    private boolean tryClick(ColorClip clip, UIContext context, Area area)
    {
        MaskMetrics m = this.computeMetrics(clip, area, context.getTransition());
        int mx = context.mouseX;
        int my = context.mouseY;
        boolean altClick = Screen.hasAltDown();

        if (altClick || this.isNear(mx, my, m.px(), m.py(), 12))
        {
            this.dragMode = MODE_CENTER;
        }
        else if (this.isNear(mx, my, m.rotHandleX(), m.rotHandleY(), 8))
        {
            this.dragMode = MODE_ROTATE;
        }
        else if (this.isNear(mx, my, m.featherHandleX(), m.featherHandleY(), 8))
        {
            this.dragMode = MODE_FEATHER;
        }
        else if (m.shape() != ColorMaskShape.LINEAR && this.isNear(mx, my, m.sizeXHandleX(), m.sizeXHandleY(), 8))
        {
            this.dragMode = MODE_SIZE_X;
            this.startRatio = m.sizeX() > 1.0e-4D ? m.sizeY() / m.sizeX() : 1D;
        }
        else if (m.shape() != ColorMaskShape.LINEAR && this.isNear(mx, my, m.sizeYHandleX(), m.sizeYHandleY(), 8))
        {
            this.dragMode = MODE_SIZE_Y;
            this.startRatio = m.sizeY() > 1.0e-4D ? m.sizeX() / m.sizeY() : 1D;
        }
        else
        {
            return false;
        }

        this.applyDrag(clip, area, mx, my, context.getTransition());

        return true;
    }


    private void applyDrag(ColorClip clip, Area area, int mouseX, int mouseY, float transition)
    {
        float relTick = this.relativeTick(clip, transition);
        boolean autoKeyframe = clip.autoTrack.get() || BBSSettings.autoKeyframe.get();

        if (this.dragMode == MODE_CENTER)
        {
            double nx = MathUtils.clamp((mouseX - area.x) / (double) area.w, 0D, 1D);
            double ny = MathUtils.clamp((mouseY - area.y) / (double) area.h, 0D, 1D);

            if (autoKeyframe)
            {
                double chX = nx - (clip.maskCenter.get().x - ColorClip.DEFAULT_MASK_CENTER_X);
                double chY = ny - (clip.maskCenter.get().y - ColorClip.DEFAULT_MASK_CENTER_Y);

                this.panel.cameraEditor.editMultiple(clip.maskCenterXChannel, (ch) -> ch.insert(relTick, chX));
                this.panel.cameraEditor.editMultiple(clip.maskCenterYChannel, (ch) -> ch.insert(relTick, chY));
            }
            else if (!clip.maskCenterXChannel.isEmpty() || !clip.maskCenterYChannel.isEmpty())
            {
                double baseX = clip.maskCenterXChannel.isEmpty() ? nx : nx - (clip.maskCenterXChannel.interpolate(relTick) - ColorClip.DEFAULT_MASK_CENTER_X);
                double baseY = clip.maskCenterYChannel.isEmpty() ? ny : ny - (clip.maskCenterYChannel.interpolate(relTick) - ColorClip.DEFAULT_MASK_CENTER_Y);

                this.panel.cameraEditor.editMultiple(clip.maskCenter, (p) -> p.get().set(baseX, baseY, 0D));
            }
            else
            {
                this.panel.cameraEditor.editMultiple(clip.maskCenter, (p) -> p.get().set(nx, ny, 0D));
            }

            return;
        }

        if (area.h <= 0)
        {
            return;
        }

        ColorMaskShape shape = ColorMaskShape.fromName(clip.maskShape.get());
        double cx = this.readAxis(clip, true, relTick);
        double cy = this.readAxis(clip, false, relTick);
        double rot = this.readDouble(clip.maskRotation, ColorClip.DEFAULT_MASK_ROTATION, clip.maskRotationChannel, relTick);
        double px = area.x + cx * area.w;
        double py = area.y + cy * area.h;
        double dx = mouseX - px;
        double dy = mouseY - py;
        double rad = Math.toRadians(rot);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double localX = dx * cos + dy * sin;
        double localY = -dx * sin + dy * cos;

        if (this.dragMode == MODE_SIZE_X)
        {
            double newX = MathUtils.clamp(Math.abs(localX) / (double) area.h, 0D, 4D);

            this.writeDouble(clip.maskSizeX, ColorClip.DEFAULT_MASK_SIZE_X, clip.maskSizeXChannel, relTick, autoKeyframe, newX);

            if (Screen.hasShiftDown())
            {
                double newY = MathUtils.clamp(newX * this.startRatio, 0D, 4D);

                this.writeDouble(clip.maskSizeY, ColorClip.DEFAULT_MASK_SIZE_Y, clip.maskSizeYChannel, relTick, autoKeyframe, newY);
            }
        }
        else if (this.dragMode == MODE_SIZE_Y)
        {
            double newY = MathUtils.clamp(Math.abs(localY) / (double) area.h, 0D, 4D);

            this.writeDouble(clip.maskSizeY, ColorClip.DEFAULT_MASK_SIZE_Y, clip.maskSizeYChannel, relTick, autoKeyframe, newY);

            if (Screen.hasShiftDown())
            {
                double newX = MathUtils.clamp(newY * this.startRatio, 0D, 4D);

                this.writeDouble(clip.maskSizeX, ColorClip.DEFAULT_MASK_SIZE_X, clip.maskSizeXChannel, relTick, autoKeyframe, newX);
            }
        }
        else if (this.dragMode == MODE_ROTATE)
        {
            double deg = shape == ColorMaskShape.LINEAR
                ? Math.toDegrees(Math.atan2(dy, dx))
                : Math.toDegrees(Math.atan2(dy, dx)) + 90D;

            if (deg > 180D)
            {
                deg -= 360D;
            }
            else if (deg < -180D)
            {
                deg += 360D;
            }

            if (Screen.hasShiftDown())
            {
                deg = Math.round(deg / 15D) * 15D;
            }

            this.writeDouble(clip.maskRotation, ColorClip.DEFAULT_MASK_ROTATION, clip.maskRotationChannel, relTick, autoKeyframe, deg);
        }
        else if (this.dragMode == MODE_FEATHER)
        {
            double newFeather;

            if (shape == ColorMaskShape.LINEAR)
            {
                newFeather = MathUtils.clamp(localY / (double) area.h, 0D, 4D);
            }
            else
            {
                double curX = this.readDouble(clip.maskSizeX, ColorClip.DEFAULT_MASK_SIZE_X, clip.maskSizeXChannel, relTick);

                newFeather = MathUtils.clamp((-localX / (double) area.h) - curX, 0D, 4D);
            }

            this.writeDouble(clip.maskFeather, ColorClip.DEFAULT_MASK_FEATHER, clip.maskFeatherChannel, relTick, autoKeyframe, newFeather);
        }
    }


    private boolean isNear(int mx, int my, int x, int y, int radius)
    {
        int dx = mx - x;
        int dy = my - y;

        return dx * dx + dy * dy <= radius * radius;
    }


    private void drawHandle(UIContext context, int x, int y, int color)
    {
        context.batcher.box(x - 3, y - 3, x + 4, y + 4, color);
    }


    private void renderEllipse(UIContext context, MaskMetrics m, double rx, double ry, int color, boolean dashed)
    {
        if (rx <= 1D && ry <= 1D)
        {
            return;
        }

        int steps = Math.max(128, (int) Math.ceil(Math.PI * 2D * Math.max(rx, ry)));

        for (int i = 0; i < steps; i++)
        {
            if (dashed && (i / 10) % 2 == 1)
            {
                continue;
            }

            double angle = i * (Math.PI * 2D / steps);
            double lx = Math.cos(angle) * rx;
            double ly = Math.sin(angle) * ry;
            int x = m.px() + (int) Math.round(lx * m.cos() - ly * m.sin());
            int y = m.py() + (int) Math.round(lx * m.sin() + ly * m.cos());

            context.batcher.box(x, y, x + 1, y + 1, color);
        }
    }


    private void renderRect(UIContext context, MaskMetrics m, double hx, double hy, int color, boolean dashed)
    {
        this.renderSegment(context, m, -hx, -hy, hx, -hy, color, dashed);
        this.renderSegment(context, m, hx, -hy, hx, hy, color, dashed);
        this.renderSegment(context, m, hx, hy, -hx, hy, color, dashed);
        this.renderSegment(context, m, -hx, hy, -hx, -hy, color, dashed);
    }


    private void renderSegment(UIContext context, MaskMetrics m, double lx0, double ly0, double lx1, double ly1, int color, boolean dashed)
    {
        double sx0 = m.px() + lx0 * m.cos() - ly0 * m.sin();
        double sy0 = m.py() + lx0 * m.sin() + ly0 * m.cos();
        double sx1 = m.px() + lx1 * m.cos() - ly1 * m.sin();
        double sy1 = m.py() + lx1 * m.sin() + ly1 * m.cos();
        int steps = Math.max(1, (int) Math.ceil(Math.hypot(sx1 - sx0, sy1 - sy0)));

        for (int i = 0; i <= steps; i++)
        {
            if (dashed && (i / 6) % 2 == 1)
            {
                continue;
            }

            double t = i / (double) steps;
            int x = (int) Math.round(sx0 + (sx1 - sx0) * t);
            int y = (int) Math.round(sy0 + (sy1 - sy0) * t);

            context.batcher.box(x, y, x + 1, y + 1, color);
        }
    }


    private static record MaskMetrics(
        ColorMaskShape shape,
        double cx,
        double cy,
        double sizeX,
        double sizeY,
        double rot,
        double feather,
        int px,
        int py,
        double cos,
        double sin,
        int sizeXHandleX,
        int sizeXHandleY,
        int sizeYHandleX,
        int sizeYHandleY,
        int rotHandleX,
        int rotHandleY,
        int featherHandleX,
        int featherHandleY
    )
    {}
}
