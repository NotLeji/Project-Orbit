package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.vfx.CurvePoint;
import mchorse.bbs_mod.forms.vfx.CurvePointList;
import mchorse.bbs_mod.forms.vfx.CurveSpline;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import net.minecraft.block.Blocks;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A 3D curve form: an editable Catmull-Rom spline through user-placed control points, rendered in the
 * world as a coloured line, a solid extruded tube, or a swept block.
 */
public class CurveForm extends Form
{
    public final ValuePose pose = new ValuePose("pose", new Pose());
    public final CurvePointList points = new CurvePointList("points");
    public final ValueColor color = new ValueColor("color", new Color(1F, 1F, 0F, 1F));
    public final ValueFloat width = new ValueFloat("width", 1F, 0.001F, Float.POSITIVE_INFINITY);
    public final ValueBoolean closed = new ValueBoolean("closed", false);
    public final ValueInt resolution = new ValueInt("resolution", 16, 1, 256);

    public final ValueBoolean extrudeSolid = new ValueBoolean("extrude_solid", false);
    public final ValueBoolean extrudeBlocks = new ValueBoolean("extrude_blocks", false);
    public final ValueBlockState extrudeBlock = new ValueBlockState("extrude_block");
    public final ValueFloat extrudeSpacing = new ValueFloat("extrude_spacing", 1F, 0.05F, Float.POSITIVE_INFINITY);
    public final ValueFloat extrudeScale = new ValueFloat("extrude_scale", 1F, 0.01F, Float.POSITIVE_INFINITY);
    public final ValueBoolean extrudeAlign = new ValueBoolean("extrude_align", true);
    public final ValueBoolean extrudeConnect = new ValueBoolean("extrude_connect", true);

    public final ValueBoolean taperEnabled = new ValueBoolean("taper_enabled", false);
    public final ValueFloat taperStart = new ValueFloat("taper_start", 1F, 0F, 1F);
    public final ValueFloat taperEnd = new ValueFloat("taper_end", 0F, 0F, 1F);
    public final ValueInt taperCurve = new ValueInt("taper_curve", 0, 0, 3);

    public final ValueFloat trimStart = new ValueFloat("trim_start", 0F, 0F, 1F);
    public final ValueFloat trimEnd = new ValueFloat("trim_end", 1F, 0F, 1F);


    private static float taperEase(float t, int mode)
    {
        return switch (mode)
        {
            case 1 -> t * t;
            case 2 -> 1F - (1F - t) * (1F - t);
            case 3 -> t * t * (3F - 2F * t);
            default -> t;
        };
    }


    public CurveForm()
    {
        super();

        this.add(this.pose);
        this.add(this.points);
        this.add(this.color);
        this.add(this.width);
        this.add(this.closed);
        this.add(this.resolution);
        this.add(this.extrudeSolid);
        this.add(this.extrudeBlocks);
        this.add(this.extrudeBlock);
        this.add(this.extrudeSpacing);
        this.add(this.extrudeScale);
        this.add(this.extrudeAlign);
        this.add(this.extrudeConnect);
        this.add(this.taperEnabled);
        this.add(this.taperStart);
        this.add(this.taperEnd);
        this.add(this.taperCurve);
        this.add(this.trimStart);
        this.add(this.trimEnd);

        this.extrudeBlock.set(Blocks.GRASS_BLOCK.getDefaultState());

        /* Starting preset: a 3-point arc so a fresh curve has visible geometry and preview. */
        this.addPoint(-1F, 0F, 0F, 0.2F);
        this.addPoint(0F, 0.6F, 0F, 0.2F);
        this.addPoint(1F, 0F, 0F, 0.2F);
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "3d curve";
    }


    @Override
    public String getFormId()
    {
        return "3d curve";
    }


    public CurvePoint addPoint(float x, float y, float z, float width)
    {
        String bone = this.freshBoneName();
        CurvePoint point = this.points.addRaw(bone, width);
        PoseTransform transform = new PoseTransform();

        transform.translate.set(x, y, z);
        this.pose.get().transforms.put(bone, transform);

        return point;
    }


