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
import net.minecraft.client.gui.screen.Screen;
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
 * Circular hue/saturation color wheel widget supporting RGB tint colors (with optional
 * strength slider) or Lift/Gamma/Gain/Global channel offsets with an integrated
 * horizontal master luminance slider beneath the wheel disc.
 */
public class UIColorWheel extends UIElement
{
    private static final int SEGMENTS = 24;
    private static final int DEFAULT_HEIGHT = 92;
    private static final int LABEL_HEIGHT = 12;
    private static final int SLIDER_HEIGHT = 10;
    private static final int SLIDER_GAP = 3;
    private static final float OFFSET_SCALE = 1.5F;
    private static final float LUMINANCE_SCALE = 2.0F;
    private static final double MAX_INTENSITY = 2.0D;
    private static final int SLIDER_BG = 0xCC181818;
    private static final int SLIDER_BORDER = 0xFF3E3E3E;
    private static final int SLIDER_FILL = 0xFF38B868;
    private static final int SLIDER_FILL_NEG = 0xFFD06A42;

    private final IKey label;
    private final Consumer<Integer> colorCallback;
    private final Consumer<Double> intensityCallback;
    private final IOffsetConsumer offsetCallback;
    private final DoubleClick<UIColorWheel> discDoubleClick = new DoubleClick<>(true);
    private final DoubleClick<UIColorWheel> sliderDoubleClick = new DoubleClick<>(true);
    private final Color tempColor = new Color();

    private float hue;
    private float saturation;
    private float luminance;
    private double intensity = 1D;
    private boolean draggingDisc;
    private boolean draggingSlider;
    private int dragStartX;
    private float dragStartLuminance;
    private double dragStartIntensity;


    public UIColorWheel(Consumer<Integer> colorCallback)
    {
        this(IKey.EMPTY, colorCallback, null, null);
    }


    public UIColorWheel(IKey label, Consumer<Integer> colorCallback)
    {
        this(label, colorCallback, null, null);
    }


    public UIColorWheel(IKey label, Consumer<Integer> colorCallback, Consumer<Double> intensityCallback)
    {
        this(label, colorCallback, intensityCallback, null);
    }


    public UIColorWheel(IKey label, IOffsetConsumer offsetCallback)
    {
        this(label, null, null, offsetCallback);
    }


