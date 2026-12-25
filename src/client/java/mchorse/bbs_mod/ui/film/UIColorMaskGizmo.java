package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskData;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShape;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.DoubleClick;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Interactive preview gizmo for {@link ColorClip} multi-masks and Pen/Bezier path editing
 * (shape handles, pin placement, smooth Bezier tangent handles, edge insertion, and Auto Keyframe).
 */
public class UIColorMaskGizmo
{
    private static final int MODE_NONE = 0;
    private static final int MODE_CENTER = 1;
    private static final int MODE_SIZE_X = 2;
    private static final int MODE_SIZE_Y = 3;
    private static final int MODE_ROTATE = 4;
    private static final int MODE_FEATHER = 5;
    private static final int MODE_NODE_POS = 6;
    private static final int MODE_NODE_IN = 7;
    private static final int MODE_NODE_OUT = 8;
    private static final int MODE_PULL_HANDLE = 9;

    private final UIProjectPanel panel;
    private final DoubleClick<Integer> nodeDoubleClick = new DoubleClick<>(true);

    private int dragMode;
    private double startRatio = 1D;


    public UIColorMaskGizmo(UIProjectPanel panel)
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

        if (clip == null || area.h <= 0 || area.w <= 0)
        {
            return false;
        }

        ColorMaskData data = this.readMaskData(clip, context.getTransition());
        ColorMaskData.MaskEntry selected = this.getSelectedEntry(clip, data);

        if (selected == null || !selected.enabled)
        {
            return false;
        }

        if (selected.shape == ColorMaskShape.PATH)
        {
            return this.tryClickPath(clip, data, selected, context, area);
        }

