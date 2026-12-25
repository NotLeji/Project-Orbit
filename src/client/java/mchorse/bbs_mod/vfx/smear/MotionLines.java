package mchorse.bbs_mod.vfx.smear;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.vfx.blend.TextureColor;
import mchorse.bbs_mod.vfx.forms.IModelSmearChannels;
import mchorse.bbs_mod.vfx.forms.ISmearBone;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws procedural auto-arc and manual motion lines as well as arc-trail fans for smeared bones.
 */
public final class MotionLines
{
    public static void captureArcTrail(ModelFormRenderer renderer, MatrixCache bones)
    {
        if (!SmearRenderState.active || !SmearRenderState.arc || !ArcTrail.active)
        {
            return;
        }

        Set<String> hidden = SmearRenderState.hide;

        for (Map.Entry<String, MatrixCacheEntry> entry : bones.entrySet())
        {
            if (hidden != null && hidden.contains(entry.getKey()))
            {
                continue;
            }

            MatrixCacheEntry self = entry.getValue();

            if (self != null && self.matrix() != null)
            {
                ArcTrail.setPivot(entry.getKey(), self.matrix().getTranslation(new Vector3f()));
            }

            String tip = tipBone(renderer.getModel(), entry.getKey());
            MatrixCacheEntry tipEntry = tip.equals(entry.getKey()) ? self : bones.get(tip);

            if (tipEntry != null && tipEntry.matrix() != null)
            {
                ArcTrail.add(entry.getKey(), tipEntry.matrix().getTranslation(new Vector3f()));
            }
        }
    }


