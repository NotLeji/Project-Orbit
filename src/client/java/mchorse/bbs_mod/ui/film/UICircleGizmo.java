package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.screen.ChromaticAberrationClip;
import mchorse.bbs_mod.camera.clips.screen.DofFocusClip;
import mchorse.bbs_mod.camera.clips.screen.LensOpticsClip;
import mchorse.bbs_mod.camera.clips.screen.LensRadiusSettings;
import mchorse.bbs_mod.camera.clips.screen.RadialBlurClip;
import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.camera.values.ValuePoint;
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
 * Interactive preview circle gizmo (center, radius, feather) for screen clips.
 */
public class UICircleGizmo
{
    private final UIFilmPanel panel;
    private int dragMode;


    public UICircleGizmo(UIFilmPanel panel)
    {
        this.panel = panel;
    }


    public void reset()
    {
        this.dragMode = 0;
    }


    public boolean mouseClicked(UIContext context, Area area)
    {
        CircleGizmoTarget target = this.getActiveTarget();

        if (target != null && context.mouseButton == 0 && area.h > 0)
        {
            return this.tryClick(target, context, area);
        }

        return false;
    }


    public boolean mouseReleased()
    {
        if (this.dragMode != 0)
        {
            this.dragMode = 0;
            this.panel.cameraEditor.markLastUndoNoMerging();

            return true;
        }

        return false;
    }


    public void render(UIContext context, Area area)
    {
        CircleGizmoTarget target = this.getActiveTarget();

        if (target == null || area.w <= 0 || area.h <= 0)
        {
            return;
        }

        if (this.dragMode != 0)
        {
            if (Window.isMouseButtonPressed(0))
            {
                this.applyDrag(target, area, context.mouseX, context.mouseY, context.getTransition());
            }
            else
            {
                this.dragMode = 0;
                this.panel.cameraEditor.markLastUndoNoMerging();
            }
        }

        CircleMetrics m = this.computeMetrics(target, area, context.getTransition());
        int color = BBSSettings.editorCircleGizmoColor == null ? Colors.WHITE : BBSSettings.editorCircleGizmoColor.get();
        int featherColor = Colors.mulA(color, 0.85F);

        boolean hasRings = target.radius() != null && target.feather() != null;

        context.batcher.clip(area, context);

        if (hasRings)
        {
            this.renderCircle(context, m.px(), m.py(), m.rPx(), color, false);
            this.renderCircle(context, m.px(), m.py(), m.fPx(), featherColor, true);

            context.batcher.box(m.rHandleX() - 2, m.py() - 2, m.rHandleX() + 3, m.py() + 3, color);
            context.batcher.box(m.px() - 3, m.fHandleY() - 3, m.px() + 4, m.fHandleY() + 4, featherColor);
        }

        context.batcher.outline(m.px() - 5, m.py() - 5, m.px() + 6, m.py() + 6, color);
        context.batcher.box(m.px() - 9, m.py(), m.px() - 5, m.py() + 1, color);
        context.batcher.box(m.px() + 6, m.py(), m.px() + 10, m.py() + 1, color);
        context.batcher.box(m.px(), m.py() - 9, m.px() + 1, m.py() - 5, color);
        context.batcher.box(m.px(), m.py() + 6, m.px() + 1, m.py() + 10, color);
        context.batcher.box(m.px() - 1, m.py() - 1, m.px() + 2, m.py() + 2, color);
        context.batcher.unclip(context);

        String label = hasRings
            ? String.format("%s (%.2f, %.2f | R:%.2f F:%.2f)", target.label(), m.cx(), m.cy(), m.rad(), m.feather())
            : String.format("%s (%.2f, %.2f)", target.label(), m.cx(), m.cy());

        context.batcher.text(label, m.px() + 9, m.py() - 8, color);
    }


