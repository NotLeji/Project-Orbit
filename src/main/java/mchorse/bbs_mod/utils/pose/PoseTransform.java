package mchorse.bbs_mod.utils.pose;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.colors.OverlayBlend;
import mchorse.bbs_mod.utils.interps.AutoBezier;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.vfx.forms.IBlendBone;
import mchorse.bbs_mod.vfx.forms.ISmearBone;

public class PoseTransform extends Transform implements IBlendBone, ISmearBone
{
    private static PoseTransform DEFAULT = new PoseTransform();

    public float fix;
    public boolean visible = true;
    public final Color color = new Color().set(Colors.WHITE);
    /* Color overlay for the bone (RGB = color, A = strength); neutral at zero strength. */
    public final Color overlay = new Color(1F, 1F, 1F, 0F);
    public float lighting;

    private int blendMode;
    private float blendFactor = 1F;

    private float smearX;
    private float smearY;
    private float smearZ;
    private float smearCount;
    private float smearFalloff;
    private float smearDissolve;
    private float smearManual;
    private float smearArc;
    private float smearTime;
    private float smearStretch;
    private float smearDensity;
    private float smearOpacity;
    private float smearLines;
    private float smearLinesCount;
    private float smearLinesWidth;
    private float smearLinesSpread;
    private float smearLinesOffsetX;
    private float smearLinesOffsetY;
    private float smearLinesOffsetZ;
    private float smearLinesTexture;

    @Override
    public void identity()
    {
        super.identity();

        this.fix = 0F;
        this.visible = true;
        this.color.set(Colors.WHITE);
        this.overlay.set(1F, 1F, 1F, 0F);
        this.lighting = 0F;
        this.blendMode = 0;
        this.blendFactor = 1F;
        this.resetSmearFields();
    }


    private void resetSmearFields()
    {
        this.smearX = 0F;
        this.smearY = 0F;
        this.smearZ = 0F;
        this.smearCount = 0F;
        this.smearFalloff = 0F;
        this.smearDissolve = 0F;
        this.smearManual = 0F;
        this.smearArc = 0F;
        this.smearTime = 0F;
        this.smearStretch = 0F;
        this.smearDensity = 0F;
        this.smearOpacity = 0F;
        this.smearLines = 0F;
        this.smearLinesCount = 0F;
        this.smearLinesWidth = 0F;
        this.smearLinesSpread = 0F;
        this.smearLinesOffsetX = 0F;
        this.smearLinesOffsetY = 0F;
        this.smearLinesOffsetZ = 0F;
        this.smearLinesTexture = 0F;
    }


    private void stepSmearFrom(ISmearBone o)
    {
        this.smearX = o.vfxSmearX();
        this.smearY = o.vfxSmearY();
        this.smearZ = o.vfxSmearZ();
        this.smearCount = o.vfxSmearCount();
        this.smearFalloff = o.vfxSmearFalloff();
        this.smearDissolve = o.vfxSmearDissolve();
        this.smearManual = o.vfxSmearManual();
        this.smearArc = o.vfxSmearArc();
        this.smearTime = o.vfxSmearTime();
        this.smearStretch = o.vfxSmearStretch();
        this.smearDensity = o.vfxSmearDensity();
        this.smearOpacity = o.vfxSmearOpacity();
        this.smearLines = o.vfxSmearLines();
        this.smearLinesCount = o.vfxSmearLinesCount();
        this.smearLinesWidth = o.vfxSmearLinesWidth();
        this.smearLinesSpread = o.vfxSmearLinesSpread();
        this.smearLinesOffsetX = o.vfxSmearLinesOffsetX();
        this.smearLinesOffsetY = o.vfxSmearLinesOffsetY();
        this.smearLinesOffsetZ = o.vfxSmearLinesOffsetZ();
        this.smearLinesTexture = o.vfxSmearLinesTexture();
    }

