package mchorse.bbs_mod.forms.renderers;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.FxForm;
import mchorse.bbs_mod.forms.forms.FxParams;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

/**
 * 3D procedural renderer for {@link FxForm}.
 * Ported from BBS FX Toolkit (MIT License, Copyright 2026 ZCode).
 */
public class FxFormRenderer extends FormRenderer<FxForm> implements ITickable
{
    private static final float TWO_PI = (float) (Math.PI * 2D);

    private long ticks;


    private static Color blend(Color primary, Color secondary, float mixT, float alpha)
    {
        float t = Math.max(0F, Math.min(1F, mixT));
        float r = primary.r + (secondary.r - primary.r) * t;
        float g = primary.g + (secondary.g - primary.g) * t;
        float b = primary.b + (secondary.b - primary.b) * t;
        float a = Math.max(0F, Math.min(1F, (primary.a + (secondary.a - primary.a) * t) * alpha));

        return new Color(r, g, b, a);
    }


    private static float hash(int a, int b)
    {
        int n = a * 374761393 + b * 668265263;

        n = (n ^ (n >> 13)) * 1274126177;

        return ((n ^ (n >> 16)) & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }


    public FxFormRenderer(FxForm form)
    {
        super(form);
    }


    @Override
    public void tick(IEntity entity)
    {
        this.ticks++;
    }


    private float computeTime(FormRenderingContext context)
    {
        return (this.ticks + context.getTransition()) / 20F;
    }


    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int cx = (x1 + x2) / 2;
        int cy = (y1 + y2) / 2;
        int radius = Math.max(4, Math.min(x2 - x1, y2 - y1) / 3);
        int primaryColor = this.form.primary.get().getARGBColor();
        int secondaryColor = this.form.secondary.get().getARGBColor();

        context.batcher.box(cx - radius, cy - radius, cx + radius, cy + radius, Colors.setA(secondaryColor, 0.35F));
        context.batcher.outline(cx - radius, cy - radius, cx + radius, cy + radius, primaryColor, 2);
        context.batcher.box(cx - radius / 2, cy - radius / 2, cx + radius / 2, cy + radius / 2, primaryColor);
    }


    @Override
    protected void render3D(FormRenderingContext context)
    {
        super.render3D(context);

        if (BBSRendering.isIrisShadowPass() || context.type == FormRenderType.ITEM_INVENTORY)
        {
            return;
        }

        if (context.isPicking())
        {
            return;
        }

        this.draw(context);
    }


