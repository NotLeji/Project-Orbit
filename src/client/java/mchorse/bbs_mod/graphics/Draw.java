package mchorse.bbs_mod.graphics;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.ui.utils.GizmoPalette;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

public class Draw
{
    public static void renderBox(MatrixStack stack, double x, double y, double z, double w, double h, double d)
    {
        renderBox(stack, x, y, z, w, h, d, 1, 1, 1);
    }

    public static void renderBox(MatrixStack stack, double x, double y, double z, double w, double h, double d, float r, float g, float b)
    {
        renderBox(stack, x, y, z, w, h, d, r, g, b, 1F);
    }

    public static void renderBox(MatrixStack stack, double x, double y, double z, double w, double h, double d, float r, float g, float b, float a)
    {
        renderBox(stack, x, y, z, w, h, d, r, g, b, a, 1 / 96F + (float) (Math.sqrt(w * w + h + h + d + d) / 2000));
    }

    /**
     * The same box of bars with their half-thickness given, in the units of the box — for an
     * outline that has to sit finer than the default bars on a small box.
     */
    public static void renderBox(MatrixStack stack, double x, double y, double z, double w, double h, double d, float r, float g, float b, float a, float t)
    {
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        appendBox(builder, stack, x, y, z, w, h, d, r, g, b, a, t);

        { net.minecraft.client.render.BuiltBuffer __bbsBuilt = builder.endNullable(); if (__bbsBuilt != null) BufferRenderer.drawWithGlobalProgram(__bbsBuilt); }
    }

    /**
     * Append a box of bars into an existing {@link BufferBuilder} so callers can batch many
     * boxes into a single draw call.
     */
    public static void appendBox(BufferBuilder builder, MatrixStack stack, double x, double y, double z, double w, double h, double d, float r, float g, float b, float a, float t)
    {
        stack.push();
        stack.translate(x, y, z);
        float fw = (float) w;
        float fh = (float) h;
        float fd = (float) d;

        /* Pillars: fillBox(builder, -t, -t, -t, t, t, t, r, g, b, a); */
        fillBox(builder, stack, -t, -t, -t, t, t + fh, t, r, g, b, a);
        fillBox(builder, stack, -t + fw, -t, -t, t + fw, t + fh, t, r, g, b, a);
        fillBox(builder, stack, -t, -t, -t + fd, t, t + fh, t + fd, r, g, b, a);
        fillBox(builder, stack, -t + fw, -t, -t + fd, t + fw, t + fh, t + fd, r, g, b, a);

        /* Top */
        fillBox(builder, stack, -t, -t + fh, -t, t + fw, t + fh, t, r, g, b, a);
        fillBox(builder, stack, -t, -t + fh, -t + fd, t + fw, t + fh, t + fd, r, g, b, a);
        fillBox(builder, stack, -t, -t + fh, -t, t, t + fh, t + fd, r, g, b, a);
        fillBox(builder, stack, -t + fw, -t + fh, -t, t + fw, t + fh, t + fd, r, g, b, a);

        /* Bottom */
        fillBox(builder, stack, -t, -t, -t, t + fw, t, t, r, g, b, a);
        fillBox(builder, stack, -t, -t, -t + fd, t + fw, t, t + fd, r, g, b, a);
        fillBox(builder, stack, -t, -t, -t, t, t, t + fd, r, g, b, a);
        fillBox(builder, stack, -t + fw, -t, -t, t + fw, t, t + fd, r, g, b, a);

        stack.pop();
    }

    /**
     * Fill a quad for {@link net.minecraft.client.render.VertexFormats#POSITION_TEXTURE_COLOR_NORMAL}. Points should
     * be supplied in this order:
     *
     *     3 -------> 4
     *     ^
     *     |
     *     |
     *     2 <------- 1
     *
     * I.e. bottom left, bottom right, top left, top right, where left is -X and right is +X,
     * in case of a quad on fixed on Z axis.
     */
    public static void fillTexturedNormalQuad(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float x4, float y4, float z4, float u1, float v1, float u2, float v2, float r, float g, float b, float a, float nx, float ny, float nz)
    {
        Matrix4f matrix4f = stack.peek().getPositionMatrix();

        /* 1 - BL, 2 - BR, 3 - TR, 4 - TL */
        builder.vertex(matrix4f, x2, y2, z2).texture(u1, v2).color(r, g, b, a).normal(nx, ny, nz);
        builder.vertex(matrix4f, x1, y1, z1).texture(u2, v2).color(r, g, b, a).normal(nx, ny, nz);
        builder.vertex(matrix4f, x4, y4, z4).texture(u2, v1).color(r, g, b, a).normal(nx, ny, nz);

        builder.vertex(matrix4f, x2, y2, z2).texture(u1, v2).color(r, g, b, a).normal(nx, ny, nz);
        builder.vertex(matrix4f, x4, y4, z4).texture(u2, v1).color(r, g, b, a).normal(nx, ny, nz);
        builder.vertex(matrix4f, x3, y3, z3).texture(u1, v1).color(r, g, b, a).normal(nx, ny, nz);
    }

