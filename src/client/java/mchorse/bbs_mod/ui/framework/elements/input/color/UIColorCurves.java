package mchorse.bbs_mod.ui.framework.elements.input.color;

import mchorse.bbs_mod.camera.clips.screen.ColorCurveData;
import mchorse.bbs_mod.graphics.line.LineBuilder;
import mchorse.bbs_mod.graphics.line.SolidColorLineRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.DoubleClick;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Interactive Premiere/CapCut-style tone curve editor supporting Luma, Red, Green, and Blue splines.
 */
public class UIColorCurves extends UIElement
{
    private static final int DEFAULT_HEIGHT = 156;
    private static final int HEADER_HEIGHT = 20;
    private static final int PADDING = 5;
    private static final int RESET_WIDTH = 20;
    private static final int MAX_POINTS = 16;
    private static final int CURVE_SEGMENTS = 64;
    private static final float HIT_RADIUS = 7F;
    private static final float MIN_X_GAP = 0.01F;

    private static final String[] CHANNEL_LABELS = {"Luma", "R", "G", "B"};
    private static final int[] CHANNEL_COLORS = {0xFFFFFFFF, 0xFFFF4D4D, 0xFF4DFF6A, 0xFF4D94FF};
    private static final float[] TAB_RATIOS = {0F, 0.34F, 0.56F, 0.78F, 1F};

    private final Consumer<ColorCurveData> callback;
    private final Runnable releaseCallback;
    private final DoubleClick<Integer> pointDoubleClick = new DoubleClick<>(false);

    private ColorCurveData curves = new ColorCurveData();
    private int activeChannel = ColorCurveData.LUMA;
    private int dragIndex = -1;
    private boolean dragging;


    public UIColorCurves(Consumer<ColorCurveData> callback)
    {
        this(callback, null);
    }