    @Override
    public void lerp(Transform transform, float a)
    {
        if (transform instanceof PoseTransform pose)
        {
            if (a >= 1F)
            {
                this.visible = pose.visible;
            }

            this.fix = Lerps.lerp(this.fix, pose.fix, a);

            this.color.r = Lerps.lerp(this.color.r, pose.color.r, a);
            this.color.g = Lerps.lerp(this.color.g, pose.color.g, a);
            this.color.b = Lerps.lerp(this.color.b, pose.color.b, a);
            this.color.a = Lerps.lerp(this.color.a, pose.color.a, a);

            this.overlay.r = Lerps.lerp(this.overlay.r, pose.overlay.r, a);
            this.overlay.g = Lerps.lerp(this.overlay.g, pose.overlay.g, a);
            this.overlay.b = Lerps.lerp(this.overlay.b, pose.overlay.b, a);
            this.overlay.a = Lerps.lerp(this.overlay.a, pose.overlay.a, a);

            this.lighting = Lerps.lerp(this.lighting, pose.lighting, a);
            this.blendMode = a < 1F ? this.blendMode : pose.blendMode;
            this.blendFactor = Lerps.lerp(this.blendFactor, pose.blendFactor, a);

            if (a >= 0.5F)
            {
                this.stepSmearFrom(pose);
            }
        }

        super.lerp(transform, a);
    }

