package mchorse.bbs_mod.vfx.wind;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.blend.VfxForeignPass;
import mchorse.bbs_mod.vfx.explosion.ExplosionFoliageVAO;
import mchorse.bbs_mod.vfx.forms.WindForm;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renders a {@link WindForm} via {@link WindVolume} and {@link WindLeaves}.
 */
public class WindFormRenderer extends FormRenderer<WindForm>
{
    private static final float HEIGHT = 9F;

    private double lastFlow = Double.NaN;
    private double lastLeafFlow = Double.NaN;
    private float fixX;
    private float fixY;
    private float fixZ;


    public WindFormRenderer(WindForm form)
    {
        super(form);
    }


    private void renderPreview(FormRenderingContext context)
    {
        float opacity = Math.max(0.2F, this.form.opacity.get());
        Color col = this.form.color.get();
        double t = System.currentTimeMillis() * 0.001D;
        Matrix4f mat = context.stack.peek().getPositionMatrix();
        CustomVertexConsumerProvider provider = FormUtilsClient.getProvider();
        VertexConsumer vc = provider.getBuffer(RenderLayer.getLines());
        float a = Math.min(1F, 0.85F * opacity);

        if (this.form.isVortex())
        {
            float spin = (float) (t * Math.max(0.5F, this.form.swirl.get()) * 0.35D);
            float flare = Math.min(2.5F, Math.max(0F, this.form.funnelFlare.get()));
            int strands = 6;
            int segs = 20;

            for (int s = 0; s < strands; s++)
            {
                float baseAng = (float) (s * Math.PI * 2D / strands);

                for (int i = 0; i < segs; i++)
                {
                    float f0 = i / (float) segs;
                    float f1 = (i + 1) / (float) segs;
                    float r0 = 0.14F + 0.24F * flare * f0 * f0;
                    float r1 = 0.14F + 0.24F * flare * f1 * f1;
                    float ang0 = baseAng + spin + f0 * 5.2F;
                    float ang1 = baseAng + spin + f1 * 5.2F;
                    float x0 = (float) Math.cos(ang0) * r0;
                    float z0 = (float) Math.sin(ang0) * r0;
                    float x1 = (float) Math.cos(ang1) * r1;
                    float z1 = (float) Math.sin(ang1) * r1;
                    float y0 = f0 * 1.6F;
                    float y1 = f1 * 1.6F;

                    vc.vertex(mat, x0, y0, z0).color(col.r, col.g, col.b, a).normal(0F, 1F, 0F);
                    vc.vertex(mat, x1, y1, z1).color(col.r, col.g, col.b, a * 0.6F).normal(0F, 1F, 0F);
                }
            }
        }
        else
        {
            Vector3f dir = this.form.point();
            float len = (float) Math.sqrt(dir.x * dir.x + dir.z * dir.z);
            float wu = len > 1.0E-4F ? dir.x / len : 1F;
            float wv = len > 1.0E-4F ? dir.z / len : 0F;
            float pu = -wv;
            float pv = wu;
            float speed = Math.max(0.5F, this.form.strength.get()) * 0.25F;
            int lines = 8;

            for (int l = 0; l < lines; l++)
            {
                float lat = (l / (float) (lines - 1) - 0.5F) * 1.4F;
                float yBase = 0.25F + (l % 4) * 0.42F;
                float phase = (float) ((t * speed + l * 0.37D) % 1.0D);
                float start = -1.2F + phase * 2.4F;
                int segs = 6;

                for (int i = 0; i < segs; i++)
                {
                    float s0 = start + i * 0.14F;
                    float s1 = start + (i + 1) * 0.14F;

                    if (s0 > 1.2F)
                    {
                        s0 -= 2.4F;
                        s1 -= 2.4F;
                    }

                    float y0 = yBase + (float) Math.sin(s0 * 2.6F + l) * 0.08F;
                    float y1 = yBase + (float) Math.sin(s1 * 2.6F + l) * 0.08F;
                    float fade = 1F - Math.abs((s0 + s1) * 0.5F) / 1.35F;
                    float la = Math.max(0.05F, a * fade);

                    vc.vertex(mat, wu * s0 + pu * lat, y0, wv * s0 + pv * lat).color(col.r, col.g, col.b, la).normal(0F, 1F, 0F);
                    vc.vertex(mat, wu * s1 + pu * lat, y1, wv * s1 + pv * lat).color(col.r, col.g, col.b, la).normal(0F, 1F, 0F);
                }
            }
        }

        provider.draw();
    }


    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int y = (y1 + y2) / 2;