    public static void fillQuad(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float x4, float y4, float z4, float r, float g, float b, float a)
    {
        Matrix4f matrix4f = stack.peek().getPositionMatrix();

        /* 1 - BR, 2 - BL, 3 - TL, 4 - TR */
        builder.vertex(matrix4f, x1, y1, z1).color(r, g, b, a);
        builder.vertex(matrix4f, x2, y2, z2).color(r, g, b, a);
        builder.vertex(matrix4f, x3, y3, z3).color(r, g, b, a);
        builder.vertex(matrix4f, x1, y1, z1).color(r, g, b, a);
        builder.vertex(matrix4f, x3, y3, z3).color(r, g, b, a);
        builder.vertex(matrix4f, x4, y4, z4).color(r, g, b, a);
    }

    public static void fillBoxTo(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, float thickness, float r, float g, float b, float a)
    {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        Angle angle = Angle.angle(dx, dy, dz);

        stack.push();

        stack.translate(x1, y1, z1);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(angle.yaw));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(angle.pitch));

        fillBox(builder, stack, -thickness / 2, -thickness / 2, 0, thickness / 2, thickness / 2, (float) distance, r, g, b, a);

        stack.pop();
    }

    public static void fillBox(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, int color)
    {
        float alpha = Colors.getA(color);

        if (alpha <= 0F)
        {
            alpha = 1F;
        }

        fillBox(builder, stack, x1, y1, z1, x2, y2, z2, Colors.getR(color), Colors.getG(color), Colors.getB(color), alpha);
    }

    public static void fillBox(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float b)
    {
        fillBox(builder, stack, x1, y1, z1, x2, y2, z2, r, g, b, 1F);
    }

    public static void fillBox(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float b, float a)
    {
        /* X */
        fillQuad(builder, stack, x1, y1, z2, x1, y2, z2, x1, y2, z1, x1, y1, z1, r, g, b, a);
        fillQuad(builder, stack, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, r, g, b, a);

        /* Y */
        fillQuad(builder, stack, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r, g, b, a);
        fillQuad(builder, stack, x2, y2, z1, x1, y2, z1, x1, y2, z2, x2, y2, z2, r, g, b, a);

        /* Z */
        fillQuad(builder, stack, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, r, g, b, a);
        fillQuad(builder, stack, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, r, g, b, a);
    }

    public static void fillShadedBox(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, int color)
    {
        float alpha = Colors.getA(color);

        if (alpha <= 0F)
        {
            alpha = 1F;
        }

        float r = Colors.getR(color);
        float g = Colors.getG(color);
        float b = Colors.getB(color);
        float sXn = GizmoPalette.shadeFactor(-1F, 0F, 0F);
        float sXp = GizmoPalette.shadeFactor(1F, 0F, 0F);
        float sYn = GizmoPalette.shadeFactor(0F, -1F, 0F);
        float sYp = GizmoPalette.shadeFactor(0F, 1F, 0F);
        float sZn = GizmoPalette.shadeFactor(0F, 0F, -1F);
        float sZp = GizmoPalette.shadeFactor(0F, 0F, 1F);

        /* X faces */
        fillQuad(builder, stack, x1, y1, z2, x1, y2, z2, x1, y2, z1, x1, y1, z1, r * sXn, g * sXn, b * sXn, alpha);
        fillQuad(builder, stack, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, r * sXp, g * sXp, b * sXp, alpha);

        /* Y faces */
        fillQuad(builder, stack, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r * sYn, g * sYn, b * sYn, alpha);
        fillQuad(builder, stack, x2, y2, z1, x1, y2, z1, x1, y2, z2, x2, y2, z2, r * sYp, g * sYp, b * sYp, alpha);

        /* Z faces */
        fillQuad(builder, stack, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, r * sZn, g * sZn, b * sZn, alpha);
        fillQuad(builder, stack, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, r * sZp, g * sZp, b * sZp, alpha);
    }


    public static void fillCylinder(BufferBuilder builder, MatrixStack stack, Axis axis, float startOffset, float endOffset, float radius, int segments, int color)
    {
        fillCylinder(builder, stack, axis, startOffset, endOffset, radius, segments, color, true);
    }


    public static void fillCylinder(BufferBuilder builder, MatrixStack stack, Axis axis, float startOffset, float endOffset, float radius, int segments, int color, boolean shaded)
    {
        float alpha = Colors.getA(color);

        if (alpha <= 0F)
        {
            alpha = 1F;
        }

        float r = Colors.getR(color);
        float g = Colors.getG(color);
        float b = Colors.getB(color);

        stack.push();

        if (axis == Axis.X)
        {
            stack.multiply(RotationAxis.POSITIVE_Z.rotation(-MathUtils.PI / 2F));
        }
        else if (axis == Axis.Z)
        {
            stack.multiply(RotationAxis.POSITIVE_X.rotation(MathUtils.PI / 2F));
        }

        Matrix4f mat = stack.peek().getPositionMatrix();
        double step = Math.PI * 2D / (double) segments;

        for (int i = 0; i < segments; i++)
        {
            double a1 = step * i;
            double a2 = step * (i + 1);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            float c2 = (float) Math.cos(a2);
            float s2 = (float) Math.sin(a2);
            float nx = (float) Math.cos((a1 + a2) * 0.5D);
            float nz = (float) Math.sin((a1 + a2) * 0.5D);
            float shade = shaded ? GizmoPalette.shadeFactor(nx, 0F, nz) : 1F;
            float sr = r * shade;
            float sg = g * shade;
            float sb = b * shade;

            float x1 = c1 * radius;
            float z1 = s1 * radius;
            float x2 = c2 * radius;
            float z2 = s2 * radius;

            builder.vertex(mat, x1, startOffset, z1).color(sr, sg, sb, alpha);
            builder.vertex(mat, x1, endOffset, z1).color(sr, sg, sb, alpha);
            builder.vertex(mat, x2, endOffset, z2).color(sr, sg, sb, alpha);

            builder.vertex(mat, x1, startOffset, z1).color(sr, sg, sb, alpha);
            builder.vertex(mat, x2, endOffset, z2).color(sr, sg, sb, alpha);
            builder.vertex(mat, x2, startOffset, z2).color(sr, sg, sb, alpha);
        }

        stack.pop();
    }


    public static void fillCone(BufferBuilder builder, MatrixStack stack, Axis axis, float baseOffset, float length, float radius, int segments, int color)
    {
        fillCone(builder, stack, axis, baseOffset, length, radius, segments, color, true);
    }


    public static void fillCone(BufferBuilder builder, MatrixStack stack, Axis axis, float baseOffset, float length, float radius, int segments, int color, boolean shaded)
    {
        float alpha = Colors.getA(color);

        if (alpha <= 0F)
        {
            alpha = 1F;
        }

        float r = Colors.getR(color);
        float g = Colors.getG(color);
        float b = Colors.getB(color);
        float tipOffset = baseOffset + length;
        float capShade = shaded ? GizmoPalette.shadeFactor(0F, -1F, 0F) : 1F;

        stack.push();

        if (axis == Axis.X)
        {
            stack.multiply(RotationAxis.POSITIVE_Z.rotation(-MathUtils.PI / 2F));
        }
        else if (axis == Axis.Z)
        {
            stack.multiply(RotationAxis.POSITIVE_X.rotation(MathUtils.PI / 2F));
        }

        Matrix4f mat = stack.peek().getPositionMatrix();
        double step = Math.PI * 2D / (double) segments;

        for (int i = 0; i < segments; i++)
        {
            double a1 = step * i;
            double a2 = step * (i + 1);
            float x1 = (float) Math.cos(a1) * radius;
            float z1 = (float) Math.sin(a1) * radius;
            float x2 = (float) Math.cos(a2) * radius;
            float z2 = (float) Math.sin(a2) * radius;
            float mid = (float) ((a1 + a2) * 0.5D);
            float shade = shaded ? GizmoPalette.shadeFactor((float) Math.cos(mid) * 0.85F, 0.52F, (float) Math.sin(mid) * 0.85F) : 1F;

            /* Side triangle */
            builder.vertex(mat, 0F, tipOffset, 0F).color(r * shade, g * shade, b * shade, alpha);
            builder.vertex(mat, x2, baseOffset, z2).color(r * shade, g * shade, b * shade, alpha);
            builder.vertex(mat, x1, baseOffset, z1).color(r * shade, g * shade, b * shade, alpha);

            /* Base cap */
            builder.vertex(mat, 0F, baseOffset, 0F).color(r * capShade, g * capShade, b * capShade, alpha);
            builder.vertex(mat, x1, baseOffset, z1).color(r * capShade, g * capShade, b * capShade, alpha);
            builder.vertex(mat, x2, baseOffset, z2).color(r * capShade, g * capShade, b * capShade, alpha);
        }

        stack.pop();
    }


    public static void coolerAxes(MatrixStack stack, float axisSize, float axisOffset)
    {
        float scale = BBSSettings.axesScale.get();
        float thickness = BBSSettings.axesThickness.get();

        axisSize *= scale;
        axisOffset *= scale * thickness;


        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        fillBox(builder, stack, 0, -axisOffset, -axisOffset, axisSize, axisOffset, axisOffset, GizmoPalette.axisColor(Axis.X));
        fillBox(builder, stack, -axisOffset, 0, -axisOffset, axisOffset, axisSize, axisOffset, GizmoPalette.axisColor(Axis.Y));
        fillBox(builder, stack, -axisOffset, -axisOffset, 0, axisOffset, axisOffset, axisSize, GizmoPalette.axisColor(Axis.Z));
        fillBox(builder, stack, -axisOffset, -axisOffset, -axisOffset, axisOffset, axisOffset, axisOffset, Colors.WHITE);

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.disableDepthTest();

        { net.minecraft.client.render.BuiltBuffer __bbsBuilt = builder.endNullable(); if (__bbsBuilt != null) BufferRenderer.drawWithGlobalProgram(__bbsBuilt); }
    }

    public static void arc3D(BufferBuilder builder, MatrixStack stack, Axis axis, float radius, float thickness, int color)
    {
        arc3D(builder, stack, axis, radius, thickness, Colors.getR(color), Colors.getG(color), Colors.getB(color), 0F, 360F);
    }

    public static void arc3D(BufferBuilder builder, MatrixStack stack, Axis axis, float radius, float thickness, float r, float g, float b)
    {
        arc3D(builder, stack, axis, radius, thickness, r, g, b, 0F, 360F);
    }

    /**
     * Based on ElGatoPro300's code from BBS mod CML edition
     */
    public static void arc3D(BufferBuilder builder, MatrixStack stack, Axis axis, float radius, float thickness, float r, float g, float b, float startDeg, float sweepDeg)
    {
        arc3D(builder, stack, axis, radius, thickness, r, g, b, startDeg, sweepDeg, 64, 12);
    }

    /**
     * Tessellate an arc of a torus. The tube's cross-section circle is precomputed once and the
     * ring-angle trig lives outside the inner loop — the old shape recomputed both per quad,
     * which put ~18k trig calls into a single ring.
     */
    public static void arc3D(BufferBuilder builder, MatrixStack stack, Axis axis, float radius, float thickness, float r, float g, float b, float startDeg, float sweepDeg, int segU, int segV)
    {
        arc3D(builder, stack, axis, radius, thickness, r, g, b, startDeg, sweepDeg, segU, segV, 0F);
    }

    /** Tessellates an arc with its tube tapering to a point over taperDeg at either end. */
    public static void arc3D(BufferBuilder builder, MatrixStack stack, Axis axis, float radius, float thickness, float r, float g, float b, float startDeg, float sweepDeg, int segU, int segV, float taperDeg)
    {
        double u0 = Math.toRadians(startDeg);
        double uStep = Math.toRadians(sweepDeg / (double) segU);
        double vStep = Math.PI * 2D / (double) segV;

        stack.push();

        if (axis == Axis.X) stack.multiply(RotationAxis.POSITIVE_Z.rotation(MathUtils.PI / 2F));
        if (axis == Axis.Z) stack.multiply(RotationAxis.POSITIVE_X.rotation(MathUtils.PI / 2F));

        float tubeR = thickness * 0.5F;
        Matrix4f mat = stack.peek().getPositionMatrix();

        /* The tube cross-section: ring-of-the-tube radii and heights, shared by every u step. */
        double[] ringR = new double[segV + 1];
        float[] ringY = new float[segV + 1];

        for (int iv = 0; iv <= segV; iv++)
        {
            double v = vStep * iv;

            ringR[iv] = radius + tubeR * Math.cos(v);
            ringY[iv] = (float) (tubeR * Math.sin(v));
        }

        float taper = Math.min(taperDeg, Math.abs(sweepDeg) * 0.5F);
        float width2 = taper > 0F ? 0F : 1F;
        double cosU2 = Math.cos(u0);
        double sinU2 = Math.sin(u0);

        for (int iu = 0; iu < segU; iu++)
        {
            float width1 = width2;
            float endDistance = Math.abs(sweepDeg) * Math.min(iu + 1, segU - iu - 1) / segU;
            float t = taper > 0F ? Math.min(endDistance / taper, 1F) : 1F;

            width2 = t * t * (3F - 2F * t);

            double cosU1 = cosU2;
            double sinU1 = sinU2;
            double u2 = u0 + uStep * (iu + 1);

            cosU2 = Math.cos(u2);
            sinU2 = Math.sin(u2);

            for (int iv = 0; iv < segV; iv++)
            {
                double r1 = ringR[iv];
                double r2 = ringR[iv + 1];
                float y1 = ringY[iv];
                float y2 = ringY[iv + 1];

                double r11 = radius + (r1 - radius) * width1;
                double r12 = radius + (r2 - radius) * width1;
                double r21 = radius + (r1 - radius) * width2;
                double r22 = radius + (r2 - radius) * width2;

                float x11 = (float) (r11 * cosU1);
                float z11 = (float) (r11 * sinU1);

                float x12 = (float) (r12 * cosU1);
                float z12 = (float) (r12 * sinU1);

                float x21 = (float) (r21 * cosU2);
                float z21 = (float) (r21 * sinU2);

                float x22 = (float) (r22 * cosU2);
                float z22 = (float) (r22 * sinU2);

                builder.vertex(mat, x11, y1 * width1, z11).color(r, g, b, 1F);
                builder.vertex(mat, x12, y2 * width1, z12).color(r, g, b, 1F);
                builder.vertex(mat, x22, y2 * width2, z22).color(r, g, b, 1F);

                builder.vertex(mat, x11, y1 * width1, z11).color(r, g, b, 1F);
                builder.vertex(mat, x22, y2 * width2, z22).color(r, g, b, 1F);
                builder.vertex(mat, x21, y1 * width2, z21).color(r, g, b, 1F);
            }
        }

        stack.pop();
    }

    public static void sphere(BufferBuilder builder, MatrixStack stack, float radius, int rings, int sectors, float r, float g, float b, float a)
    {
        float constR = 1.0F / (float) (rings - 1);
        float constS = 1.0F / (float) (sectors - 1);
        
        Matrix4f mat = stack.peek().getPositionMatrix();
        
        for (int i = 0; i < rings - 1; i++)
        {
            for (int j = 0; j < sectors - 1; j++)
            {
                float y0 = (float) Math.sin(-Math.PI / 2 + Math.PI * i * constR);
                float x0 = (float) Math.cos(2 * Math.PI * j * constS) * (float) Math.sin(Math.PI * i * constR);
                float z0 = (float) Math.sin(2 * Math.PI * j * constS) * (float) Math.sin(Math.PI * i * constR);
                
                float y1 = (float) Math.sin(-Math.PI / 2 + Math.PI * (i + 1) * constR);
                float x1 = (float) Math.cos(2 * Math.PI * j * constS) * (float) Math.sin(Math.PI * (i + 1) * constR);
                float z1 = (float) Math.sin(2 * Math.PI * j * constS) * (float) Math.sin(Math.PI * (i + 1) * constR);
                
                float y2 = (float) Math.sin(-Math.PI / 2 + Math.PI * (i + 1) * constR);
                float x2 = (float) Math.cos(2 * Math.PI * (j + 1) * constS) * (float) Math.sin(Math.PI * (i + 1) * constR);
                float z2 = (float) Math.sin(2 * Math.PI * (j + 1) * constS) * (float) Math.sin(Math.PI * (i + 1) * constR);
                
                float y3 = (float) Math.sin(-Math.PI / 2 + Math.PI * i * constR);
                float x3 = (float) Math.cos(2 * Math.PI * (j + 1) * constS) * (float) Math.sin(Math.PI * i * constR);
                float z3 = (float) Math.sin(2 * Math.PI * (j + 1) * constS) * (float) Math.sin(Math.PI * i * constR);
                
                builder.vertex(mat, x0 * radius, y0 * radius, z0 * radius).color(r, g, b, a);
                builder.vertex(mat, x1 * radius, y1 * radius, z1 * radius).color(r, g, b, a);
                builder.vertex(mat, x2 * radius, y2 * radius, z2 * radius).color(r, g, b, a);
                
                builder.vertex(mat, x0 * radius, y0 * radius, z0 * radius).color(r, g, b, a);
                builder.vertex(mat, x2 * radius, y2 * radius, z2 * radius).color(r, g, b, a);
                builder.vertex(mat, x3 * radius, y3 * radius, z3 * radius).color(r, g, b, a);
            }
        }
    }
}