    @Override
    public void lerp(Transform preA, Transform a, Transform b, Transform postB, IInterp interp, float x)
    {
        super.lerp(preA, a, b, postB, interp, x);

        if (preA instanceof PoseTransform preA1)
        {
            PoseTransform a1 = (PoseTransform) a;
            PoseTransform b1 = (PoseTransform) b;
            PoseTransform postB1 = (PoseTransform) postB;

            this.visible = x < 1F ? a1.visible : b1.visible;
            this.fix = (float) interp.interpolate(IInterp.context.set(preA1.fix, a1.fix, b1.fix, postB1.fix, x));

            this.color.set(
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.r, a1.color.r, b1.color.r, postB1.color.r, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.g, a1.color.g, b1.color.g, postB1.color.g, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.b, a1.color.b, b1.color.b, postB1.color.b, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.a, a1.color.a, b1.color.a, postB1.color.a, x)), 0F, 1F)
            );

            this.overlay.set(
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.overlay.r, a1.overlay.r, b1.overlay.r, postB1.overlay.r, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.overlay.g, a1.overlay.g, b1.overlay.g, postB1.overlay.g, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.overlay.b, a1.overlay.b, b1.overlay.b, postB1.overlay.b, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.overlay.a, a1.overlay.a, b1.overlay.a, postB1.overlay.a, x)), 0F, 1F)
            );

            this.lighting = (float) interp.interpolate(IInterp.context.set(preA1.lighting, a1.lighting, b1.lighting, postB1.lighting, x));
            this.blendMode = a1.blendMode;
            this.blendFactor = (float) interp.interpolate(IInterp.context.set(a1.blendFactor, a1.blendFactor, b1.blendFactor, b1.blendFactor, x));
            this.stepSmearFrom(a1);
        }
    }

    @Override
    public void autoLerp(Transform preA, Transform a, Transform b, Transform postB, float pt, float at, float bt, float qt, boolean clamped, float x)
    {
        super.autoLerp(preA, a, b, postB, pt, at, bt, qt, clamped, x);

        if (preA instanceof PoseTransform preA1)
        {
            PoseTransform a1 = (PoseTransform) a;
            PoseTransform b1 = (PoseTransform) b;
            PoseTransform postB1 = (PoseTransform) postB;

            this.visible = x < 1F ? a1.visible : b1.visible;
            this.fix = (float) AutoBezier.get(preA1.fix, a1.fix, b1.fix, postB1.fix, pt, at, bt, qt, clamped, x);

            this.color.set(
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.r, a1.color.r, b1.color.r, postB1.color.r, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.g, a1.color.g, b1.color.g, postB1.color.g, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.b, a1.color.b, b1.color.b, postB1.color.b, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.a, a1.color.a, b1.color.a, postB1.color.a, pt, at, bt, qt, clamped, x), 0F, 1F)
            );

            this.overlay.set(
                (float) MathUtils.clamp(AutoBezier.get(preA1.overlay.r, a1.overlay.r, b1.overlay.r, postB1.overlay.r, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.overlay.g, a1.overlay.g, b1.overlay.g, postB1.overlay.g, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.overlay.b, a1.overlay.b, b1.overlay.b, postB1.overlay.b, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.overlay.a, a1.overlay.a, b1.overlay.a, postB1.overlay.a, pt, at, bt, qt, clamped, x), 0F, 1F)
            );

            this.lighting = (float) AutoBezier.get(preA1.lighting, a1.lighting, b1.lighting, postB1.lighting, pt, at, bt, qt, clamped, x);
            this.blendMode = a1.blendMode;
            this.blendFactor = Lerps.lerp(a1.blendFactor, b1.blendFactor, x);
            this.stepSmearFrom(a1);
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        boolean result = super.equals(obj);

        if (obj instanceof PoseTransform poseTransform)
        {
            result = result && this.fix == poseTransform.fix;
            result = result && this.visible == poseTransform.visible;
            result = result && this.color.equals(poseTransform.color);
            result = result && this.overlay.equals(poseTransform.overlay);
            result = result && this.lighting == poseTransform.lighting;
            result = result && this.blendMode == poseTransform.blendMode;
            result = result && this.blendFactor == poseTransform.blendFactor;
            result = result && this.smearEquals(poseTransform);
        }

        return result;
    }

    @Override
    public int contentHash()
    {
        int hash = super.contentHash();

        hash = 31 * hash + Float.floatToIntBits(this.fix);
        hash = 31 * hash + Boolean.hashCode(this.visible);
        hash = 31 * hash + this.color.getARGBColor();
        hash = 31 * hash + this.overlay.getARGBColor();
        hash = 31 * hash + Float.floatToIntBits(this.lighting);

        return hash;
    }

    @Override
    public Transform copy()
    {
        PoseTransform transform = new PoseTransform();

        transform.copy(this);

        return transform;
    }

    @Override
    public void copy(Transform transform)
    {
        if (transform instanceof PoseTransform poseTransform)
        {
            this.fix = poseTransform.fix;
            this.visible = poseTransform.visible;
            this.color.copy(poseTransform.color);
            this.overlay.copy(poseTransform.overlay);
            this.lighting = poseTransform.lighting;
            this.blendMode = poseTransform.blendMode;
            this.blendFactor = poseTransform.blendFactor;
            this.stepSmearFrom(poseTransform);
        }

        super.copy(transform);
    }

    @Override
    public void add(Transform transform)
    {
        super.add(transform);

        if (transform instanceof PoseTransform pose)
        {
            this.fix += pose.fix;
            this.visible &= pose.visible;
            this.color.mul(pose.color);
            OverlayBlend.stack(this.overlay, pose.overlay);
            this.lighting += pose.lighting;
            this.addSmearFrom(pose);
        }
    }

    @Override
    public void toData(MapType data)
    {
        super.toData(data);

        data.putFloat("fix", this.fix);
        data.putBool("visible", this.visible);
        data.putInt("color", this.color.getARGBColor());
        data.putInt("overlay", this.overlay.getARGBColor());
        data.putFloat("lighting", this.lighting);

        if (this.blendMode != 0 || this.blendFactor != 1F)
        {
            data.putInt("xavin_blend_mode", this.blendMode);
            data.putFloat("xavin_blend_factor", this.blendFactor);
        }

        this.writeSmearData(data);
    }

    @Override
    public void fromData(MapType data)
    {
        super.fromData(data);

        this.fix = data.getFloat("fix");
        this.visible = data.getBool("visible", true);
        this.color.set(data.getInt("color", Colors.WHITE));
        this.overlay.set(data.getInt("overlay", 0x00ffffff));
        this.lighting = data.getFloat("lighting");
        this.blendMode = data.has("xavin_blend_mode") ? data.getInt("xavin_blend_mode") : 0;
        this.blendFactor = data.has("xavin_blend_factor") ? data.getFloat("xavin_blend_factor") : 1F;
        this.readSmearData(data);
    }

    @Override
    public boolean isDefault()
    {
        return this.equals(DEFAULT);
    }


    private boolean smearEquals(PoseTransform o)
    {
        return this.smearX == o.smearX && this.smearY == o.smearY && this.smearZ == o.smearZ
            && this.smearCount == o.smearCount && this.smearFalloff == o.smearFalloff
            && this.smearDissolve == o.smearDissolve && this.smearManual == o.smearManual
            && this.smearArc == o.smearArc && this.smearTime == o.smearTime
            && this.smearStretch == o.smearStretch && this.smearDensity == o.smearDensity
            && this.smearOpacity == o.smearOpacity && this.smearLines == o.smearLines
            && this.smearLinesCount == o.smearLinesCount && this.smearLinesWidth == o.smearLinesWidth
            && this.smearLinesSpread == o.smearLinesSpread
            && this.smearLinesOffsetX == o.smearLinesOffsetX
            && this.smearLinesOffsetY == o.smearLinesOffsetY
            && this.smearLinesOffsetZ == o.smearLinesOffsetZ
            && this.smearLinesTexture == o.smearLinesTexture;
    }


    private void addSmearFrom(ISmearBone o)
    {
        this.smearX += o.vfxSmearX();
        this.smearY += o.vfxSmearY();
        this.smearZ += o.vfxSmearZ();
        this.smearCount += o.vfxSmearCount();
        this.smearFalloff += o.vfxSmearFalloff();
        this.smearDissolve += o.vfxSmearDissolve();
        this.smearManual += o.vfxSmearManual();
        this.smearArc += o.vfxSmearArc();
        this.smearTime += o.vfxSmearTime();
        this.smearStretch += o.vfxSmearStretch();
        this.smearDensity += o.vfxSmearDensity();
        this.smearOpacity += o.vfxSmearOpacity();
        this.smearLines += o.vfxSmearLines();
        this.smearLinesCount += o.vfxSmearLinesCount();
        this.smearLinesWidth += o.vfxSmearLinesWidth();
        this.smearLinesSpread += o.vfxSmearLinesSpread();
        this.smearLinesOffsetX += o.vfxSmearLinesOffsetX();
        this.smearLinesOffsetY += o.vfxSmearLinesOffsetY();
        this.smearLinesOffsetZ += o.vfxSmearLinesOffsetZ();
        this.smearLinesTexture += o.vfxSmearLinesTexture();
    }


    private void writeSmearData(MapType data)
    {
        if (this.smearX == 0F && this.smearY == 0F && this.smearZ == 0F
            && this.smearCount == 0F && this.smearFalloff == 0F && this.smearDissolve == 0F
            && this.smearManual == 0F && this.smearArc == 0F && this.smearTime == 0F
            && this.smearStretch == 0F && this.smearDensity == 0F && this.smearOpacity == 0F
            && this.smearLines == 0F && this.smearLinesCount == 0F && this.smearLinesWidth == 0F
            && this.smearLinesSpread == 0F && this.smearLinesOffsetX == 0F
            && this.smearLinesOffsetY == 0F && this.smearLinesOffsetZ == 0F
            && this.smearLinesTexture == 0F)
        {
            return;
        }

        data.putFloat("xavin_smear_x", this.smearX);
        data.putFloat("xavin_smear_y", this.smearY);
        data.putFloat("xavin_smear_z", this.smearZ);
        data.putFloat("xavin_smear_count", this.smearCount);
        data.putFloat("xavin_smear_falloff", this.smearFalloff);
        data.putFloat("xavin_smear_dissolve", this.smearDissolve);
        data.putFloat("xavin_smear_manual", this.smearManual);
        data.putFloat("xavin_smear_arc", this.smearArc);
        data.putFloat("xavin_smear_time", this.smearTime);
        data.putFloat("xavin_smear_stretch", this.smearStretch);
        data.putFloat("xavin_smear_density", this.smearDensity);
        data.putFloat("xavin_smear_opacity", this.smearOpacity);
        data.putFloat("xavin_smear_lines", this.smearLines);
        data.putFloat("xavin_smear_lines_count", this.smearLinesCount);
        data.putFloat("xavin_smear_lines_width", this.smearLinesWidth);
        data.putFloat("xavin_smear_lines_spread", this.smearLinesSpread);
        data.putFloat("xavin_smear_lines_ox", this.smearLinesOffsetX);
        data.putFloat("xavin_smear_lines_oy", this.smearLinesOffsetY);
        data.putFloat("xavin_smear_lines_oz", this.smearLinesOffsetZ);
        data.putFloat("xavin_smear_lines_texture", this.smearLinesTexture);
    }


    private void readSmearData(MapType data)
    {
        this.smearX = data.getFloat("xavin_smear_x");
        this.smearY = data.getFloat("xavin_smear_y");
        this.smearZ = data.getFloat("xavin_smear_z");
        this.smearCount = data.getFloat("xavin_smear_count");
        this.smearFalloff = data.getFloat("xavin_smear_falloff");
        this.smearDissolve = data.getFloat("xavin_smear_dissolve");
        this.smearManual = data.getFloat("xavin_smear_manual");
        this.smearArc = data.getFloat("xavin_smear_arc");
        this.smearTime = data.getFloat("xavin_smear_time");
        this.smearStretch = data.getFloat("xavin_smear_stretch");
        this.smearDensity = data.getFloat("xavin_smear_density");
        this.smearOpacity = data.getFloat("xavin_smear_opacity");
        this.smearLines = data.getFloat("xavin_smear_lines");
        this.smearLinesCount = data.getFloat("xavin_smear_lines_count");
        this.smearLinesWidth = data.getFloat("xavin_smear_lines_width");
        this.smearLinesSpread = data.getFloat("xavin_smear_lines_spread");
        this.smearLinesOffsetX = data.getFloat("xavin_smear_lines_ox");
        this.smearLinesOffsetY = data.getFloat("xavin_smear_lines_oy");
        this.smearLinesOffsetZ = data.getFloat("xavin_smear_lines_oz");
        this.smearLinesTexture = data.getFloat("xavin_smear_lines_texture");
    }


    @Override public int vfxBlendMode() { return this.blendMode; }
    @Override public void vfxSetBlendMode(int mode) { this.blendMode = mode; }
    @Override public float vfxBlendFactor() { return this.blendFactor; }
    @Override public void vfxSetBlendFactor(float factor) { this.blendFactor = factor; }

    @Override public float vfxSmearX() { return this.smearX; }
    @Override public float vfxSmearY() { return this.smearY; }
    @Override public float vfxSmearZ() { return this.smearZ; }
    @Override public void vfxSetSmear(float x, float y, float z) { this.smearX = x; this.smearY = y; this.smearZ = z; }
    @Override public float vfxSmearCount() { return this.smearCount; }
    @Override public void vfxSetSmearCount(float count) { this.smearCount = count; }
    @Override public float vfxSmearFalloff() { return this.smearFalloff; }
    @Override public void vfxSetSmearFalloff(float falloff) { this.smearFalloff = falloff; }
    @Override public float vfxSmearDissolve() { return this.smearDissolve; }
    @Override public void vfxSetSmearDissolve(float dissolve) { this.smearDissolve = dissolve; }
    @Override public float vfxSmearManual() { return this.smearManual; }
    @Override public void vfxSetSmearManual(float manual) { this.smearManual = manual; }
    @Override public float vfxSmearArc() { return this.smearArc; }
    @Override public void vfxSetSmearArc(float arc) { this.smearArc = arc; }
    @Override public float vfxSmearTime() { return this.smearTime; }
    @Override public void vfxSetSmearTime(float time) { this.smearTime = time; }
    @Override public float vfxSmearStretch() { return this.smearStretch; }
    @Override public void vfxSetSmearStretch(float stretch) { this.smearStretch = stretch; }
    @Override public float vfxSmearDensity() { return this.smearDensity; }
    @Override public void vfxSetSmearDensity(float density) { this.smearDensity = density; }
    @Override public float vfxSmearOpacity() { return this.smearOpacity; }
    @Override public void vfxSetSmearOpacity(float opacity) { this.smearOpacity = opacity; }
    @Override public float vfxSmearLines() { return this.smearLines; }
    @Override public void vfxSetSmearLines(float lines) { this.smearLines = lines; }
    @Override public float vfxSmearLinesCount() { return this.smearLinesCount; }
    @Override public void vfxSetSmearLinesCount(float count) { this.smearLinesCount = count; }
    @Override public float vfxSmearLinesWidth() { return this.smearLinesWidth; }
    @Override public void vfxSetSmearLinesWidth(float width) { this.smearLinesWidth = width; }
    @Override public float vfxSmearLinesSpread() { return this.smearLinesSpread; }
    @Override public void vfxSetSmearLinesSpread(float spread) { this.smearLinesSpread = spread; }
    @Override public float vfxSmearLinesOffsetX() { return this.smearLinesOffsetX; }
    @Override public float vfxSmearLinesOffsetY() { return this.smearLinesOffsetY; }
    @Override public float vfxSmearLinesOffsetZ() { return this.smearLinesOffsetZ; }
    @Override public void vfxSetSmearLinesOffset(float x, float y, float z) { this.smearLinesOffsetX = x; this.smearLinesOffsetY = y; this.smearLinesOffsetZ = z; }
    @Override public float vfxSmearLinesTexture() { return this.smearLinesTexture; }
    @Override public void vfxSetSmearLinesTexture(float texture) { this.smearLinesTexture = texture; }
}