    public void removePoint(int index)
    {
        List<CurvePoint> pts = this.points.getAllTyped();

        if (index < 0 || index >= pts.size())
        {
            return;
        }

        this.pose.get().transforms.remove(pts.get(index).bone.get());
        this.points.removeAt(index);
    }


    public Vector3f pointPosition(CurvePoint point)
    {
        PoseTransform transform = this.pose.get().transforms.get(point.bone.get());

        return transform == null ? new Vector3f() : new Vector3f(transform.translate);
    }


    public void setPointPosition(CurvePoint point, float x, float y, float z)
    {
        this.ensureBone(point).translate.set(x, y, z);
    }


    public Vector3f pointRotation(CurvePoint point)
    {
        PoseTransform transform = this.pose.get().transforms.get(point.bone.get());

        return transform == null ? new Vector3f() : new Vector3f(transform.rotate);
    }


    public void setPointRotation(CurvePoint point, float x, float y, float z)
    {
        this.ensureBone(point).rotate.set(x, y, z);
    }


    public PoseTransform pointTransformOf(CurvePoint point)
    {
        return this.ensureBone(point);
    }


    private PoseTransform ensureBone(CurvePoint point)
    {
        PoseTransform transform = this.pose.get().transforms.get(point.bone.get());

        if (transform == null)
        {
            transform = new PoseTransform();
            this.pose.get().transforms.put(point.bone.get(), transform);
        }

        return transform;
    }


    private String freshBoneName()
    {
        Set<String> used = new HashSet<>();

        for (CurvePoint point : this.points.getAllTyped())
        {
            used.add(point.bone.get());
        }

        int i = 0;

        while (used.contains("point_" + i))
        {
            i++;
        }

        return "point_" + i;
    }


    public List<Vector3f> controlPoints()
    {
        List<Vector3f> out = new ArrayList<>();

        for (CurvePoint point : this.points.getAllTyped())
        {
            out.add(this.pointPosition(point));
        }

        return out;
    }


    public float[] controlWidths()
    {
        List<CurvePoint> pts = this.points.getAllTyped();
        float[] widths = new float[pts.size()];

        for (int i = 0; i < pts.size(); i++)
        {
            widths[i] = pts.get(i).width.get();
        }

        return widths;
    }


    public List<String> boneNames()
    {
        List<String> bones = new ArrayList<>();

        for (CurvePoint point : this.points.getAllTyped())
        {
            bones.add(point.bone.get());
        }

        return bones;
    }


    public Vector3f rotationAt(float t)
    {
        List<CurvePoint> pts = this.points.getAllTyped();

        if (pts.isEmpty())
        {
            return new Vector3f();
        }

        if (pts.size() == 1)
        {
            return this.pointRotation(pts.get(0));
        }

        float clamped = Math.max(0F, Math.min(1F, t));
        float scaled = clamped * (pts.size() - 1);
        int i = Math.min(pts.size() - 2, (int) Math.floor(scaled));
        float f = scaled - i;

        return this.pointRotation(pts.get(i)).lerp(this.pointRotation(pts.get(i + 1)), f);
    }


    public void arcPoint(float f, Vector3f outPos, Vector3f outTangent)
    {
        CurveSpline.arcPoint(this.controlPoints(), this.resolution.get(), this.closed.get(), f, outPos, outTangent);
    }


    public List<CurveSpline.Sample> sample()
    {
        List<CurveSpline.Sample> samples = CurveSpline.build(
            this.controlPoints(), this.controlWidths(), this.resolution.get(), this.closed.get());

        if (this.taperEnabled.get())
        {
            int n = samples.size();

            for (int i = 0; i < n; i++)
            {
                float t = n > 1 ? i / (float) (n - 1) : 0F;

                samples.get(i).width *= this.taperFactor(t);
            }
        }

        return samples;
    }


    public List<CurveSpline.Sample> sampleRendered()
    {
        return CurveSpline.trim(this.sample(), this.trimStart.get(), this.trimEnd.get());
    }


    private float taperFactor(float t)
    {
        float s = this.taperStart.get();
        float e = this.taperEnd.get();

        return s + (e - s) * taperEase(Math.max(0F, Math.min(1F, t)), this.taperCurve.get());
    }
}