    private void draw(FormRenderingContext context)
    {
        MatrixStack stack = context.stack;
        float time = this.computeTime(context);
        boolean loop = this.form.loop.get();
        float speed = this.form.speed.get();
        float p = loop ? (time * speed) % 1F : Math.max(0F, Math.min(1F, this.form.progress.get()));
        float size = this.form.size.get();
        float intensity = this.form.intensity.get();

        if (size <= 0.001F || intensity <= 0.001F)
        {
            return;
        }

        float lifeAlpha = FxParams.life(p, loop, this.form.fade.get());
        float flick = FxParams.flicker(this.form.flicker.get(), time * 20F, 1.37F);
        float alpha = Math.max(0F, Math.min(1F, intensity * lifeAlpha * flick));

        if (alpha <= 0.001F)
        {
            return;
        }

        Color primary = this.form.primary.get();
        Color secondary = this.form.secondary.get();

        stack.push();

        if (this.form.billboard.get() && !context.ui)
        {
            Quaternionf camRot = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
            stack.multiply(new Quaternionf(camRot));
        }

        float spin = this.form.spin.get();

        if (Math.abs(spin) > 0.0001F)
        {
            stack.multiply(new Quaternionf().rotationZ(time * spin * TWO_PI));
        }

        boolean additive = this.form.additive.get();

        RenderSystem.enableBlend();

        if (additive)
        {
            RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        }
        else
        {
            RenderSystem.defaultBlendFunc();
        }

        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        Matrix4f mat = stack.peek().getPositionMatrix();
        int mode = this.form.effect.get();

        switch (mode)
        {
            case FxForm.FX_SHOCKWAVE -> this.renderShockwave(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_RING -> this.renderRing(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_SPARKS -> this.renderSparks(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_RAYS -> this.renderRays(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_ORB -> this.renderOrb(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_FIELD -> this.renderField(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_TRAIL -> this.renderTrail(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_LIGHTNING -> this.renderLightning(builder, mat, p, size, alpha, primary, secondary, time);
            case FxForm.FX_SPIRAL -> this.renderSpiral(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_STARS -> this.renderStars(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_VORTEX -> this.renderVortex(builder, mat, p, size, alpha, primary, secondary);
            case FxForm.FX_GRID -> this.renderGrid(builder, mat, p, size, alpha, primary, secondary);
            default -> this.renderShockwave(builder, mat, p, size, alpha, primary, secondary);
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        stack.pop();
    }


    private void renderShockwave(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int layerCount = this.form.layers.get();
        float thickScale = FxParams.thickness(this.form.thickness.get());
        float mix = this.form.colorMix.get();
        float h = this.form.height.get();

        for (int l = 0; l < layerCount; l++)
        {
            float lt = FxParams.layer(layerCount, l);
            float lp = Math.max(0F, Math.min(1F, p - lt * 0.18F));
            float outer = size * (0.15F + 0.85F * (float) Math.sqrt(lp));
            float width = Math.max(0.02F, size * 0.14F * thickScale * (1F - lp * 0.65F));
            float inner = Math.max(0F, outer - width);
            float z = FxParams.offset(layerCount, l, size, h);
            Color col = blend(c1, c2, FxParams.mix(mix, lp), alpha * (1F - lp * 0.5F));

            this.ringXY(b, m, inner, outer, z, col, 48);
        }
    }


    private void renderRing(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int layerCount = this.form.layers.get();
        float thickScale = FxParams.thickness(this.form.thickness.get());
        float mix = this.form.colorMix.get();
        float h = this.form.height.get();

        for (int l = 0; l < layerCount; l++)
        {
            float lt = FxParams.layer(layerCount, l);
            float r = size * (0.65F + 0.35F * lt);
            float w = Math.max(0.02F, size * 0.08F * thickScale);
            float z = FxParams.offset(layerCount, l, size, h);
            Color col = blend(c1, c2, FxParams.mix(mix, lt), alpha);

            this.ringXY(b, m, Math.max(0F, r - w), r + w, z, col, 48);
        }
    }


    private void renderSparks(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int n = FxParams.count(24, this.form.count.get());
        float thick = Math.max(0.015F, size * 0.035F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();

        for (int i = 0; i < n; i++)
        {
            float angle = hash(i, 1) * TWO_PI;
            float speed = 0.5F + hash(i, 2) * 0.9F;
            float r0 = size * p * speed * 0.75F;
            float r1 = r0 + size * (0.15F + 0.25F * hash(i, 3)) * (1F - p * 0.5F);
            float z = (hash(i, 4) - 0.5F) * size * this.form.height.get() * 0.5F;
            float ca = (float) Math.cos(angle);
            float sa = (float) Math.sin(angle);
            Color col = blend(c1, c2, FxParams.mix(mix, hash(i, 5)), alpha * (1F - p * 0.6F));

            this.ribbon(b, m, ca * r0, sa * r0, z, ca * r1, sa * r1, z, thick, col);
        }
    }


    private void renderRays(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int n = FxParams.count(16, this.form.count.get());
        float thick = Math.max(0.02F, size * 0.06F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();

        for (int i = 0; i < n; i++)
        {
            float angle = (i / (float) n) * TWO_PI + p * 0.6F;
            float len = size * (0.55F + 0.45F * hash(i, 7)) * (0.4F + 0.6F * p);
            float ca = (float) Math.cos(angle);
            float sa = (float) Math.sin(angle);
            Color col = blend(c1, c2, FxParams.mix(mix, (i % 2) * 0.8F), alpha);

            this.ribbon(b, m, 0F, 0F, 0F, ca * len, sa * len, 0F, thick, col);
        }
    }


    private void renderOrb(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        float pulse = 0.82F + 0.18F * (float) Math.sin(p * TWO_PI);
        float rOuter = size * 0.55F * pulse;
        float rInner = rOuter * 0.45F;
        float mix = this.form.colorMix.get();

        this.disc(b, m, 0F, 0F, 0F, rOuter, blend(c1, c2, FxParams.mix(mix, 0.85F), alpha * 0.45F), 36);
        this.disc(b, m, 0F, 0F, 0.002F, rInner, blend(c1, c2, FxParams.mix(mix, 0.1F), alpha), 32);
    }


    private void renderField(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int layerCount = Math.max(2, this.form.layers.get() + 1);
        float thick = Math.max(0.015F, size * 0.04F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();

        for (int l = 0; l < layerCount; l++)
        {
            float lt = FxParams.layer(layerCount, l);
            float r = size * (0.4F + 0.6F * (float) Math.sin(lt * Math.PI));
            float z = (lt - 0.5F) * size * (0.6F + this.form.height.get() * 0.4F);
            Color col = blend(c1, c2, FxParams.mix(mix, lt), alpha * 0.75F);

            this.ringXY(b, m, Math.max(0F, r - thick), r + thick, z, col, 36);
        }
    }


    private void renderTrail(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int segs = FxParams.count(20, this.form.count.get());
        float thick = Math.max(0.02F, size * 0.12F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();
        float startAngle = p * TWO_PI;
        float arcSpan = TWO_PI * 0.65F;

        for (int i = 0; i < segs; i++)
        {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float a0 = startAngle - t0 * arcSpan;
            float a1 = startAngle - t1 * arcSpan;
            float r = size * 0.75F;
            Color col = blend(c1, c2, FxParams.mix(mix, t0), alpha * (1F - t0));

            this.ribbon(
                b, m,
                (float) Math.cos(a0) * r, (float) Math.sin(a0) * r, 0F,
                (float) Math.cos(a1) * r, (float) Math.sin(a1) * r, 0F,
                thick * (1F - t0 * 0.7F),
                col
            );
        }
    }


    private void renderLightning(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2, float time)
    {
        int bolts = Math.max(1, Math.min(8, this.form.layers.get() + 2));
        int segs = Math.max(4, Math.min(18, this.form.count.get() / 2));
        float thick = Math.max(0.015F, size * 0.04F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();
        int frameSeed = (int) Math.floor(time * 18F);

        for (int k = 0; k < bolts; k++)
        {
            float baseAngle = (k / (float) bolts) * TWO_PI + hash(frameSeed, k) * 0.4F;
            float x0 = 0F;
            float y0 = 0F;
            Color col = blend(c1, c2, FxParams.mix(mix, k / (float) bolts), alpha);

            for (int s = 1; s <= segs; s++)
            {
                float t = s / (float) segs;
                float r = size * t;
                float jitter = (hash(frameSeed * 31 + k, s) - 0.5F) * size * 0.25F * (1F - Math.abs(t - 0.5F));
                float a = baseAngle + jitter / Math.max(0.2F, r);
                float x1 = (float) Math.cos(a) * r;
                float y1 = (float) Math.sin(a) * r;

                this.ribbon(b, m, x0, y0, 0F, x1, y1, 0F, thick * (1.1F - t * 0.6F), col);
                x0 = x1;
                y0 = y1;
            }
        }
    }


    private void renderSpiral(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int segs = FxParams.count(36, this.form.count.get() * 2);
        float thick = Math.max(0.015F, size * 0.05F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();
        float h = this.form.height.get();

        for (int i = 0; i < segs; i++)
        {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float a0 = t0 * TWO_PI * 3F + p * TWO_PI;
            float a1 = t1 * TWO_PI * 3F + p * TWO_PI;
            float r0 = size * (0.15F + 0.85F * t0);
            float r1 = size * (0.15F + 0.85F * t1);
            float z0 = (t0 - 0.5F) * size * h * 0.6F;
            float z1 = (t1 - 0.5F) * size * h * 0.6F;
            Color col = blend(c1, c2, FxParams.mix(mix, t0), alpha * (1F - t0 * 0.4F));

            this.ribbon(
                b, m,
                (float) Math.cos(a0) * r0, (float) Math.sin(a0) * r0, z0,
                (float) Math.cos(a1) * r1, (float) Math.sin(a1) * r1, z1,
                thick, col
            );
        }
    }


    private void renderStars(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int n = FxParams.count(28, this.form.count.get());
        float dotR = Math.max(0.015F, size * 0.045F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();
        float h = Math.max(0.25F, this.form.height.get());

        for (int i = 0; i < n; i++)
        {
            float a = hash(i, 11) * TWO_PI + p * 0.8F;
            float r = size * (0.2F + 0.8F * (float) Math.sqrt(hash(i, 12)));
            float x = (float) Math.cos(a) * r;
            float y = (float) Math.sin(a) * r;
            float z = (hash(i, 13) - 0.5F) * size * h * 0.5F;
            float twinkle = 0.5F + 0.5F * (float) Math.sin((p + hash(i, 14)) * TWO_PI * 2F);
            Color col = blend(c1, c2, FxParams.mix(mix, hash(i, 15)), alpha * twinkle);

            this.disc(b, m, x, y, z, dotR * (0.6F + 0.8F * hash(i, 16)), col, 8);
        }
    }


    private void renderVortex(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int arms = Math.max(2, Math.min(8, this.form.layers.get() + 2));
        int segs = 16;
        float thick = Math.max(0.015F, size * 0.045F * FxParams.thickness(this.form.thickness.get()));
        float mix = this.form.colorMix.get();

        for (int arm = 0; arm < arms; arm++)
        {
            float baseA = (arm / (float) arms) * TWO_PI + p * TWO_PI;

            for (int i = 0; i < segs; i++)
            {
                float t0 = i / (float) segs;
                float t1 = (i + 1) / (float) segs;
                float a0 = baseA + t0 * 3.2F;
                float a1 = baseA + t1 * 3.2F;
                float r0 = size * (1F - t0 * 0.88F);
                float r1 = size * (1F - t1 * 0.88F);
                Color col = blend(c1, c2, FxParams.mix(mix, t0), alpha * (0.3F + 0.7F * t0));

                this.ribbon(
                    b, m,
                    (float) Math.cos(a0) * r0, (float) Math.sin(a0) * r0, 0F,
                    (float) Math.cos(a1) * r1, (float) Math.sin(a1) * r1, 0F,
                    thick * (1F - t0 * 0.65F), col
                );
            }
        }
    }


    private void renderGrid(BufferBuilder b, Matrix4f m, float p, float size, float alpha, Color c1, Color c2)
    {
        int lines = Math.max(3, Math.min(16, this.form.count.get() / 3));
        float thick = Math.max(0.01F, size * 0.022F * FxParams.thickness(this.form.thickness.get()));
        float half = size * 0.8F;
        float mix = this.form.colorMix.get();

        for (int i = 0; i < lines; i++)
        {
            float t = i / (float) (lines - 1);
            float pos = (t - 0.5F) * 2F * half;
            float pulse = 0.65F + 0.35F * (float) Math.sin((t + p) * TWO_PI);
            Color col = blend(c1, c2, FxParams.mix(mix, t), alpha * pulse);

            this.ribbon(b, m, -half, pos, 0F, half, pos, 0F, thick, col);
            this.ribbon(b, m, pos, -half, 0F, pos, half, 0F, thick, col);
        }
    }


    private void ringXY(BufferBuilder b, Matrix4f m, float inner, float outer, float z, Color col, int segs)
    {
        for (int i = 0; i < segs; i++)
        {
            float a0 = (i / (float) segs) * TWO_PI;
            float a1 = ((i + 1) / (float) segs) * TWO_PI;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            this.quad(
                b, m,
                c0 * inner, s0 * inner, z,
                c0 * outer, s0 * outer, z,
                c1 * outer, s1 * outer, z,
                c1 * inner, s1 * inner, z,
                col
            );
        }
    }


    private void disc(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float r, Color col, int segs)
    {
        for (int i = 0; i < segs; i++)
        {
            float a0 = (i / (float) segs) * TWO_PI;
            float a1 = ((i + 1) / (float) segs) * TWO_PI;

            b.vertex(m, cx, cy, cz).color(col.r, col.g, col.b, col.a);
            b.vertex(m, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cz).color(col.r, col.g, col.b, col.a);
            b.vertex(m, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, cz).color(col.r, col.g, col.b, col.a);
        }
    }


    private void ribbon(BufferBuilder b, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float halfW, Color col)
    {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);

        if (len < 1e-5F)
        {
            return;
        }

        float nx = (-dy / len) * halfW;
        float ny = (dx / len) * halfW;

        this.quad(
            b, m,
            x0 - nx, y0 - ny, z0,
            x0 + nx, y0 + ny, z0,
            x1 + nx, y1 + ny, z1,
            x1 - nx, y1 - ny, z1,
            col
        );
    }


    private void quad(BufferBuilder b, Matrix4f m,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3, Color col)
    {
        b.vertex(m, x0, y0, z0).color(col.r, col.g, col.b, col.a);
        b.vertex(m, x1, y1, z1).color(col.r, col.g, col.b, col.a);
        b.vertex(m, x2, y2, z2).color(col.r, col.g, col.b, col.a);

        b.vertex(m, x0, y0, z0).color(col.r, col.g, col.b, col.a);
        b.vertex(m, x2, y2, z2).color(col.r, col.g, col.b, col.a);
        b.vertex(m, x3, y3, z3).color(col.r, col.g, col.b, col.a);
    }
}
