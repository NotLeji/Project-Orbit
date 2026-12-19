package mchorse.bbs_mod.ui.framework.elements.input.color;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.DoubleClick;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;

import java.util.function.Consumer;

/**
 * Circular hue/saturation color wheel widget supporting RGB tint colors or zero-mean
 * Lift/Gamma/Gain channel offsets, with double-click reset to neutral center.
 */
public class UIColorWheel extends UIElement
{
    private static final int SEGMENTS = 24;
    private static final int DEFAULT_HEIGHT = 76;
    private static final int LABEL_HEIGHT = 12;
    private static final float OFFSET_SCALE = 1.5F;

    private final IKey label;
    private final Consumer<Integer> colorCallback;
    private final IOffsetConsumer offsetCallback;
    private final DoubleClick<UIColorWheel> doubleClick = new DoubleClick<>(true);
    private Runnable onRelease;
    private final Color tempColor = new Color();

    private float hue;
    private float saturation;
    private boolean dragging;


    public UIColorWheel(Consumer<Integer> colorCallback)
    {
        this(IKey.EMPTY, colorCallback);
    }


    public UIColorWheel(IKey label, Consumer<Integer> colorCallback)
    {
        this(label, colorCallback, null);
    }


    public UIColorWheel(IKey label, IOffsetConsumer offsetCallback)
    {
        this(label, null, offsetCallback);
    }


    private UIColorWheel(IKey label, Consumer<Integer> colorCallback, IOffsetConsumer offsetCallback)
    {
        super();

        this.label = label == null ? IKey.EMPTY : label;
        this.colorCallback = colorCallback;
        this.offsetCallback = offsetCallback;

        this.h(DEFAULT_HEIGHT);
        this.context((menu) -> menu.action(Icons.REFRESH, IKey.raw("Reset"), this::reset));
    }


    public void reset()
    {
        this.hue = 0F;
        this.saturation = 0F;
        this.dragging = false;
        this.notifyChanged();
    }


    public void setColor(int rgb)
    {
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;

        Colors.RGBtoHSV(this.tempColor, r, g, b);
        this.hue = this.tempColor.r;
        this.saturation = this.tempColor.g;
    }


    public void setOffset(double r, double g, double b)
    {
        float min = (float) Math.min(r, Math.min(g, b));
        float max = (float) Math.max(r, Math.max(g, b));
        float delta = max - min;

        if (delta < 1.0e-5F)
        {
            this.hue = 0F;
            this.saturation = 0F;

            return;
        }

        Colors.RGBtoHSV(this.tempColor, (float) (r - min), (float) (g - min), (float) (b - min));
        this.hue = this.tempColor.r;
        this.saturation = MathUtils.clamp(delta / OFFSET_SCALE, 0F, 1F);
    }


