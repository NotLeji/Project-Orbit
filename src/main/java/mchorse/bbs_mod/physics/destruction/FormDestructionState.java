package mchorse.bbs_mod.physics.destruction;

import mchorse.bbs_mod.physics.engine.PhysicsCache;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.BitSet;
import java.util.List;

/**
 * Runtime pose cache for live ProjectScene physics destruction on non-Structure forms.
 * Piece poses are recorded in scene coordinates and transformed into form-local space on draw.
 */
public final class FormDestructionState
{
    public static final float AUTH_INTACT = 1F;
    public static final float AUTH_DETACHED = 0F;
    public static final float AUTH_SHATTERED = -1F;

    public final FormDestructionConfig.SubMode subMode;
    public final List<String> pieceLabels;
    public final Vector3f[] restCentroids;
    private final Vector3f[] previous;
    private final Vector3f[] current;
    private final Quaternionf[] previousRotation;
    private final Quaternionf[] currentRotation;
    private final BitSet detached = new BitSet();
    private final BitSet shattered = new BitSet();
    private final Matrix4f inverse = new Matrix4f();
    private final Vector3f position = new Vector3f();
    private final Quaternionf rotation = new Quaternionf();
    private boolean recorded;
    private Object meshHandle;


    public FormDestructionState(FormDestructionConfig.SubMode subMode, List<String> pieceLabels, Vector3f[] restCentroids)
    {
        int count = pieceLabels.size();

        this.subMode = subMode;
        this.pieceLabels = List.copyOf(pieceLabels);
        this.restCentroids = new Vector3f[count];
        this.previous = new Vector3f[count];
        this.current = new Vector3f[count];
        this.previousRotation = new Quaternionf[count];
        this.currentRotation = new Quaternionf[count];

        for (int i = 0; i < count; i++)
        {
            this.restCentroids[i] = restCentroids != null && i < restCentroids.length ? new Vector3f(restCentroids[i]) : new Vector3f();
            this.previous[i] = new Vector3f();
            this.current[i] = new Vector3f();
            this.previousRotation[i] = new Quaternionf();
            this.currentRotation[i] = new Quaternionf();
        }
    }


    public Object getMeshHandle()
    {
        return this.meshHandle;
    }


    public void setMeshHandle(Object meshHandle)
    {
        this.meshHandle = meshHandle;
    }


    public void read(PhysicsCache cache, int[] channels, int tick, boolean teleport)
    {
        boolean first = teleport || !this.recorded;

        this.detached.clear();
        this.shattered.clear();

        for (int i = 0; i < channels.length; i++)
        {
            this.previous[i].set(this.current[i]);
            this.previousRotation[i].set(this.currentRotation[i]);

            if (!cache.read(tick, channels[i], this.current[i], this.currentRotation[i]))
            {
                this.clear();

                return;
            }

            if (first)
            {
                this.previous[i].set(this.current[i]);
                this.previousRotation[i].set(this.currentRotation[i]);
            }

            float auth = cache.readAuthority(tick, channels[i]);

            if (auth <= AUTH_SHATTERED + 0.25F)
            {
                this.shattered.set(i);
            }
            else if (auth <= AUTH_DETACHED + 0.25F)
            {
                this.detached.set(i);
            }
        }

        this.recorded = true;
    }


    public void clear()
    {
        this.recorded = false;
        this.detached.clear();
        this.shattered.clear();
    }


    public boolean isRecorded()
    {
        return this.recorded;
    }


    public boolean isActive()
    {
        return this.recorded && (!this.detached.isEmpty() || !this.shattered.isEmpty() || this.subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER);
    }


    public boolean isBroken()
    {
        return this.recorded && (!this.detached.isEmpty() || !this.shattered.isEmpty());
    }


    public boolean isDetached(int index)
    {
        return this.detached.get(index);
    }


    public boolean isShattered(int index)
    {
        return this.shattered.get(index);
    }


    public BitSet detached()
    {
        return (BitSet) this.detached.clone();
    }


    public BitSet shattered()
    {
        return (BitSet) this.shattered.clone();
    }


    public int count()
    {
        return this.pieceLabels.size();
    }


    public void renderFrame(Matrix4f frame)
    {
        this.inverse.set(frame).invert();
    }


    /**
     * Computes the local transform placing piece {@code index}'s rest geometry at its recorded pose.
     */
    public Matrix4f transform(int index, float transition, Matrix4f out)
    {
        Vector3f centroid = this.restCentroids[index];

        this.previous[index].lerp(this.current[index], transition, this.position);
        this.previousRotation[index].slerp(this.currentRotation[index], transition, this.rotation);

        return out.set(this.inverse)
            .translate(this.position)
            .rotate(this.rotation)
            .translate(-centroid.x, -centroid.y, -centroid.z);
    }


    /**
     * Returns the form-local interpolated center and rotation of piece {@code index}.
     */
    public void pieceLocalPose(int index, float transition, Vector3f outPos, Quaternionf outRot)
    {
        this.previous[index].lerp(this.current[index], transition, outPos);
        this.previousRotation[index].slerp(this.currentRotation[index], transition, outRot);

        this.inverse.transformPosition(outPos);
        Quaternionf invRot = this.inverse.getUnnormalizedRotation(new Quaternionf()).normalize();
        outRot.premul(invRot);
    }
}