        context.batcher.box(x1 + 4, y - 6, x2 - 8, y - 4, 0x80FFFFFF);
        context.batcher.box(x1 + 10, y, x2 - 4, y + 2, 0xB0FFFFFF);
        context.batcher.box(x1 + 6, y + 6, x2 - 10, y + 8, 0x60FFFFFF);
    }


    @Override
    protected void render3D(FormRenderingContext context)
    {
        if (context.type == FormRenderType.PREVIEW)
        {
            this.renderPreview(context);

            return;
        }

        if (!this.form.scanned.get())
        {
            return;
        }

        boolean shadow = BBSRendering.isIrisShadowPass() || VfxForeignPass.isActive();

        if (!shadow && context.type != FormRenderType.MODEL_BLOCK && context.type != FormRenderType.ENTITY)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null)
        {
            return;
        }

        double tFlow = (mc.world.getTime() + mc.getRenderTickCounter().getTickDelta(false)) / 20.0D;
        Vector3f dir = this.form.point();
        float len = (float) Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float wu = len > 1.0E-4F ? dir.x / len : 1F;
        float wv = len > 1.0E-4F ? dir.z / len : 0F;
        float gust = 1F;
        double flowTime = tFlow;

        if (this.form.isStorm())
        {
            double t = tFlow;
            double a1 = 0.35D;
            double w1 = 0.21D;
            double a2 = 0.20D;
            double w2 = 0.47D;
            double p2 = 1.7D;

            gust = (float) (1.0D + a1 * Math.sin(w1 * t) + a2 * Math.sin(w2 * t + p2));
            flowTime = t - (a1 / w1) * Math.cos(w1 * t) - (a2 / w2) * Math.cos(w2 * t + p2);

            float wob = (float) Math.toRadians(7.0D * Math.sin(t * 0.13D + 2.1D));
            float cs = (float) Math.cos(wob);
            float sn = (float) Math.sin(wob);
            float nu = wu * cs - wv * sn;

            wv = wu * sn + wv * cs;
            wu = nu;
        }

        if (!shadow && this.form.opacity.get() > 0.001F && tFlow != this.lastFlow
            && (this.form.streaks.get() > 0.001F || this.form.dust.get() > 0.001F))
        {
            this.lastFlow = tFlow;

            Color col = this.form.color.get();
            boolean vortex = this.form.isVortex();
            float height = vortex ? this.form.funnelHeight.get() : HEIGHT;
            float speed = vortex
                ? Math.max(0.5F, this.form.swirl.get())
                : Math.max(0.5F, this.form.strength.get());
            float densCoef = vortex ? 0.13F : 0.30F;
            float dustCoef = vortex ? 0.12F : 0.30F;

            WindVolume.queue(new Matrix4f(context.stack.peek().getPositionMatrix()),
                this.form.scanRadius.get(), height,
                densCoef * this.form.streaks.get() * this.form.opacity.get(),
                dustCoef * this.form.dust.get() * this.form.opacity.get(),
                1F, speed, wu, wv,
                (float) (flowTime % 3600.0D), col.r, col.g, col.b,
                vortex ? 1F : 0F, this.form.coreRadius.get(), this.form.funnelFlare.get());
        }

        boolean wantsSway = this.form.sway.get();
        boolean wantsLeaves = this.form.leaves.get() > 0.001F && this.form.opacity.get() > 0.001F;
        int radius = Math.round(this.form.scanRadius.get());
        double ox = 0D;
        double oy = 0D;
        double oz = 0D;

        if (!shadow && (wantsSway || wantsLeaves))
        {
            Camera camera = mc.gameRenderer.getCamera();
            Vec3d cam = camera.getPos();
            Vector3f rel = new Matrix4f(RenderSystem.getModelViewMatrix())
                .mul(context.stack.peek().getPositionMatrix())
                .transformPosition(new Vector3f(0F, 0F, 0F));

            new Matrix4f()
                .rotateX((float) Math.toRadians(camera.getPitch()))
                .rotateY((float) Math.toRadians(camera.getYaw() + 180F))
                .invert()
                .transformPosition(rel);

            ox = cam.x + rel.x;
            oy = cam.y + rel.y;
            oz = cam.z + rel.z;
        }

        if (wantsSway)
        {
            if (!shadow)
            {
                WindFoliage.ensure(this.form, ox, oy, oz, radius);
                this.fixX = (float) (WindFoliage.scanCx() - ox);
                this.fixY = (float) (WindFoliage.scanCy() - oy);
                this.fixZ = (float) (WindFoliage.scanCz() - oz);
            }

            ExplosionFoliageVAO vao = ExplosionFoliageVAO.of(WindFoliage.proxyBlocks());

            if (vao != null)
            {
                boolean vx = this.form.isVortex();
                float driver = vx ? this.form.swirl.get() : this.form.strength.get();
                float windScale = Math.max(0F, driver / (vx ? 12F : 6F));
                float raw = this.form.swayAmount.get() * windScale * gust;
                float cap = 28F;
                float swayDeg = cap * (1F - (float) Math.exp(-raw / cap));
                float rate = Math.max(0.25F, Math.min(3F, windScale));

                context.stack.push();
                context.stack.translate(this.fixX, this.fixY, this.fixZ);

                vao.renderWind(context.stack, flowTime, wu, wv, swayDeg,
                    1F, 1F, 1F, 1F, context.light, context.overlay,
                    vx, this.form.coreRadius.get(), this.form.swirl.get(),
                    this.form.suction.get(), this.form.updraft.get(), rate);

                context.stack.pop();
            }
        }
        else if (!shadow && WindFoliage.isActive())
        {
            WindFoliage.restore();
        }

        if (wantsLeaves && !shadow && tFlow != this.lastLeafFlow)
        {
            this.lastLeafFlow = tFlow;

            float leafScale = Math.max(0.05F, this.form.strength.get() / 6F);

            WindLeaves.render(context.stack, ox, oy, oz, wu, wv, flowTime,
                this.form.leaves.get(), this.form.opacity.get(), radius,
                this.form.isVortex(), this.form.coreRadius.get(), this.form.swirl.get(),
                this.form.suction.get(), this.form.updraft.get(), leafScale);
        }
    }
}