    private CircleGizmoTarget getActiveTarget()
    {
        if (this.panel == null || !this.panel.cameraEditor.isVisible())
        {
            return null;
        }

        Clip clip = this.panel.cameraEditor.getClip();

        if (clip instanceof DofFocusClip dofClip && clip.enabled.get())
        {
            return new CircleGizmoTarget(
                dofClip, null, "DoF Focus", dofClip.point,
                DofFocusClip.DEFAULT_CENTER_X, DofFocusClip.DEFAULT_CENTER_Y,
                null, 0D, 0D,
                null, 0D, 0D, 1D, false,
                dofClip.xChannel, dofClip.yChannel, null, null, true
            );
        }

        if (clip instanceof RadialBlurClip radialClip && clip.enabled.get())
        {
            return new CircleGizmoTarget(
                radialClip, null, "Radial Blur", radialClip.point,
                RadialBlurClip.DEFAULT_CENTER_X, RadialBlurClip.DEFAULT_CENTER_Y,
                radialClip.radius, RadialBlurClip.DEFAULT_RADIUS, 2D,
                radialClip.feather, RadialBlurClip.DEFAULT_FEATHER, 2D, 1D, false,
                radialClip.xChannel, radialClip.yChannel, radialClip.radiusChannel, radialClip.featherChannel, true
            );
        }

        if (clip instanceof ChromaticAberrationClip caClip && clip.enabled.get())
        {
            return new CircleGizmoTarget(
                caClip, null, "Chromatic", caClip.center,
                ChromaticAberrationClip.DEFAULT_CENTER_X, ChromaticAberrationClip.DEFAULT_CENTER_Y,
                caClip.radius, ChromaticAberrationClip.DEFAULT_RADIUS, 2D,
                caClip.feather, ChromaticAberrationClip.DEFAULT_FEATHER, 2D, 1D, false,
                caClip.centerXChannel, caClip.centerYChannel, caClip.radiusChannel, caClip.featherChannel, false
            );
        }

        if (clip instanceof VignetteClip vigClip && clip.enabled.get())
        {
            return new CircleGizmoTarget(
                vigClip, null, "Vignette", vigClip.center,
                VignetteClip.DEFAULT_CENTER_X, VignetteClip.DEFAULT_CENTER_Y,
                vigClip.radiusBase, VignetteClip.DEFAULT_RADIUS, 2D,
                vigClip.smoothnessBase, VignetteClip.DEFAULT_SMOOTHNESS, 4D, 0.25D, false,
                vigClip.centerX, vigClip.centerY, vigClip.radius, vigClip.smoothness, false
            );
        }

        if (clip instanceof LensOpticsClip lensClip && clip.enabled.get())
        {
            return new CircleGizmoTarget(
                lensClip, lensClip, "Lens", lensClip.center,
                LensOpticsClip.DEFAULT_CENTER_X, LensOpticsClip.DEFAULT_CENTER_Y,
                lensClip.radiusX, LensOpticsClip.DEFAULT_RADIUS, 5D,
                lensClip.hardness, LensOpticsClip.DEFAULT_HARDNESS, 1D, 1D, true,
                lensClip.centerXChannel, lensClip.centerYChannel, null, lensClip.hardnessChannel, false
            );
        }

        return null;
    }


    private float relativeTick(CameraClip clip, float transition)
    {
        float cursor = this.panel.cameraEditor.getKeyframeCursor(transition);

        return MathUtils.clamp(cursor - clip.tick.get(), 0F, (float) clip.duration.get());
    }


    private double readAxis(CircleGizmoTarget target, boolean isX, float relTick)
    {
        KeyframeChannel<Double> channel = isX ? target.xChannel() : target.yChannel();
        double base = isX ? target.point().get().x : target.point().get().y;

        if (channel.isEmpty())
        {
            return base;
        }

        double def = isX ? target.defX() : target.defY();

        return target.override()
            ? channel.interpolate(relTick)
            : (base - def) + channel.interpolate(relTick);
    }


    private double readDouble(CircleGizmoTarget target, ValueDouble base, double def, KeyframeChannel<Double> channel, float relTick)
    {
        if (channel == null || channel.isEmpty())
        {
            return base.get();
        }

        return target.override() ? channel.interpolate(relTick) : (base.get() - def) + channel.interpolate(relTick);
    }


    private double readRadius(CircleGizmoTarget target, float relTick)
    {
        if (target.radius() == null)
        {
            return 0D;
        }

        if (target.lensClip() != null)
        {
            LensOpticsClip lens = target.lensClip();

            if (lens.radiusChannel.isEmpty())
            {
                return lens.radiusX.get();
            }

            LensRadiusSettings settings = lens.radiusChannel.interpolate(relTick);
            float channelX = settings == null ? 1F : settings.x;

            return Math.max(0D, (lens.radiusX.get() - LensOpticsClip.DEFAULT_RADIUS) + channelX);
        }

        return this.readDouble(target, target.radius(), target.defRadius(), target.radiusChannel(), relTick);
    }


    private double readFeather(CircleGizmoTarget target, float relTick)
    {
        if (target.feather() == null)
        {
            return 0D;
        }

        double raw = this.readDouble(target, target.feather(), target.defFeather(), target.featherChannel(), relTick);

        if (target.invertFeather())
        {
            return MathUtils.clamp(1D - raw, 0D, 1D);
        }

        return raw;
    }