    public static void drawArcTrail(ModelFormRenderer renderer, FormRenderingContext context)
    {
        if (ArcTrail.POINTS.isEmpty())
        {
            return;
        }

        boolean any = false;

        for (List<Vector3f> pts : ArcTrail.POINTS.values())
        {
            if (pts.size() >= 2)
            {
                any = true;
                break;
            }
        }

        if (!any)
        {
            return;
        }

        int argb = TextureColor.average(textureLink(renderer));
        float cr = Math.min(1F, ((argb >> 16) & 0xFF) / 255F + 0.45F);
        float cg = Math.min(1F, ((argb >> 8) & 0xFF) / 255F + 0.45F);
        float cb = Math.min(1F, (argb & 0xFF) / 255F + 0.45F);
        ShaderProgram previous = RenderSystem.getShader();

        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        for (Map.Entry<String, List<Vector3f>> entry : ArcTrail.POINTS.entrySet())
        {
            List<Vector3f> pts = entry.getValue();
            Vector3f pivot = ArcTrail.PIVOTS.get(entry.getKey());

            if (pts.size() < 2 || pivot == null)
            {
                continue;
            }

            for (int i = 0; i < pts.size() - 1; i++)
            {
                Vector3f a = pts.get(i);
                Vector3f b = pts.get(i + 1);

                Draw.fillQuad(builder, context.stack,
                    pivot.x, pivot.y, pivot.z,
                    a.x, a.y, a.z,
                    b.x, b.y, b.z,
                    b.x, b.y, b.z,
                    cr, cg, cb, 0.4F);
            }
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();

        if (previous != null)
        {
            RenderSystem.setShader(() -> previous);
        }
    }


    public static void draw(ModelFormRenderer renderer, IAnimator animator, MatrixCache bones,
        Runnable captureMatrices, Matrix4f mat, IEntity entity, float transition)
    {
        Form form = renderer.getForm();
        Pose lines = form instanceof IModelSmearChannels channels ? channels.vfxLinesPose().get() : null;
        Character replay = SmearCharacterState.replay;

        if (lines == null || replay == null)
        {
            return;
        }

        float now = SmearCharacterState.time();
        ShaderProgram previous = RenderSystem.getShader();
        boolean drew = false;

        for (Map.Entry<String, PoseTransform> entry : lines.transforms.entrySet())
        {
            ISmearBone line = entry.getValue();

            if (line.vfxSmearLines() <= 0F)
            {
                continue;
            }

            if (line.vfxSmearLines() >= 1.5F)
            {
                Vector3f pos = boneAtNow(renderer, animator, bones, captureMatrices, entity, transition, replay, form, now, entry.getKey());

                if (pos != null)
                {
                    drawManualLines(renderer, mat, pos, entry.getValue(), line);
                    drew = true;
                }

                continue;
            }

            Vector3f[][] arcs = sampleLimb(renderer, animator, bones, captureMatrices, entity, transition, replay, form, now, entry.getKey(), line);

            if (arcs != null)
            {
                drawLimbLines(renderer, mat, arcs, entry.getValue(), line);
                drew = true;
            }
        }

        replay.properties.applyProperties(form, now);
        ModelInstance model = renderer.getModel();

        if (model != null && animator != null)
        {
            model.model.resetPose();
            animator.applyActions(entity, model, transition);
            model.model.applyPose(renderer.getPose());
            model.form = form;
            ModelIKRuntime.apply(model, null, null);
        }

        bones.clear();

        if (drew && previous != null)
        {
            RenderSystem.setShader(() -> previous);
        }
    }


    private static Vector3f boneAtNow(ModelFormRenderer renderer, IAnimator animator, MatrixCache bones,
        Runnable captureMatrices, IEntity entity, float transition, Character replay, Form form, float now, String key)
    {
        ModelInstance model = renderer.getModel();

        if (model == null || animator == null || model.model == null)
        {
            return null;
        }

        replay.properties.applyProperties(form, now);
        model.model.resetPose();
        animator.applyActions(entity, model, transition);
        model.model.applyPose(renderer.getPose());
        model.form = form;
        ModelIKRuntime.apply(model, null, null);
        captureMatrices.run();

        MatrixCacheEntry e = bones.get(tipBone(model, key));
        Vector3f pos = e != null && e.matrix() != null ? e.matrix().getTranslation(new Vector3f()) : null;

        bones.clear();

        return pos;
    }


    private static Vector3f[][] sampleLimb(ModelFormRenderer renderer, IAnimator animator, MatrixCache bones,
        Runnable captureMatrices, IEntity entity, float transition, Character replay, Form form, float now, String key, ISmearBone line)
    {
        ModelInstance model = renderer.getModel();

        if (model == null || animator == null || model.model == null)
        {
            return null;
        }

        String end = tipBone(model, key);
        String base = model.model.getParentGroupKey(key);

        if (base == null)
        {
            base = key;
        }

        int samples = 10;
        float timeTicks = line.vfxSmearTime() > 0F ? line.vfxSmearTime() : 4F;
        float window = Math.min(timeTicks, now);

        if (window < 0.05F)
        {
            return null;
        }

        float reach = line.vfxSmearLinesOffsetX();
        Vector3f[] tip = new Vector3f[samples];
        Vector3f baseNow = null;

        for (int j = 0; j < samples; j++)
        {
            float f = (float) j / (samples - 1);
            float tk = now - f * window;

            replay.properties.applyProperties(form, tk);
            model.model.resetPose();
            animator.applyActions(entity, model, transition);
            model.model.applyPose(renderer.getPose());
            model.form = form;
            ModelIKRuntime.apply(model, null, null);
            captureMatrices.run();

            MatrixCacheEntry be = bones.get(base);
            MatrixCacheEntry ee = bones.get(end);
            Vector3f bp = be != null && be.matrix() != null ? be.matrix().getTranslation(new Vector3f()) : null;
            Vector3f ep = ee != null && ee.matrix() != null ? ee.matrix().getTranslation(new Vector3f()) : null;

            bones.clear();

            if (ep == null)
            {
                tip[j] = j > 0 ? tip[j - 1] : null;
                continue;
            }

            Vector3f endAnchor = new Vector3f(ep);

            if (bp != null)
            {
                Vector3f limb = new Vector3f(ep).sub(bp);
                float len = limb.length();

                if (len > 1e-4F)
                {
                    float ext = reach > 0F ? reach : Math.min(len * 0.6F, 0.3F);

                    endAnchor.add(new Vector3f(limb).div(len).mul(ext));
                }
            }

            tip[j] = endAnchor;

            if (j == 0)
            {
                baseNow = bp != null ? bp : new Vector3f(ep);
            }
        }

        if (tip[0] == null)
        {
            return null;
        }

        return new Vector3f[][] {tip, {baseNow != null ? baseNow : tip[0]}};
    }


    private static void drawLimbLines(ModelFormRenderer renderer, Matrix4f mat, Vector3f[][] data, PoseTransform transform, ISmearBone line)
    {
        Vector3f[] tip = data[0];
        Vector3f baseNow = data[1][0];
        int n = tip.length;

        if (tip[0] == null || tip[n - 1] == null)
        {
            return;
        }

        Vector3f head = tip[0];
        float span = head.distance(tip[n - 1]);
        float recent = head.distance(tip[Math.min(3, n - 1)]);

        if (span < 1e-4F || recent < 5e-3F)
        {
            return;
        }

        int count = line.vfxSmearLinesCount() > 0F ? Math.max(1, Math.round(line.vfxSmearLinesCount())) : 9;
        float thickness = line.vfxSmearLinesWidth() > 0F ? line.vfxSmearLinesWidth() : 0.035F;
        float volume = line.vfxSmearLinesSpread() > 0F ? line.vfxSmearLinesSpread() : 0.14F;
        float lengthMul = line.vfxSmearLinesOffsetY() > 0F ? line.vfxSmearLinesOffsetY() : 1F;
        boolean blunt = line.vfxSmearLinesOffsetZ() > 0F;
        float[] rgba = resolveLineColor(renderer, transform, line);

        Vector3f limbDir = new Vector3f(head).sub(baseNow);

        limbDir = limbDir.lengthSquared() < 1e-8F ? new Vector3f(0F, 1F, 0F) : limbDir.normalize();
        Vector3f pu = new Vector3f(limbDir).cross(0F, 1F, 0F);

        pu = pu.lengthSquared() < 1e-6F ? new Vector3f(1F, 0F, 0F) : pu.normalize();
        Vector3f pv = new Vector3f(limbDir).cross(pu).normalize();
        Vector3f cam = new Matrix4f(mat).invert().transformPosition(new Vector3f());

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        Vector3f[] p = new Vector3f[n];

        for (int s = 0; s < count; s++)
        {
            float u = 0.05F + 0.95F * hash(s, 17);
            double ang = hash(s, 3) * Math.PI * 2D;
            float r = volume * (0.2F + 0.8F * hash(s, 5));
            float ox = (float) (r * Math.cos(ang));
            float oy = (float) (r * Math.sin(ang));
            Vector3f origin = new Vector3f(baseNow).lerp(head, u)
                .add(pu.x * ox + pv.x * oy, pu.y * ox + pv.y * oy, pu.z * ox + pv.z * oy);
            float target = Math.min(recent * 4F * (0.4F + 0.7F * hash(s, 7)), 0.7F) * lengthMul;
            float scale = target / span;

            for (int i = 0; i < n; i++)
            {
                p[i] = new Vector3f(tip[i]).sub(head).mul(scale).add(origin);
            }

            emitRibbonStrip(builder, mat, cam, p, thickness, blunt, rgba[0], rgba[1], rgba[2], rgba[3]);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }


    private static void emitRibbonStrip(BufferBuilder builder, Matrix4f mat, Vector3f cam, Vector3f[] p,
        float thickness, boolean blunt, float cr, float cg, float cb, float ca)
    {
        int n = p.length;
        Vector3f[] w = new Vector3f[n];

        for (int i = 0; i < n; i++)
        {
            Vector3f tan = new Vector3f();

            if (i > 0)
            {
                Vector3f in = new Vector3f(p[i]).sub(p[i - 1]);

                if (in.lengthSquared() > 1e-12F)
                {
                    tan.add(in.normalize());
                }
            }

            if (i < n - 1)
            {
                Vector3f out = new Vector3f(p[i + 1]).sub(p[i]);

                if (out.lengthSquared() > 1e-12F)
                {
                    tan.add(out.normalize());
                }
            }

            Vector3f wi = tan.cross(new Vector3f(p[i]).sub(cam));

            w[i] = wi.lengthSquared() < 1e-12F ? new Vector3f(1F, 0F, 0F) : wi.normalize();
        }

        for (int i = 0; i < n - 1; i++)
        {
            float t0 = (float) i / (n - 1);
            float t1 = (float) (i + 1) / (n - 1);
            float h0 = blunt ? thickness * 0.5F : thickness * 0.5F * (1F - t0);
            float h1 = blunt ? thickness * 0.5F : thickness * 0.5F * (1F - t1);
            float a0 = ca * (1F - t0 * 0.85F);
            float a1 = ca * (1F - t1 * 0.85F);

            vert(builder, mat, p[i], w[i], h0, cr, cg, cb, a0, 1);
            vert(builder, mat, p[i], w[i], h0, cr, cg, cb, a0, -1);
            vert(builder, mat, p[i + 1], w[i + 1], h1, cr, cg, cb, a1, -1);
            vert(builder, mat, p[i + 1], w[i + 1], h1, cr, cg, cb, a1, 1);
        }
    }


    private static void drawManualLines(ModelFormRenderer renderer, Matrix4f mat, Vector3f pos, PoseTransform transform, ISmearBone line)
    {
        MatrixStack stack = new MatrixStack();

        stack.peek().getPositionMatrix().mul(mat);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float length = line.vfxSmearLinesOffsetY() > 0F ? line.vfxSmearLinesOffsetY() : 0.3F;
        Quaternionf align = new Quaternionf().rotationTo(new Vector3f(1F, 0F, 0F), new Vector3f(1F, 0F, 0F));
        int count = line.vfxSmearLinesCount() > 0F ? Math.max(1, Math.round(line.vfxSmearLinesCount())) : 4;
        float thickness = line.vfxSmearLinesWidth() > 0F ? line.vfxSmearLinesWidth() : 0.02F;
        float spread = line.vfxSmearLinesSpread() > 0F ? line.vfxSmearLinesSpread() : Math.max(length * 0.08F, 0.02F);
        float[] rgba = resolveLineColor(renderer, transform, line);

        stack.push();
        stack.translate(pos.x + transform.translate.x, pos.y + transform.translate.y, pos.z + transform.translate.z);
        stack.multiply(new Quaternionf().rotationZYX(transform.rotate.z, transform.rotate.y, transform.rotate.x));
        stack.scale(transform.scale.x, transform.scale.y, transform.scale.z);

        for (int i = 0; i < count; i++)
        {
            float oy = (hash(i, 1) * 2F - 1F) * spread;
            float oz = (hash(i, 2) * 2F - 1F) * spread;
            float len = length * (0.6F + 0.4F * hash(i, 3));

            stack.push();
            stack.multiply(align);
            stack.translate(0F, oy, oz);
            Draw.renderBox(stack, 0F, -thickness, -thickness, len, thickness * 2F, thickness * 2F, rgba[0], rgba[1], rgba[2], rgba[3]);
            stack.pop();
        }

        stack.pop();
    }


    private static float[] resolveLineColor(ModelFormRenderer renderer, PoseTransform transform, ISmearBone line)
    {
        Color c = transform.color;
        float r = c.r;
        float g = c.g;
        float b = c.b;

        if (line.vfxSmearLinesTexture() > 0F)
        {
            int argb = TextureColor.average(textureLink(renderer));

            r = ((argb >> 16) & 0xFF) / 255F;
            g = ((argb >> 8) & 0xFF) / 255F;
            b = (argb & 0xFF) / 255F;
        }

        return new float[] {r, g, b, c.a};
    }


    private static Link textureLink(ModelFormRenderer renderer)
    {
        Link link = renderer.getForm() instanceof ModelForm form ? form.texture.get() : null;

        if (link == null && renderer.getModel() != null)
        {
            link = renderer.getModel().getTexture();
        }

        return link;
    }


    private static String tipBone(ModelInstance model, String bone)
    {
        if (model == null || model.model == null)
        {
            return bone;
        }

        String current = bone;

        for (int depth = 0; depth < 8; depth++)
        {
            Collection<String> children = model.model.getDirectChildrenKeys(current);

            if (children == null || children.isEmpty())
            {
                break;
            }

            current = children.iterator().next();
        }

        return current;
    }


    private static void vert(BufferBuilder builder, Matrix4f mat, Vector3f point, Vector3f w, float half,
        float r, float g, float b, float a, int sign)
    {
        builder.vertex(mat, point.x + w.x * half * sign, point.y + w.y * half * sign, point.z + w.z * half * sign)
            .color(r, g, b, a);
    }


    private static float hash(int i, int salt)
    {
        int h = (i * 73856093) ^ (salt * 19349663);

        h ^= h >>> 13;
        h *= 0x85ebca6b;
        h ^= h >>> 16;

        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }


    private MotionLines()
    {}
}