    private UIColorWheel(IKey label, Consumer<Integer> colorCallback, Consumer<Double> intensityCallback, IOffsetConsumer offsetCallback)
    {
        super();

        this.label = label == null ? IKey.EMPTY : label;
        this.colorCallback = colorCallback;
        this.intensityCallback = intensityCallback;
        this.offsetCallback = offsetCallback;

        this.h(DEFAULT_HEIGHT);
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset"), this::reset);

            if (this.hasIntensitySlider())
            {
                menu.action(Icons.REFRESH, IKey.raw("Reset Intensity"), this::resetIntensity);
            }
        });
    }


    public void reset()
    {
        this.hue = 0F;
        this.saturation = 0F;
        this.luminance = 0F;
        this.intensity = 1D;
        this.draggingDisc = false;
        this.draggingSlider = false;
        this.notifyChanged();

        if (this.intensityCallback != null)
        {
            this.intensityCallback.accept(this.intensity);
        }
    }


    public void resetDisc()
    {
        this.hue = 0F;
        this.saturation = 0F;
        this.draggingDisc = false;
        this.notifyChanged();
    }


    public void resetIntensity()
    {
        this.draggingSlider = false;

        if (this.offsetCallback != null)
        {
            this.luminance = 0F;
            this.notifyChanged();
        }
        else if (this.intensityCallback != null)
        {
            this.intensity = 1D;
            this.intensityCallback.accept(this.intensity);
        }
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


    public void setIntensity(double value)
    {
        this.intensity = MathUtils.clamp(value, 0D, 4D);
    }


    public void setOffset(double r, double g, double b)
    {
        double mean = (r + g + b) / 3D;
        double cr = r - mean;
        double cg = g - mean;
        double cb = b - mean;
        float min = (float) Math.min(cr, Math.min(cg, cb));
        float max = (float) Math.max(cr, Math.max(cg, cb));
        float delta = max - min;

        this.luminance = MathUtils.clamp((float) (mean / LUMINANCE_SCALE), -1F, 1F);

        if (delta < 1.0e-5F)
        {
            this.hue = 0F;
            this.saturation = 0F;

            return;
        }

        Colors.RGBtoHSV(this.tempColor, (float) (cr - min), (float) (cg - min), (float) (cb - min));
        this.hue = this.tempColor.r;
        this.saturation = MathUtils.clamp(delta / OFFSET_SCALE, 0F, 1F);
    }


    @Override
    public boolean isUserEditing()
    {
        return this.draggingDisc || this.draggingSlider || super.isUserEditing();
    }


    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.hasIntensitySlider() && this.isInsideSlider(context))
        {
            if (this.sliderDoubleClick.hit(this))
            {
                this.resetIntensity();

                return true;
            }

            this.draggingSlider = true;
            this.dragStartX = context.mouseX;
            this.dragStartLuminance = this.luminance;
            this.dragStartIntensity = this.intensity;
            this.updateSliderFromMouse(context.mouseX);

            return true;
        }

        if (context.mouseButton == 0 && this.isInsideWheel(context))
        {
            if (this.discDoubleClick.hit(this))
            {
                this.resetDisc();

                return true;
            }

            this.draggingDisc = true;
            this.updateFromMouse(context.mouseX, context.mouseY);

            return true;
        }

        return super.subMouseClicked(context);
    }


    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.draggingDisc = false;
        this.draggingSlider = false;

        return super.subMouseReleased(context);
    }


    @Override
    public void render(UIContext context)
    {
        if (this.draggingDisc)
        {
            this.updateFromMouse(context.mouseX, context.mouseY);
        }

        if (this.draggingSlider)
        {
            this.updateSliderFromMouse(context.mouseX);
        }

        float radius = this.wheelRadius();
        float cx = this.wheelCenterX();
        float cy = this.wheelCenterY();

        this.renderWheelDisc(context, cx, cy, radius);
        this.renderMarkers(context, cx, cy, radius);

        if (this.hasIntensitySlider())
        {
            this.renderIntensitySlider(context);
        }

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


    private void renderIntensitySlider(UIContext context)
    {
        float x1 = this.sliderX1();
        float x2 = this.sliderX2();
        float y1 = this.sliderY1();
        float y2 = y1 + SLIDER_HEIGHT;
        float w = Math.max(8F, x2 - x1);
        float midX = x1 + w * 0.5F;

        context.batcher.box(x1, y1, x2, y2, SLIDER_BG);
        context.batcher.outline(x1, y1, x2, y2, SLIDER_BORDER);

        float norm;

        if (this.offsetCallback != null)
        {
            norm = (this.luminance + 1F) * 0.5F;
            float thumbX = x1 + MathUtils.clamp(norm, 0F, 1F) * w;
            float fillLeft = Math.min(midX, thumbX);
            float fillRight = Math.max(midX, thumbX);
            int fillColor = this.luminance >= 0F ? SLIDER_FILL : SLIDER_FILL_NEG;

            if (fillRight - fillLeft > 0.5F)
            {
                context.batcher.box(fillLeft, y1 + 1F, fillRight, y2 - 1F, fillColor);
            }

            context.batcher.box(midX, y1 + 1F, midX + 1F, y2 - 1F, 0x88FFFFFF);
            context.batcher.box(thumbX - 1.5F, y1 + 1F, thumbX + 1.5F, y2 - 1F, Colors.WHITE);
        }
        else
        {
            norm = (float) MathUtils.clamp(this.intensity / MAX_INTENSITY, 0D, 1D);
            float thumbX = x1 + norm * w;

            if (thumbX > x1 + 1F)
            {
                context.batcher.box(x1 + 1F, y1 + 1F, thumbX, y2 - 1F, SLIDER_FILL);
            }

            context.batcher.box(midX, y1 + 1F, midX + 1F, y2 - 1F, 0x66FFFFFF);
            context.batcher.box(thumbX - 1.5F, y1 + 1F, thumbX + 1.5F, y2 - 1F, Colors.WHITE);
        }

        if (this.draggingSlider || this.isInsideSlider(context))
        {
            String valueText = this.offsetCallback != null
                ? String.format("%+.2f", this.luminance * LUMINANCE_SCALE)
                : String.format("%.2fx", this.intensity);
            FontRenderer font = context.batcher.getFont();
            int tw = font.getWidth(valueText);

            context.batcher.textShadow(valueText, midX - tw * 0.5F, y1 + 1F, Colors.WHITE);
        }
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


    private boolean hasIntensitySlider()
    {
        return this.offsetCallback != null || this.intensityCallback != null;
    }


    private boolean isInsideWheel(UIContext context)
    {
        float dx = context.mouseX - this.wheelCenterX();
        float dy = context.mouseY - this.wheelCenterY();
        float r = this.wheelRadius() + 2F;

        return dx * dx + dy * dy <= r * r;
    }


    private boolean isInsideSlider(UIContext context)
    {
        float x1 = this.sliderX1() - 2F;
        float x2 = this.sliderX2() + 2F;
        float y1 = this.sliderY1() - 2F;
        float y2 = y1 + SLIDER_HEIGHT + 4F;

        return context.mouseX >= x1 && context.mouseX <= x2 && context.mouseY >= y1 && context.mouseY <= y2;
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


    private void updateSliderFromMouse(int mouseX)
    {
        float x1 = this.sliderX1();
        float w = Math.max(8F, this.sliderX2() - x1);
        boolean fine = Screen.hasShiftDown();

        if (this.offsetCallback != null)
        {
            float next;

            if (fine)
            {
                float delta = ((mouseX - this.dragStartX) / w) * 0.5F;

                next = MathUtils.clamp(this.dragStartLuminance + delta, -1F, 1F);
            }
            else
            {
                float norm = MathUtils.clamp((mouseX - x1) / w, 0F, 1F);

                next = norm * 2F - 1F;
            }

            if (Math.abs(next - this.luminance) <= 1.0e-4F)
            {
                return;
            }

            this.luminance = next;
            this.notifyChanged();
        }
        else if (this.intensityCallback != null)
        {
            double next;

            if (fine)
            {
                double delta = ((mouseX - this.dragStartX) / (double) w) * 0.5D;

                next = MathUtils.clamp(this.dragStartIntensity + delta, 0D, MAX_INTENSITY);
            }
            else
            {
                double norm = MathUtils.clamp((mouseX - x1) / (double) w, 0D, 1D);

                next = norm * MAX_INTENSITY;
            }

            if (Math.abs(next - this.intensity) <= 1.0e-4D)
            {
                return;
            }

            this.intensity = next;
            this.intensityCallback.accept(this.intensity);
        }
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
            double lum = this.luminance * LUMINANCE_SCALE;
            double dr = (this.tempColor.r - mean) * OFFSET_SCALE + lum;
            double dg = (this.tempColor.g - mean) * OFFSET_SCALE + lum;
            double db = (this.tempColor.b - mean) * OFFSET_SCALE + lum;

            this.offsetCallback.accept(dr, dg, db);
        }
    }


    private int labelReserve()
    {
        return this.label == IKey.EMPTY ? 0 : LABEL_HEIGHT;
    }


    private int sliderReserve()
    {
        return this.hasIntensitySlider() ? SLIDER_HEIGHT + SLIDER_GAP : 0;
    }


    private float sliderX1()
    {
        float halfW = Math.min(this.area.w * 0.5F - 3F, Math.max(22F, this.wheelRadius() + 4F));

        return this.wheelCenterX() - halfW;
    }


    private float sliderX2()
    {
        float halfW = Math.min(this.area.w * 0.5F - 3F, Math.max(22F, this.wheelRadius() + 4F));

        return this.wheelCenterX() + halfW;
    }


    private float sliderY1()
    {
        return this.area.ey() - this.labelReserve() - SLIDER_HEIGHT - 1F;
    }


    private float wheelRadius()
    {
        float availH = Math.max(16F, this.area.h - this.labelReserve() - this.sliderReserve());

        return Math.max(8F, Math.min(this.area.w, availH) * 0.5F - 4F);
    }


    private float wheelCenterX()
    {
        return this.area.mx();
    }


    private float wheelCenterY()
    {
        return this.area.y + (this.area.h - this.labelReserve() - this.sliderReserve()) * 0.5F;
    }


    public static interface IOffsetConsumer
    {
        public void accept(double r, double g, double b);
    }
}