    private void writeDouble(CircleGizmoTarget target, ValueDouble base, double def, KeyframeChannel<Double> channel, float relTick, boolean autoKeyframe, double value)
    {
        if (autoKeyframe)
        {
            double chVal = target.override() ? value : value - (base.get() - def);

            this.panel.cameraEditor.editMultiple(channel, (ch) -> ch.insert(relTick, chVal));
        }
        else if (!target.override() && !channel.isEmpty())
        {
            double chOffset = channel.interpolate(relTick) - def;

            this.panel.cameraEditor.editMultiple(base, (v) -> v.set(value - chOffset));
        }
        else
        {
            this.panel.cameraEditor.editMultiple(base, (v) -> v.set(value));
        }
    }


    private void writeRadius(CircleGizmoTarget target, float relTick, boolean autoKeyframe, double newRad)
    {
        if (target.lensClip() != null)
        {
            LensOpticsClip lens = target.lensClip();

            if (autoKeyframe)
            {
                LensRadiusSettings current = lens.radiusChannel.isEmpty() ? null : lens.radiusChannel.interpolate(relTick);
                float curRx = current == null ? 1F : current.x;
                float curRy = current == null ? 1F : current.y;
                float chRx = (float) (newRad - (lens.radiusX.get() - LensOpticsClip.DEFAULT_RADIUS));
                float chRy = Math.abs(curRx - curRy) < 1.0e-4F ? chRx : curRy;

                this.panel.cameraEditor.editMultiple(lens.radiusChannel, (ch) -> ch.insert(relTick, new LensRadiusSettings(chRx, chRy)));
            }
            else if (!lens.radiusChannel.isEmpty())
            {
                LensRadiusSettings settings = lens.radiusChannel.interpolate(relTick);
                double chRx = settings == null ? 1D : settings.x;
                double newBaseX = newRad - (chRx - LensOpticsClip.DEFAULT_RADIUS);

                this.panel.cameraEditor.editMultiple(lens.radiusX, (v) -> v.set(newBaseX));
            }
            else
            {
                this.panel.cameraEditor.editMultiple(lens.radiusX, (v) -> v.set(newRad));
                this.panel.cameraEditor.editMultiple(lens.radiusY, (v) -> v.set(newRad));
            }

            return;
        }

        this.writeDouble(target, target.radius(), target.defRadius(), target.radiusChannel(), relTick, autoKeyframe, newRad);
    }


    private void writeFeather(CircleGizmoTarget target, float relTick, boolean autoKeyframe, double newFeather)
    {
        double stored = target.invertFeather() ? MathUtils.clamp(1D - newFeather, 0D, 1D) : newFeather;

        this.writeDouble(target, target.feather(), target.defFeather(), target.featherChannel(), relTick, autoKeyframe, stored);
    }


    private CircleMetrics computeMetrics(CircleGizmoTarget target, Area area, float transition)
    {
        float relTick = this.relativeTick(target.clip(), transition);
        double cx = this.readAxis(target, true, relTick);
        double cy = this.readAxis(target, false, relTick);
        double rad = this.readRadius(target, relTick);
        double feather = this.readFeather(target, relTick);
        int px = (int) (area.x + cx * area.w);
        int py = (int) (area.y + cy * area.h);
        int rPx = (int) Math.round(rad * area.h);
        int fPx = (int) Math.round((rad + feather * target.featherScale()) * area.h);
        int rHandleX = px + Math.max(16, rPx);
        int fHandleY = py - Math.max(24, fPx);

        return new CircleMetrics(cx, cy, rad, feather, px, py, rPx, fPx, rHandleX, fHandleY);
    }


    private boolean tryClick(CircleGizmoTarget target, UIContext context, Area area)
    {
        CircleMetrics m = this.computeMetrics(target, area, context.getTransition());
        int dx = context.mouseX - m.px();
        int dy = context.mouseY - m.py();
        double dist = Math.hypot(dx, dy);
        boolean hasRings = target.radius() != null && target.feather() != null;
        boolean hitCenter = dx * dx + dy * dy <= 144;
        boolean hitRadius = hasRings && ((Math.pow(context.mouseX - m.rHandleX(), 2) + dy * dy <= 64) || (m.rPx() > 8 && Math.abs(dist - m.rPx()) <= 6D));
        boolean hitFeather = hasRings && ((dx * dx + Math.pow(context.mouseY - m.fHandleY(), 2) <= 64) || (m.fPx() > 12 && Math.abs(dist - m.fPx()) <= 6D));
        boolean altClick = Screen.hasAltDown();

        if (hitCenter || altClick)
        {
            this.dragMode = 1;
            this.applyDrag(target, area, context.mouseX, context.mouseY, context.getTransition());

            return true;
        }
        else if (hitRadius)
        {
            this.dragMode = 2;
            this.applyDrag(target, area, context.mouseX, context.mouseY, context.getTransition());

            return true;
        }
        else if (hitFeather)
        {
            this.dragMode = 3;
            this.applyDrag(target, area, context.mouseX, context.mouseY, context.getTransition());

            return true;
        }

        return false;
    }


