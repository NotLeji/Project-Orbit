package mchorse.bbs_mod.forms.renderers.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.WindForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.VfxForeignPass;
import mchorse.bbs_mod.vfx.destruction.ExplosionFoliageVAO;
import mchorse.bbs_mod.vfx.wind.WindFoliage;
import mchorse.bbs_mod.vfx.wind.WindLeaves;
import mchorse.bbs_mod.vfx.wind.WindVolume;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renders a {@link WindForm}: volumetric wind streaks, drifting leaves, and swaying foliage proxies.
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

        double tFlow = (mc.world.getTime() + mc.getRenderTickCounter().getTickDelta(true)) / 20D;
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

            gust = (float) (1D + a1 * Math.sin(w1 * t) + a2 * Math.sin(w2 * t + p2));
            flowTime = t - (a1 / w1) * Math.cos(w1 * t) - (a2 / w2) * Math.cos(w2 * t + p2);

            float wob = (float) Math.toRadians(7D * Math.sin(t * 0.13D + 2.1D));
            float cs = (float) Math.cos(wob);
            float sn = (float) Math.sin(wob);
            float nu = wu * cs - wv * sn;

            wv = wu * sn + wv * cs;
            wu = nu;
        }

        this.queueVolume(context, shadow, tFlow, flowTime, wu, wv);
        this.renderFoliageAndLeaves(context, mc, shadow, tFlow, flowTime, wu, wv, gust);
    }


    private void queueVolume(FormRenderingContext context, boolean shadow, double tFlow, double flowTime, float wu, float wv)
    {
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
                (float) (flowTime % 3600D), col.r, col.g, col.b,
                vortex ? 1F : 0F, this.form.coreRadius.get(), this.form.funnelFlare.get());
        }
    }


    private void renderFoliageAndLeaves(FormRenderingContext context, MinecraftClient mc, boolean shadow,
        double tFlow, double flowTime, float wu, float wv, float gust)
    {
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

            this.fixX = (float) (WindFoliage.scanCx() - ox);
            this.fixY = (float) (WindFoliage.scanCy() - oy);
            this.fixZ = (float) (WindFoliage.scanCz() - oz);
        }

        if (wantsSway)
        {
            if (!shadow)
            {
                WindFoliage.ensure(ox, oy, oz, radius);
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