    public UIColorCurves(Consumer<ColorCurveData> callback, Runnable releaseCallback)
    {
        super();

        this.callback = callback;
        this.releaseCallback = releaseCallback;

        this.h(DEFAULT_HEIGHT);
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset " + CHANNEL_LABELS[this.activeChannel]), this::resetActiveChannel);
            menu.action(Icons.REFRESH, IKey.raw("Reset All Curves"), this::resetAllChannels);
        });
    }


    public void setCurves(ColorCurveData data)
    {
        this.curves = data == null ? new ColorCurveData() : data.copy();
    }


    public ColorCurveData getCurves()
    {
        return this.curves;
    }


    public int getActiveChannel()
    {
        return this.activeChannel;
    }


    public void resetActiveChannel()
    {
        this.curves.resetChannel(this.activeChannel);
        this.dragging = false;
        this.dragIndex = -1;
        this.notifyChanged();
        this.notifyReleased();
    }


    public void resetAllChannels()
    {
        this.curves.reset();
        this.dragging = false;
        this.dragIndex = -1;
        this.notifyChanged();
        this.notifyReleased();
    }


    @Override
    public boolean isUserEditing()
    {
        return this.dragging || super.isUserEditing();
    }


    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton != 0 || !this.area.isInside(context))
        {
            return super.subMouseClicked(context);
        }

        if (this.handleHeaderClick(context))
        {
            return true;
        }

        if (this.handleGraphClick(context))
        {
            return true;
        }

        return super.subMouseClicked(context);
    }


    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.dragging)
        {
            this.dragging = false;
            this.dragIndex = -1;
            this.notifyReleased();
        }

        return super.subMouseReleased(context);
    }


    @Override
    public void render(UIContext context)
    {
        if (this.dragging)
        {
            this.updateDrag(context.mouseX, context.mouseY);
        }

        this.renderHeader(context);
        this.renderGraph(context);

        super.render(context);
    }


    private boolean handleHeaderClick(UIContext context)
    {
        if (context.mouseY < this.area.y || context.mouseY >= this.area.y + HEADER_HEIGHT)
        {
            return false;
        }

        int resetX = this.area.ex() - RESET_WIDTH;

        if (context.mouseX >= resetX)
        {
            this.resetActiveChannel();

            return true;
        }

        float tabsW = Math.max(1F, resetX - this.area.x - 2F);

        for (int i = 0; i < ColorCurveData.CHANNEL_COUNT; i++)
        {
            float x0 = this.area.x + tabsW * TAB_RATIOS[i];
            float x1 = this.area.x + tabsW * TAB_RATIOS[i + 1];

            if (context.mouseX >= x0 && context.mouseX < x1)
            {
                this.activeChannel = i;
                this.dragging = false;
                this.dragIndex = -1;

                return true;
            }
        }

        return false;
    }


    private boolean handleGraphClick(UIContext context)
    {
        float gx = this.graphX();
        float gy = this.graphY();
        float gw = this.graphW();
        float gh = this.graphH();

        if (context.mouseX < gx - HIT_RADIUS || context.mouseX > gx + gw + HIT_RADIUS
            || context.mouseY < gy - HIT_RADIUS || context.mouseY > gy + gh + HIT_RADIUS)
        {
            return false;
        }

        List<ColorCurveData.Point> pts = this.curves.getPoints(this.activeChannel);
        int hit = this.findNearestPoint(pts, context.mouseX, context.mouseY, gx, gy, gw, gh);

        if (hit >= 0)
        {
            if (this.pointDoubleClick.hit(hit))
            {
                this.handlePointDoubleClick(pts, hit);

                return true;
            }

            this.dragIndex = hit;
            this.dragging = true;

            return true;
        }

        if (pts.size() >= MAX_POINTS)
        {
            return false;
        }

        return this.insertPointAtMouse(pts, context.mouseX, context.mouseY, gx, gy, gw, gh);
    }


    private void handlePointDoubleClick(List<ColorCurveData.Point> pts, int hit)
    {
        if (hit == 0)
        {
            pts.get(0).y = 0F;
        }
        else if (hit == pts.size() - 1)
        {
            pts.get(pts.size() - 1).y = 1F;
        }
        else
        {
            pts.remove(hit);
        }

        this.dragging = false;
        this.dragIndex = -1;
        this.notifyChanged();
        this.notifyReleased();
    }


    private boolean insertPointAtMouse(List<ColorCurveData.Point> pts, int mouseX, int mouseY, float gx, float gy, float gw, float gh)
    {
        float nx = MathUtils.clamp((mouseX - gx) / gw, MIN_X_GAP, 1F - MIN_X_GAP);
        float ny = MathUtils.clamp(1F - (mouseY - gy) / gh, 0F, 1F);
        int insertIndex = 1;

        while (insertIndex < pts.size() - 1 && pts.get(insertIndex).x < nx)
        {
            insertIndex += 1;
        }

        float minX = pts.get(insertIndex - 1).x + MIN_X_GAP;
        float maxX = pts.get(insertIndex).x - MIN_X_GAP;

        if (minX > maxX)
        {
            return false;
        }

        pts.add(insertIndex, new ColorCurveData.Point(MathUtils.clamp(nx, minX, maxX), ny));
        this.dragIndex = insertIndex;
        this.dragging = true;
        this.notifyChanged();

        return true;
    }


    private void updateDrag(int mouseX, int mouseY)
    {
        List<ColorCurveData.Point> pts = this.curves.getPoints(this.activeChannel);

        if (this.dragIndex < 0 || this.dragIndex >= pts.size())
        {
            return;
        }

        float gx = this.graphX();
        float gy = this.graphY();
        float gw = this.graphW();
        float gh = this.graphH();
        ColorCurveData.Point point = pts.get(this.dragIndex);
        float ny = MathUtils.clamp(1F - (mouseY - gy) / gh, 0F, 1F);
        float nx;

        if (this.dragIndex == 0)
        {
            nx = 0F;
        }
        else if (this.dragIndex == pts.size() - 1)
        {
            nx = 1F;
        }
        else
        {
            float minX = pts.get(this.dragIndex - 1).x + MIN_X_GAP;
            float maxX = pts.get(this.dragIndex + 1).x - MIN_X_GAP;

            nx = MathUtils.clamp((mouseX - gx) / gw, minX, maxX);
        }

        if (Math.abs(point.x - nx) <= 1.0e-4F && Math.abs(point.y - ny) <= 1.0e-4F)
        {
            return;
        }

        point.x = nx;
        point.y = ny;
        this.notifyChanged();
    }


    private void renderHeader(UIContext context)
    {
        int x = this.area.x;
        int y = this.area.y;
        int resetX = this.area.ex() - RESET_WIDTH;
        float tabsW = Math.max(1F, resetX - x - 2F);
        FontRenderer font = context.batcher.getFont();

        for (int i = 0; i < ColorCurveData.CHANNEL_COUNT; i++)
        {
            float x0 = x + tabsW * TAB_RATIOS[i];
            float x1 = x + tabsW * TAB_RATIOS[i + 1];
            boolean selected = i == this.activeChannel;
            boolean hovered = context.mouseX >= x0 && context.mouseX < x1 && context.mouseY >= y && context.mouseY < y + HEADER_HEIGHT;

            if (selected)
            {
                context.batcher.box(x0, y + 1, x1 - 1F, y + HEADER_HEIGHT - 1, 0xFF282830);
                context.batcher.box(x0, y + HEADER_HEIGHT - 2, x1 - 1F, y + HEADER_HEIGHT, CHANNEL_COLORS[i]);
            }
            else if (hovered)
            {
                context.batcher.box(x0, y + 1, x1 - 1F, y + HEADER_HEIGHT - 1, 0xFF1E1E24);
            }

            String label = CHANNEL_LABELS[i];
            int textW = font.getWidth(label);
            float contentW = 5F + 3F + textW;
            float startX = x0 + ((x1 - 1F - x0) - contentW) * 0.5F;
            float dotY = y + HEADER_HEIGHT * 0.5F - 2.5F;
            float textY = y + (HEADER_HEIGHT - font.getHeight()) * 0.5F;

            context.batcher.box(startX, dotY, startX + 5F, dotY + 5F, CHANNEL_COLORS[i]);
            context.batcher.textShadow(label, startX + 8F, textY, selected ? Colors.WHITE : Colors.LIGHTEST_GRAY);
        }

        boolean resetHover = context.mouseX >= resetX && context.mouseX < this.area.ex() && context.mouseY >= y && context.mouseY < y + HEADER_HEIGHT;

        if (resetHover)
        {
            context.batcher.box(resetX, y + 1, this.area.ex(), y + HEADER_HEIGHT - 1, 0xFF282830);
        }

        context.batcher.icon(Icons.REFRESH, resetHover ? Colors.WHITE : Colors.GRAY, resetX + 2F, y + 2F);
    }


    private void renderGraph(UIContext context)
    {
        float gx = this.graphX();
        float gy = this.graphY();
        float gw = this.graphW();
        float gh = this.graphH();

        context.batcher.box(gx, gy, gx + gw, gy + gh, 0xFF141417);

        for (int i = 1; i < 4; i++)
        {
            float vx = gx + gw * (i / 4F);
            float hy = gy + gh * (i / 4F);

            context.batcher.box(vx, gy, vx + 1F, gy + gh, 0xFF222228);
            context.batcher.box(gx, hy, gx + gw, hy + 1F, 0xFF222228);
        }

        context.batcher.outline(gx, gy, gx + gw, gy + gh, 0xFF2E2E35);
        context.batcher.flush();

        this.renderCurvesGeometry(context, gx, gy, gw, gh);
        this.renderControlPoints(context, gx, gy, gw, gh);
    }


    private void renderCurvesGeometry(UIContext context, float gx, float gy, float gw, float gh)
    {
        LineBuilder<Object> diag = new LineBuilder<>(0.5F);

        diag.add(gx, gy + gh);
        diag.add(gx + gw, gy);
        diag.render(context.batcher, SolidColorLineRenderer.get(0.32F, 0.32F, 0.38F, 0.85F));

        for (int c = 0; c < ColorCurveData.CHANNEL_COUNT; c++)
        {
            if (c != this.activeChannel && !this.curves.isChannelIdentity(c))
            {
                this.renderChannelSpline(context, c, gx, gy, gw, gh, 0.65F, 0.45F);
            }
        }

        this.renderChannelSpline(context, this.activeChannel, gx, gy, gw, gh, 0.95F, 1F);
    }


    private void renderChannelSpline(UIContext context, int channel, float gx, float gy, float gw, float gh, float thickness, float alpha)
    {
        LineBuilder<Object> line = new LineBuilder<>(thickness);
        int argb = CHANNEL_COLORS[channel];
        float r = ((argb >> 16) & 0xFF) / 255F;
        float g = ((argb >> 8) & 0xFF) / 255F;
        float b = (argb & 0xFF) / 255F;

        for (int s = 0; s <= CURVE_SEGMENTS; s++)
        {
            float u = s / (float) CURVE_SEGMENTS;
            float px = gx + u * gw;
            float py = gy + (1F - this.curves.evaluate(channel, u)) * gh;

            line.add(px, py);
        }

        line.render(context.batcher, SolidColorLineRenderer.get(r, g, b, alpha));
    }


    private void renderControlPoints(UIContext context, float gx, float gy, float gw, float gh)
    {
        List<ColorCurveData.Point> pts = this.curves.getPoints(this.activeChannel);
        int hovered = this.dragging ? -1 : this.findNearestPoint(pts, context.mouseX, context.mouseY, gx, gy, gw, gh);
        int activeColor = CHANNEL_COLORS[this.activeChannel];

        for (int i = 0; i < pts.size(); i++)
        {
            ColorCurveData.Point point = pts.get(i);
            float px = gx + point.x * gw;
            float py = gy + (1F - point.y) * gh;
            boolean focus = i == this.dragIndex || i == hovered;

            if (focus)
            {
                context.batcher.box(px - 4F, py - 4F, px + 4F, py + 4F, Colors.WHITE);
                context.batcher.box(px - 2F, py - 2F, px + 2F, py + 2F, activeColor);
            }
            else
            {
                context.batcher.box(px - 3F, py - 3F, px + 3F, py + 3F, activeColor);
                context.batcher.box(px - 1.5F, py - 1.5F, px + 1.5F, py + 1.5F, 0xFF141417);
            }
        }
    }


    private int findNearestPoint(List<ColorCurveData.Point> pts, int mouseX, int mouseY, float gx, float gy, float gw, float gh)
    {
        int best = -1;
        float bestDistSq = HIT_RADIUS * HIT_RADIUS;

        for (int i = 0; i < pts.size(); i++)
        {
            ColorCurveData.Point point = pts.get(i);
            float dx = mouseX - (gx + point.x * gw);
            float dy = mouseY - (gy + (1F - point.y) * gh);
            float distSq = dx * dx + dy * dy;

            if (distSq <= bestDistSq)
            {
                bestDistSq = distSq;
                best = i;
            }
        }

        return best;
    }


    private void notifyChanged()
    {
        if (this.callback != null)
        {
            this.callback.accept(this.curves.copy());
        }
    }


    private void notifyReleased()
    {
        if (this.releaseCallback != null)
        {
            this.releaseCallback.run();
        }
    }


    private float graphX()
    {
        return this.area.x + PADDING;
    }


    private float graphY()
    {
        return this.area.y + HEADER_HEIGHT + PADDING;
    }


    private float graphW()
    {
        return Math.max(32F, this.area.w - PADDING * 2F);
    }


    private float graphH()
    {
        return Math.max(32F, this.area.h - HEADER_HEIGHT - PADDING * 2F);
    }
}