    @Override
    public boolean isUserEditing()
    {
        return this.dragging || super.isUserEditing();
    }


    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.isInsideWheel(context))
        {
            if (this.doubleClick.hit(this))
            {
                this.reset();

                return true;
            }

            this.dragging = true;
            this.updateFromMouse(context.mouseX, context.mouseY);

            return true;
        }

        return super.subMouseClicked(context);
    }


    public UIColorWheel onRelease(Runnable onRelease)
    {
        this.onRelease = onRelease;

        return this;
    }


    @Override
    public boolean subMouseReleased(UIContext context)
    {
        boolean wasDragging = this.dragging;

        this.dragging = false;

        if (wasDragging && this.onRelease != null)
        {
            this.onRelease.run();
        }

        return super.subMouseReleased(context);
    }


    @Override
    public void render(UIContext context)
    {
        if (this.dragging)
        {
            this.updateFromMouse(context.mouseX, context.mouseY);
        }

        float radius = this.wheelRadius();
        float cx = this.wheelCenterX();
        float cy = this.wheelCenterY();

        this.renderWheelDisc(context, cx, cy, radius);
        this.renderMarkers(context, cx, cy, radius);
        this.renderLabel(context, cx);

        super.render(context);
    }


    private void renderWheelDisc(UIContext context, float cx, float cy, float radius)
    {
        context.batcher.flush();

        Matrix4f matrix = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        for (int i = 0; i < SEGMENTS; i++)
        {
            float h0 = i / (float) SEGMENTS;
            float h1 = (i + 1) / (float) SEGMENTS;
            double a0 = h0 * Math.PI * 2D;
            double a1 = h1 * Math.PI * 2D;
            int c0 = Colors.HSVtoRGB(this.tempColor, h0, 1F, 1F).getARGBColor();
            int c1 = Colors.HSVtoRGB(this.tempColor, h1, 1F, 1F).getARGBColor();
            float x0 = cx + (float) Math.cos(a0) * radius;
            float y0 = cy + (float) Math.sin(a0) * radius;
            float x1 = cx + (float) Math.cos(a1) * radius;
            float y1 = cy + (float) Math.sin(a1) * radius;

            builder.vertex(matrix, cx, cy, 0F).color(Colors.WHITE);
            builder.vertex(matrix, x1, y1, 0F).color(c1);
            builder.vertex(matrix, x0, y0, 0F).color(c0);
        }

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BBSProfiler.count(BBSProfiler.Section.UI_DRAW_CALLS);

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    private void renderMarkers(UIContext context, float cx, float cy, float radius)
    {
        context.batcher.box(cx - 2F, cy, cx + 3F, cy + 1F, Colors.A50);
        context.batcher.box(cx, cy - 2F, cx + 1F, cy + 3F, Colors.A50);

        double angle = this.hue * Math.PI * 2D;
        float tx = cx + (float) Math.cos(angle) * this.saturation * radius;
        float ty = cy + (float) Math.sin(angle) * this.saturation * radius;

        context.batcher.box(tx - 3F, ty - 3F, tx + 3F, ty + 3F, Colors.A100);
        context.batcher.box(tx - 2F, ty - 2F, tx + 2F, ty + 2F, Colors.WHITE);
    }


    private void renderLabel(UIContext context, float cx)
    {
        if (this.label == IKey.EMPTY)
        {
            return;
        }

        String text = this.label.get();

        if (text.isEmpty())
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        String clipped = font.limitToWidth(text, Math.max(8, this.area.w));
        int textW = font.getWidth(clipped);

        context.batcher.textShadow(clipped, cx - textW * 0.5F, this.area.ey() - 10F, Colors.WHITE);
    }


    private boolean isInsideWheel(UIContext context)
    {
        float dx = context.mouseX - this.wheelCenterX();
        float dy = context.mouseY - this.wheelCenterY();
        float r = this.wheelRadius() + 2F;

        return dx * dx + dy * dy <= r * r;
    }


    private void updateFromMouse(int mouseX, int mouseY)
    {
        float radius = this.wheelRadius();
        float dx = (mouseX - this.wheelCenterX()) / radius;
        float dy = (mouseY - this.wheelCenterY()) / radius;
        double angle = Math.atan2(dy, dx) / (Math.PI * 2D);
        float newSat = MathUtils.clamp((float) Math.hypot(dx, dy), 0F, 1F);
        float newHue = (float) ((angle % 1D + 1D) % 1D);

        if (Math.abs(newSat - this.saturation) <= 1.0e-5F && Math.abs(newHue - this.hue) <= 1.0e-5F)
        {
            return;
        }

        this.saturation = newSat;
        this.hue = newHue;
        this.notifyChanged();
    }


    private void notifyChanged()
    {
        Colors.HSVtoRGB(this.tempColor, this.hue, this.saturation, 1F);

        if (this.colorCallback != null)
        {
            this.colorCallback.accept(this.tempColor.getRGBColor());
        }

        if (this.offsetCallback != null)
        {
            float mean = (this.tempColor.r + this.tempColor.g + this.tempColor.b) / 3F;
            double dr = (this.tempColor.r - mean) * OFFSET_SCALE;
            double dg = (this.tempColor.g - mean) * OFFSET_SCALE;
            double db = (this.tempColor.b - mean) * OFFSET_SCALE;

            this.offsetCallback.accept(dr, dg, db);
        }
    }


    private int labelReserve()
    {
        return this.label == IKey.EMPTY ? 0 : LABEL_HEIGHT;
    }


    private float wheelRadius()
    {
        float availH = Math.max(16F, this.area.h - this.labelReserve());

        return Math.max(8F, Math.min(this.area.w, availH) * 0.5F - 4F);
    }


    private float wheelCenterX()
    {
        return this.area.mx();
    }


    private float wheelCenterY()
    {
        return this.area.y + (this.area.h - this.labelReserve()) * 0.5F;
    }


    public static interface IOffsetConsumer
    {
        public void accept(double r, double g, double b);
    }
}