        if (context.mouseButton == 0)
        {
            return this.tryClickShape(clip, selected, context, area);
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


    public boolean keyPressed(UIContext context)
    {
        if (!context.isPressed(GLFW.GLFW_KEY_DELETE) && !context.isPressed(GLFW.GLFW_KEY_BACKSPACE))
        {
            return false;
        }

        ColorClip clip = this.getActiveClip();

        if (clip == null || clip.selectedMaskNodeIndex < 0)
        {
            return false;
        }

        ColorMaskData data = this.readMaskData(clip, context.getTransition()).copy();
        ColorMaskData.MaskEntry entry = this.getSelectedEntry(clip, data);

        if (entry == null || entry.shape != ColorMaskShape.PATH || clip.selectedMaskNodeIndex >= entry.nodes.size())
        {
            return false;
        }

        entry.nodes.remove(clip.selectedMaskNodeIndex);
        clip.selectedMaskNodeIndex = Math.min(clip.selectedMaskNodeIndex, entry.nodes.size() - 1);
        this.commitMaskData(clip, data, context.getTransition(), true);

        return true;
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

        ColorMaskData data = this.readMaskData(clip, context.getTransition());
        List<ColorMaskData.MaskEntry> list = data.getMasks();

        if (list.isEmpty())
        {
            return;
        }

        int baseColor = BBSSettings.editorCircleGizmoColor == null ? Colors.WHITE : BBSSettings.editorCircleGizmoColor.get();
        int dimColor = Colors.mulA(baseColor, 0.35F);
        int featherColor = Colors.mulA(baseColor, 0.85F);
        int selectedIdx = clip.selectedMaskIndex;

        context.batcher.clip(area, context);

        for (int i = 0; i < list.size(); i++)
        {
            ColorMaskData.MaskEntry entry = list.get(i);

            if (!entry.enabled || entry.shape == ColorMaskShape.NONE)
            {
                continue;
            }

            boolean isSelected = i == selectedIdx;
            int color = isSelected ? baseColor : dimColor;

            if (entry.shape == ColorMaskShape.PATH)
            {
                this.renderPath(context, area, entry, color, isSelected, clip.selectedMaskNodeIndex);
            }
            else
            {
                this.renderShape(context, area, entry, color, isSelected ? featherColor : dimColor, isSelected);
            }
        }

        context.batcher.unclip(context);
    }


    private void renderShape(UIContext context, Area area, ColorMaskData.MaskEntry entry, int color, int featherColor, boolean isSelected)
    {
        ShapeMetrics m = this.computeMetrics(entry, area);

        if (entry.shape == ColorMaskShape.ELLIPSE)
        {
            this.renderEllipse(context, m, entry.sizeX * area.h, entry.sizeY * area.h, color, false);

            if (entry.feather > 0.001F)
            {
                this.renderEllipse(context, m, (entry.sizeX + entry.feather) * area.h, (entry.sizeY + entry.feather) * area.h, featherColor, true);
            }
        }
        else if (entry.shape == ColorMaskShape.RECTANGLE)
        {
            this.renderRect(context, m, entry.sizeX * area.h, entry.sizeY * area.h, color, false);

            if (entry.feather > 0.001F)
            {
                this.renderRect(context, m, (entry.sizeX + entry.feather) * area.h, (entry.sizeY + entry.feather) * area.h, featherColor, true);
            }
        }
        else if (entry.shape == ColorMaskShape.LINEAR)
        {
            double span = Math.hypot(area.w, area.h);

            this.renderLocalSegment(context, m, -span, 0D, span, 0D, color, false);

            if (entry.feather > 0.001F)
            {
                double fPx = entry.feather * area.h;

                this.renderLocalSegment(context, m, -span, fPx, span, fPx, featherColor, true);
            }

            this.renderLocalSegment(context, m, 0D, 0D, 0D, -12D, color, false);
        }

        if (!isSelected)
        {
            return;
        }

        if (entry.shape != ColorMaskShape.LINEAR)
        {
            this.drawHandle(context, m.sizeXHandleX(), m.sizeXHandleY(), color);
            this.drawHandle(context, m.sizeYHandleX(), m.sizeYHandleY(), color);
            this.renderLocalSegment(context, m, 0D, -Math.max(14D, entry.sizeY * area.h), 0D, -(Math.max(14D, entry.sizeY * area.h) + 18D), color, false);
        }

        this.drawHandle(context, m.rotHandleX(), m.rotHandleY(), color);
        this.drawHandle(context, m.featherHandleX(), m.featherHandleY(), featherColor);
        this.drawCrosshair(context, m.px(), m.py(), color);

        String label = entry.shape == ColorMaskShape.LINEAR
            ? String.format("%s (%.2f, %.2f | %.0f deg F:%.2f)", entry.shape.getLabel(), entry.centerX, entry.centerY, entry.rotation, entry.feather)
            : String.format("%s (%.2f, %.2f | %.2fx%.2f %.0f deg F:%.2f)", entry.shape.getLabel(), entry.centerX, entry.centerY, entry.sizeX, entry.sizeY, entry.rotation, entry.feather);

        context.batcher.text(label, m.px() + 9, m.py() - 8, color);
    }


    private void renderPath(UIContext context, Area area, ColorMaskData.MaskEntry entry, int color, boolean isSelected, int selectedNode)
    {
        List<ColorMaskData.BezierNode> nodes = entry.nodes;
        int n = nodes.size();

        if (n >= 2)
        {
            float[] pts = entry.tessellatePath(ColorMaskData.MAX_PATH_POINTS);
            int count = pts.length / 2;

            for (int i = 0; i < count; i++)
            {
                int next = i + 1;

                if (next >= count)
                {
                    if (!entry.closed || count < 3)
                    {
                        break;
                    }

                    next = 0;
                }

                double x0 = area.x + pts[i * 2] * area.w;
                double y0 = area.y + pts[i * 2 + 1] * area.h;
                double x1 = area.x + pts[next * 2] * area.w;
                double y1 = area.y + pts[next * 2 + 1] * area.h;

                this.renderScreenSegment(context, x0, y0, x1, y1, color, false);
            }
        }

        if (!isSelected)
        {
            return;
        }

        int handleColor = Colors.mulA(Colors.CYAN, 0.9F);
        int selectedColor = Colors.YELLOW;

        for (int i = 0; i < n; i++)
        {
            ColorMaskData.BezierNode node = nodes.get(i);
            int nx = (int) Math.round(area.x + node.x * area.w);
            int ny = (int) Math.round(area.y + node.y * area.h);
            boolean active = i == selectedNode;

            if (active || Math.abs(node.inX) > 1.0e-4F || Math.abs(node.inY) > 1.0e-4F || Math.abs(node.outX) > 1.0e-4F || Math.abs(node.outY) > 1.0e-4F)
            {
                if (Math.abs(node.inX) > 1.0e-4F || Math.abs(node.inY) > 1.0e-4F)
                {
                    int hx = (int) Math.round(area.x + (node.x + node.inX) * area.w);
                    int hy = (int) Math.round(area.y + (node.y + node.inY) * area.h);

                    this.renderScreenSegment(context, nx, ny, hx, hy, handleColor, true);
                    context.batcher.box(hx - 2, hy - 2, hx + 3, hy + 3, handleColor);
                }

                if (Math.abs(node.outX) > 1.0e-4F || Math.abs(node.outY) > 1.0e-4F)
                {
                    int hx = (int) Math.round(area.x + (node.x + node.outX) * area.w);
                    int hy = (int) Math.round(area.y + (node.y + node.outY) * area.h);

                    this.renderScreenSegment(context, nx, ny, hx, hy, handleColor, true);
                    context.batcher.box(hx - 2, hy - 2, hx + 3, hy + 3, handleColor);
                }
            }

            int pinColor = active ? selectedColor : color;

            context.batcher.box(nx - 3, ny - 3, nx + 4, ny + 4, Colors.A100);
            context.batcher.box(nx - 2, ny - 2, nx + 3, ny + 3, pinColor);
        }

        String hint = n < 3
            ? "Pen Mask: click preview to place pins (" + n + "/3+)"
            : String.format("Pen Mask (%d pins | F:%.2f)", n, entry.feather);

        context.batcher.text(hint, area.x + 8, area.y + 8, color);
    }


    private boolean tryClickPath(ColorClip clip, ColorMaskData data, ColorMaskData.MaskEntry entry, UIContext context, Area area)
    {
        int mx = context.mouseX;
        int my = context.mouseY;

        if (context.mouseButton == 1)
        {
            return this.tryRemovePinOnRightClick(clip, data, entry, area, mx, my, context.getTransition());
        }

        if (context.mouseButton != 0)
        {
            return false;
        }

        if (this.tryClickTangentHandle(clip, entry, area, mx, my))
        {
            return true;
        }

        if (this.tryClickExistingPin(clip, data, entry, area, mx, my, context.getTransition()))
        {
            return true;
        }

        float clickNx = MathUtils.clamp((mx - area.x) / (float) area.w, 0F, 1F);
        float clickNy = MathUtils.clamp((my - area.y) / (float) area.h, 0F, 1F);
        int insertAfter = this.findClosestSegment(entry, area, mx, my, 6D);
        ColorMaskData updated = data.copy();
        ColorMaskData.MaskEntry copyEntry = this.getSelectedEntry(clip, updated);

        if (copyEntry == null)
        {
            return false;
        }

        if (insertAfter >= 0)
        {
            int insertIdx = insertAfter + 1;

            copyEntry.nodes.add(insertIdx, new ColorMaskData.BezierNode(clickNx, clickNy));
            clip.selectedMaskNodeIndex = insertIdx;
            this.dragMode = MODE_NODE_POS;
        }
        else
        {
            copyEntry.nodes.add(new ColorMaskData.BezierNode(clickNx, clickNy));
            clip.selectedMaskNodeIndex = copyEntry.nodes.size() - 1;
            this.dragMode = MODE_PULL_HANDLE;
        }

        this.commitMaskData(clip, updated, context.getTransition(), false);

        return true;
    }


    private boolean tryRemovePinOnRightClick(ColorClip clip, ColorMaskData data, ColorMaskData.MaskEntry entry, Area area, int mx, int my, float transition)
    {
        List<ColorMaskData.BezierNode> nodes = entry.nodes;

        for (int i = 0; i < nodes.size(); i++)
        {
            int nx = (int) Math.round(area.x + nodes.get(i).x * area.w);
            int ny = (int) Math.round(area.y + nodes.get(i).y * area.h);

            if (this.isNear(mx, my, nx, ny, 8))
            {
                ColorMaskData updated = data.copy();
                ColorMaskData.MaskEntry copyEntry = this.getSelectedEntry(clip, updated);

                if (copyEntry != null && i < copyEntry.nodes.size())
                {
                    copyEntry.nodes.remove(i);
                    clip.selectedMaskNodeIndex = Math.min(i, copyEntry.nodes.size() - 1);
                    this.commitMaskData(clip, updated, transition, true);
                }

                return true;
            }
        }

        return false;
    }


    private boolean tryClickTangentHandle(ColorClip clip, ColorMaskData.MaskEntry entry, Area area, int mx, int my)
    {
        List<ColorMaskData.BezierNode> nodes = entry.nodes;

        for (int i = 0; i < nodes.size(); i++)
        {
            ColorMaskData.BezierNode node = nodes.get(i);

            if (Math.abs(node.inX) > 1.0e-4F || Math.abs(node.inY) > 1.0e-4F)
            {
                int hx = (int) Math.round(area.x + (node.x + node.inX) * area.w);
                int hy = (int) Math.round(area.y + (node.y + node.inY) * area.h);

                if (this.isNear(mx, my, hx, hy, 7))
                {
                    clip.selectedMaskNodeIndex = i;
                    this.dragMode = MODE_NODE_IN;

                    return true;
                }
            }

            if (Math.abs(node.outX) > 1.0e-4F || Math.abs(node.outY) > 1.0e-4F)
            {
                int hx = (int) Math.round(area.x + (node.x + node.outX) * area.w);
                int hy = (int) Math.round(area.y + (node.y + node.outY) * area.h);

                if (this.isNear(mx, my, hx, hy, 7))
                {
                    clip.selectedMaskNodeIndex = i;
                    this.dragMode = MODE_NODE_OUT;

                    return true;
                }
            }
        }

        return false;
    }


    private boolean tryClickExistingPin(ColorClip clip, ColorMaskData data, ColorMaskData.MaskEntry entry, Area area, int mx, int my, float transition)
    {
        List<ColorMaskData.BezierNode> nodes = entry.nodes;

        for (int i = 0; i < nodes.size(); i++)
        {
            int nx = (int) Math.round(area.x + nodes.get(i).x * area.w);
            int ny = (int) Math.round(area.y + nodes.get(i).y * area.h);

            if (this.isNear(mx, my, nx, ny, 8))
            {
                clip.selectedMaskNodeIndex = i;

                if (this.nodeDoubleClick.hit(i))
                {
                    ColorMaskData updated = data.copy();
                    ColorMaskData.MaskEntry copyEntry = this.getSelectedEntry(clip, updated);

                    if (copyEntry != null && i < copyEntry.nodes.size())
                    {
                        ColorMaskData.BezierNode node = copyEntry.nodes.get(i);

                        if (node.smooth)
                        {
                            node.makeCorner();
                        }
                        else
                        {
                            ColorMaskData.autoSmoothNode(copyEntry.nodes, i, copyEntry.closed);
                        }

                        this.commitMaskData(clip, updated, transition, true);
                    }

                    return true;
                }

                this.dragMode = MODE_NODE_POS;

                return true;
            }
        }

        return false;
    }


    private int findClosestSegment(ColorMaskData.MaskEntry entry, Area area, int mx, int my, double maxDistPx)
    {
        List<ColorMaskData.BezierNode> nodes = entry.nodes;
        int n = nodes.size();

        if (n < 2)
        {
            return -1;
        }

        int segments = entry.closed && n >= 3 ? n : n - 1;
        double best = maxDistPx;
        int bestSeg = -1;

        for (int i = 0; i < segments; i++)
        {
            ColorMaskData.BezierNode a = nodes.get(i);
            ColorMaskData.BezierNode b = nodes.get((i + 1) % n);
            int sub = 12;
            float[] prev = ColorMaskData.MaskEntry.evalCubic(a, b, 0F);

            for (int s = 1; s <= sub; s++)
            {
                float[] cur = ColorMaskData.MaskEntry.evalCubic(a, b, s / (float) sub);
                double d = pointToSegmentDist(
                    mx, my,
                    area.x + prev[0] * area.w, area.y + prev[1] * area.h,
                    area.x + cur[0] * area.w, area.y + cur[1] * area.h
                );

                if (d < best)
                {
                    best = d;
                    bestSeg = i;
                }

                prev = cur;
            }
        }

        return bestSeg;
    }


    private static double pointToSegmentDist(double px, double py, double x0, double y0, double x1, double y1)
    {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double lenSq = dx * dx + dy * dy;
        double t = lenSq < 1.0e-6D ? 0D : MathUtils.clamp(((px - x0) * dx + (py - y0) * dy) / lenSq, 0D, 1D);

        return Math.hypot(px - (x0 + dx * t), py - (y0 + dy * t));
    }


    private boolean tryClickShape(ColorClip clip, ColorMaskData.MaskEntry entry, UIContext context, Area area)
    {
        ShapeMetrics m = this.computeMetrics(entry, area);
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
        else if (entry.shape != ColorMaskShape.LINEAR && this.isNear(mx, my, m.sizeXHandleX(), m.sizeXHandleY(), 8))
        {
            this.dragMode = MODE_SIZE_X;
            this.startRatio = entry.sizeX > 1.0e-4F ? entry.sizeY / (double) entry.sizeX : 1D;
        }
        else if (entry.shape != ColorMaskShape.LINEAR && this.isNear(mx, my, m.sizeYHandleX(), m.sizeYHandleY(), 8))
        {
            this.dragMode = MODE_SIZE_Y;
            this.startRatio = entry.sizeY > 1.0e-4F ? entry.sizeX / (double) entry.sizeY : 1D;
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
        ColorMaskData data = this.readMaskData(clip, transition).copy();
        ColorMaskData.MaskEntry entry = this.getSelectedEntry(clip, data);

        if (entry == null || area.w <= 0 || area.h <= 0)
        {
            return;
        }

        if (this.dragMode >= MODE_NODE_POS)
        {
            this.applyPathDrag(clip, entry, area, mouseX, mouseY);
            this.commitMaskData(clip, data, transition, false);

            return;
        }

        if (this.dragMode == MODE_CENTER)
        {
            entry.centerX = MathUtils.clamp((mouseX - area.x) / (float) area.w, 0F, 1F);
            entry.centerY = MathUtils.clamp((mouseY - area.y) / (float) area.h, 0F, 1F);
            this.commitMaskData(clip, data, transition, false);

            return;
        }

        double px = area.x + entry.centerX * area.w;
        double py = area.y + entry.centerY * area.h;
        double dx = mouseX - px;
        double dy = mouseY - py;
        double rad = Math.toRadians(entry.rotation);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double localX = dx * cos + dy * sin;
        double localY = -dx * sin + dy * cos;

        if (this.dragMode == MODE_SIZE_X)
        {
            entry.sizeX = (float) MathUtils.clamp(Math.abs(localX) / (double) area.h, 0D, 4D);

            if (Screen.hasShiftDown())
            {
                entry.sizeY = (float) MathUtils.clamp(entry.sizeX * this.startRatio, 0D, 4D);
            }
        }
        else if (this.dragMode == MODE_SIZE_Y)
        {
            entry.sizeY = (float) MathUtils.clamp(Math.abs(localY) / (double) area.h, 0D, 4D);

            if (Screen.hasShiftDown())
            {
                entry.sizeX = (float) MathUtils.clamp(entry.sizeY * this.startRatio, 0D, 4D);
            }
        }
        else if (this.dragMode == MODE_ROTATE)
        {
            double deg = entry.shape == ColorMaskShape.LINEAR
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

            entry.rotation = (float) deg;
        }
        else if (this.dragMode == MODE_FEATHER)
        {
            double newFeather = entry.shape == ColorMaskShape.LINEAR
                ? MathUtils.clamp(localY / (double) area.h, 0D, 4D)
                : MathUtils.clamp((-localX / (double) area.h) - entry.sizeX, 0D, 4D);

            entry.feather = (float) newFeather;
        }

        this.commitMaskData(clip, data, transition, false);
    }


    private void applyPathDrag(ColorClip clip, ColorMaskData.MaskEntry entry, Area area, int mouseX, int mouseY)
    {
        if (clip.selectedMaskNodeIndex < 0 || clip.selectedMaskNodeIndex >= entry.nodes.size())
        {
            return;
        }

        ColorMaskData.BezierNode node = entry.nodes.get(clip.selectedMaskNodeIndex);
        float nx = MathUtils.clamp((mouseX - area.x) / (float) area.w, -0.5F, 1.5F);
        float ny = MathUtils.clamp((mouseY - area.y) / (float) area.h, -0.5F, 1.5F);

        if (this.dragMode == MODE_NODE_POS)
        {
            node.x = MathUtils.clamp(nx, 0F, 1F);
            node.y = MathUtils.clamp(ny, 0F, 1F);
        }
        else if (this.dragMode == MODE_PULL_HANDLE)
        {
            float ox = nx - node.x;
            float oy = ny - node.y;

            if (Math.hypot(ox * area.w, oy * area.h) > 4D)
            {
                node.outX = ox;
                node.outY = oy;
                node.inX = -ox;
                node.inY = -oy;
                node.smooth = true;
                node.smoothness = 1F;
            }
        }
        else if (this.dragMode == MODE_NODE_IN)
        {
            node.inX = nx - node.x;
            node.inY = ny - node.y;

            if (Screen.hasAltDown())
            {
                node.smooth = false;
            }
            else if (node.smooth)
            {
                node.outX = -node.inX;
                node.outY = -node.inY;
            }
        }
        else if (this.dragMode == MODE_NODE_OUT)
        {
            node.outX = nx - node.x;
            node.outY = ny - node.y;

            if (Screen.hasAltDown())
            {
                node.smooth = false;
            }
            else if (node.smooth)
            {
                node.inX = -node.outX;
                node.inY = -node.outY;
            }
        }
    }


    private ColorClip getActiveClip()
    {
        if (this.panel == null || !this.panel.cameraEditor.isVisible())
        {
            return null;
        }

        Clip clip = this.panel.cameraEditor.getClip();

        return clip instanceof ColorClip colorClip && clip.enabled.get() ? colorClip : null;
    }


    private float relativeTick(ColorClip clip, float transition)
    {
        float cursor = this.panel.cameraEditor.getKeyframeCursor(transition);

        return MathUtils.clamp(cursor - clip.tick.get(), 0F, (float) clip.duration.get());
    }


    private ColorMaskData readMaskData(ColorClip clip, float transition)
    {
        ColorMaskData data = clip.masksChannel.isEmpty()
            ? clip.masks.get()
            : clip.masksChannel.interpolate(this.relativeTick(clip, transition));

        return data == null ? new ColorMaskData() : data;
    }


    private ColorMaskData.MaskEntry getSelectedEntry(ColorClip clip, ColorMaskData data)
    {
        List<ColorMaskData.MaskEntry> list = data.getMasks();

        if (list.isEmpty())
        {
            return null;
        }

        int idx = clip.selectedMaskIndex;

        if (idx < 0 || idx >= list.size())
        {
            idx = 0;
            clip.selectedMaskIndex = 0;
        }

        return list.get(idx);
    }


    private void commitMaskData(ColorClip clip, ColorMaskData updated, float transition, boolean noMerge)
    {
        boolean autoKeyframe = clip.autoTrack.get() || BBSSettings.autoKeyframe.get();

        if (autoKeyframe)
        {
            float relTick = this.relativeTick(clip, transition);

            this.panel.cameraEditor.editMultiple(clip.masksChannel, (ch) -> ch.insert(relTick, updated));
        }
        else
        {
            this.panel.cameraEditor.editMultiple(clip.masks, (v) -> v.set(updated));
        }

        if (noMerge)
        {
            this.panel.cameraEditor.markLastUndoNoMerging();
        }
    }


    private ShapeMetrics computeMetrics(ColorMaskData.MaskEntry entry, Area area)
    {
        int px = (int) Math.round(area.x + entry.centerX * area.w);
        int py = (int) Math.round(area.y + entry.centerY * area.h);
        double rad = Math.toRadians(entry.rotation);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double rX = Math.max(14D, entry.sizeX * area.h);
        double rY = Math.max(14D, entry.sizeY * area.h);
        double fPx = entry.feather * area.h;

        int sxX = (int) Math.round(px + rX * cos);
        int sxY = (int) Math.round(py + rX * sin);
        int syX = (int) Math.round(px - rY * sin);
        int syY = (int) Math.round(py + rY * cos);

        int rotX;
        int rotY;
        int fX;
        int fY;

        if (entry.shape == ColorMaskShape.LINEAR)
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

        return new ShapeMetrics(px, py, cos, sin, sxX, sxY, syX, syY, rotX, rotY, fX, fY);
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


    private void drawCrosshair(UIContext context, int px, int py, int color)
    {
        context.batcher.outline(px - 5, py - 5, px + 6, py + 6, color);
        context.batcher.box(px - 9, py, px - 5, py + 1, color);
        context.batcher.box(px + 6, py, px + 10, py + 1, color);
        context.batcher.box(px, py - 9, px + 1, py - 5, color);
        context.batcher.box(px, py + 6, px + 1, py + 10, color);
        context.batcher.box(px - 1, py - 1, px + 2, py + 2, color);
    }


    private void renderEllipse(UIContext context, ShapeMetrics m, double rx, double ry, int color, boolean dashed)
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


    private void renderRect(UIContext context, ShapeMetrics m, double hx, double hy, int color, boolean dashed)
    {
        this.renderLocalSegment(context, m, -hx, -hy, hx, -hy, color, dashed);
        this.renderLocalSegment(context, m, hx, -hy, hx, hy, color, dashed);
        this.renderLocalSegment(context, m, hx, hy, -hx, hy, color, dashed);
        this.renderLocalSegment(context, m, -hx, hy, -hx, -hy, color, dashed);
    }


    private void renderLocalSegment(UIContext context, ShapeMetrics m, double lx0, double ly0, double lx1, double ly1, int color, boolean dashed)
    {
        double sx0 = m.px() + lx0 * m.cos() - ly0 * m.sin();
        double sy0 = m.py() + lx0 * m.sin() + ly0 * m.cos();
        double sx1 = m.px() + lx1 * m.cos() - ly1 * m.sin();
        double sy1 = m.py() + lx1 * m.sin() + ly1 * m.cos();

        this.renderScreenSegment(context, sx0, sy0, sx1, sy1, color, dashed);
    }


    private void renderScreenSegment(UIContext context, double sx0, double sy0, double sx1, double sy1, int color, boolean dashed)
    {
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


    private static record ShapeMetrics(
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