    private void applyDrag(CircleGizmoTarget target, Area area, int mouseX, int mouseY, float transition)
    {
        float relTick = this.relativeTick(target.clip(), transition);
        boolean autoKeyframe = target.clip().autoTrack.get() || BBSSettings.autoKeyframe.get();

        if (this.dragMode == 1)
        {
            double nx = MathUtils.clamp((mouseX - area.x) / (double) area.w, 0D, 1D);
            double ny = MathUtils.clamp((mouseY - area.y) / (double) area.h, 0D, 1D);

            if (autoKeyframe)
            {
                double chX = target.override() ? nx : nx - (target.point().get().x - target.defX());
                double chY = target.override() ? ny : ny - (target.point().get().y - target.defY());

                this.panel.cameraEditor.editMultiple(target.xChannel(), (ch) -> ch.insert(relTick, chX));
                this.panel.cameraEditor.editMultiple(target.yChannel(), (ch) -> ch.insert(relTick, chY));
            }
            else if (!target.override() && (!target.xChannel().isEmpty() || !target.yChannel().isEmpty()))
            {
                double baseX = target.xChannel().isEmpty() ? nx : nx - (target.xChannel().interpolate(relTick) - target.defX());
                double baseY = target.yChannel().isEmpty() ? ny : ny - (target.yChannel().interpolate(relTick) - target.defY());

                this.panel.cameraEditor.editMultiple(target.point(), (p) -> p.get().set(baseX, baseY, 0D));
            }
            else
            {
                this.panel.cameraEditor.editMultiple(target.point(), (p) -> p.get().set(nx, ny, 0D));
            }
        }
        else if (area.h > 0)
        {
            double cx = this.readAxis(target, true, relTick);
            double cy = this.readAxis(target, false, relTick);
            double px = area.x + cx * area.w;
            double py = area.y + cy * area.h;
            double normDist = Math.hypot(mouseX - px, mouseY - py) / (double) area.h;

            if (this.dragMode == 2)
            {
                double newRad = MathUtils.clamp(normDist, 0D, target.maxRadius());

                this.writeRadius(target, relTick, autoKeyframe, newRad);
            }
            else if (this.dragMode == 3)
            {
                double currentRad = this.readRadius(target, relTick);
                double newFeather = MathUtils.clamp((normDist - currentRad) / target.featherScale(), 0D, target.maxFeather());

                this.writeFeather(target, relTick, autoKeyframe, newFeather);
            }
        }
    }


    private void renderCircle(UIContext context, int cx, int cy, int radius, int color, boolean dashed)
    {
        if (radius <= 2)
        {
            return;
        }

        int steps = Math.max(128, (int) Math.ceil(Math.PI * 2D * radius));

        for (int i = 0; i < steps; i++)
        {
            if (dashed && (i / 10) % 2 == 1)
            {
                continue;
            }

            double angle = i * (Math.PI * 2D / steps);
            int x = cx + (int) Math.round(Math.cos(angle) * radius);
            int y = cy + (int) Math.round(Math.sin(angle) * radius);

            if (dashed)
            {
                context.batcher.box(x - 1, y - 1, x + 1, y + 1, color);
            }
            else
            {
                context.batcher.box(x, y, x + 1, y + 1, color);
            }
        }
    }


    private static record CircleGizmoTarget(
        CameraClip clip,
        LensOpticsClip lensClip,
        String label,
        ValuePoint point,
        double defX,
        double defY,
        ValueDouble radius,
        double defRadius,
        double maxRadius,
        ValueDouble feather,
        double defFeather,
        double maxFeather,
        double featherScale,
        boolean invertFeather,
        KeyframeChannel<Double> xChannel,
        KeyframeChannel<Double> yChannel,
        KeyframeChannel<Double> radiusChannel,
        KeyframeChannel<Double> featherChannel,
        boolean override
    )
    {}


    private static record CircleMetrics(
        double cx,
        double cy,
        double rad,
        double feather,
        int px,
        int py,
        int rPx,
        int fPx,
        int rHandleX,
        int fHandleY
    )
    {}
}
