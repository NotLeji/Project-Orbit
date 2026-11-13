package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import net.minecraft.block.Blocks;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;

/**
 * A captured block structure that shatters parametrically or via baked NVIDIA PhysX 5 rigid-body
 * simulation, scrubbed by {@link #destruction} (0 = intact, 1 = fully scattered).
 */
public class DestructionBoxForm extends Form
{
    public final DestructionBlockList blocks = new DestructionBlockList("blocks");

    public final ValueFloat destruction = new ValueFloat("destruction", 0F, 0F, 1F);

    public final ValueFloat dirYaw = new ValueFloat("dir_yaw", 0F);
    public final ValueFloat dirPitch = new ValueFloat("dir_pitch", 0F);
    public final ValueFloat dirStrength = new ValueFloat("dir_strength", 0F, 0F, Float.POSITIVE_INFINITY);

    public final ValueFloat radialStrength = new ValueFloat("radial_strength", 2F, 0F, Float.POSITIVE_INFINITY);

    public final ValueFloat randomAmount = new ValueFloat("random_amount", 1F, 0F, Float.POSITIVE_INFINITY);
    public final ValueInt seed = new ValueInt("seed", 0);

    public final ValueFloat rotationAmount = new ValueFloat("rotation_amount", 1F, 0F, Float.POSITIVE_INFINITY);

    public final ValueFloat pointX = new ValueFloat("point_x", 0F);
    public final ValueFloat pointY = new ValueFloat("point_y", 0F);
    public final ValueFloat pointZ = new ValueFloat("point_z", 0F);

    public final ValueFloat pointStrength = new ValueFloat("point_strength", 0F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat stagger = new ValueFloat("stagger", 0F, 0F, 1F);
    public final ValueBoolean pointMode = new ValueBoolean("point_mode", false);
    public final ValueBoolean pointAway = new ValueBoolean("point_away", false);
    public final ValueBoolean invertOrder = new ValueBoolean("invert_order", false);

    public final ValueBoolean physicsMode = new ValueBoolean("physics_mode", false);
    public final ValueFloat physDuration = new ValueFloat("phys_duration", 10F, 0.5F, 60F);
    public final ValueFloat physGravity = new ValueFloat("phys_gravity", 16F, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);
    public final ValueFloat physFriction = new ValueFloat("phys_friction", 0.6F, 0F, 2F);
    public final ValueFloat physBounciness = new ValueFloat("phys_bounciness", 0.1F, 0F, 1F);
    public final ValueBoolean physGround = new ValueBoolean("phys_ground", true);
    public final ValueBoolean physWorld = new ValueBoolean("phys_world", true);
    public final ValueFloat physWorldMargin = new ValueFloat("phys_world_margin", 0F, 0F, 64F);

    public final ValueFloat physExplosionStrength = new ValueFloat("phys_explosion", 0F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat physExplosionRadius = new ValueFloat("phys_explosion_radius", 12F, 1F, Float.POSITIVE_INFINITY);
    public final ValueFloat physExplosionCone = new ValueFloat("phys_explosion_cone", 0F, 0F, 1F);

    public final ValueBoolean physWave = new ValueBoolean("phys_wave", false);
    public final ValueFloat physWaveTime = new ValueFloat("phys_wave_time", 1.5F, 0F, Float.POSITIVE_INFINITY);
    public final ValueBoolean physSupport = new ValueBoolean("phys_support", false);
    public final ValueInt physClusterSize = new ValueInt("phys_cluster_size", 1, 1, 8);
    public final ValueFloat physClusterStrength = new ValueFloat("phys_cluster_strength", 400F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat physShatter = new ValueFloat("phys_shatter", 0F, 0F, 1F);
    public final ValueFloat physShatterStrength = new ValueFloat("phys_shatter_strength", 150F, 0F, Float.POSITIVE_INFINITY);
    public final ValueInt physMaxBodies = new ValueInt("phys_max_bodies", 0, 0, 200_000);


    public DestructionBoxForm()
    {
        super();

        this.blocks.invisible();
        this.dirYaw.invisible();
        this.dirPitch.invisible();
        this.dirStrength.invisible();
        this.radialStrength.invisible();
        this.randomAmount.invisible();
        this.seed.invisible();
        this.rotationAmount.invisible();
        this.pointX.invisible();
        this.pointY.invisible();
        this.pointZ.invisible();
        this.pointStrength.invisible();
        this.stagger.invisible();
        this.pointMode.invisible();
        this.pointAway.invisible();
        this.invertOrder.invisible();
        this.physicsMode.invisible();
        this.physDuration.invisible();
        this.physGravity.invisible();
        this.physFriction.invisible();
        this.physBounciness.invisible();
        this.physGround.invisible();
        this.physWorld.invisible();
        this.physWorldMargin.invisible();
        this.physExplosionStrength.invisible();
        this.physExplosionRadius.invisible();
        this.physExplosionCone.invisible();
        this.physWave.invisible();
        this.physWaveTime.invisible();
        this.physSupport.invisible();
        this.physClusterSize.invisible();
        this.physClusterStrength.invisible();
        this.physShatter.invisible();
        this.physShatterStrength.invisible();
        this.physMaxBodies.invisible();

        this.add(this.blocks);
        this.add(this.destruction);
        this.add(this.dirYaw);
        this.add(this.dirPitch);
        this.add(this.dirStrength);
        this.add(this.radialStrength);
        this.add(this.randomAmount);
        this.add(this.seed);
        this.add(this.rotationAmount);
        this.add(this.pointX);
        this.add(this.pointY);
        this.add(this.pointZ);
        this.add(this.pointStrength);
        this.add(this.stagger);
        this.add(this.pointMode);
        this.add(this.pointAway);
        this.add(this.invertOrder);
        this.add(this.physicsMode);
        this.add(this.physDuration);
        this.add(this.physGravity);
        this.add(this.physFriction);
        this.add(this.physBounciness);
        this.add(this.physGround);
        this.add(this.physWorld);
        this.add(this.physWorldMargin);
        this.add(this.physExplosionStrength);
        this.add(this.physExplosionRadius);
        this.add(this.physExplosionCone);
        this.add(this.physWave);
        this.add(this.physWaveTime);
        this.add(this.physSupport);
        this.add(this.physClusterSize);
        this.add(this.physClusterStrength);
        this.add(this.physShatter);
        this.add(this.physShatterStrength);
        this.add(this.physMaxBodies);
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "Destruction box";
    }


    public Vector3f center()
    {
        List<DestructionBlock> all = this.blocks.getAllTyped();

        if (all.isEmpty())
        {
            return new Vector3f();
        }

        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        for (DestructionBlock block : all)
        {
            minX = Math.min(minX, block.x.get());
            minY = Math.min(minY, block.y.get());
            minZ = Math.min(minZ, block.z.get());
            maxX = Math.max(maxX, block.x.get());
            maxY = Math.max(maxY, block.y.get());
            maxZ = Math.max(maxZ, block.z.get());
        }

        return new Vector3f((minX + maxX) * 0.5F, (minY + maxY) * 0.5F, (minZ + maxZ) * 0.5F);
    }


    public Vector3f point()
    {
        return new Vector3f(this.pointX.get(), this.pointY.get(), this.pointZ.get());
    }


    public Vector3f blastDir()
    {
        return dirFromYawPitch(this.dirYaw.get(), this.dirPitch.get());
    }


    public Vector3f bakedRandomUnit(int index)
    {
        return randomUnit(this.seed.get(), index);
    }


    public Vector4f bakedSpin(int index)
    {
        int h = (this.seed.get() ^ 0x9e3779b9) * 73856093 ^ index * 83492791;
        Vector3f axis = new Vector3f(hashFloat(h, 4), hashFloat(h, 5), hashFloat(h, 6));

        if (axis.lengthSquared() < 1e-6F)
        {
            axis.set(0F, 1F, 0F);
        }
        else
        {
            axis.normalize();
        }

        return new Vector4f(axis.x, axis.y, axis.z, hashFloat(h, 7) * 0.5F + 0.5F);
    }


    public float maxDistanceToPoint(Vector3f point)
    {
        float max = 0F;

        for (DestructionBlock block : this.blocks.getAllTyped())
        {
            max = Math.max(max, block.position().distance(point));
        }

        return max;
    }


    public float localProgress(Vector3f origPos, Vector3f point, float maxDist)
    {
        float d = this.destruction.get();

        if (!this.pointMode.get())
        {
            return d;
        }

        float s = Math.min(Math.max(this.stagger.get(), 0F), 0.999F);

        if (s <= 0F)
        {
            return d;
        }

        float t = maxDist > 1e-6F ? origPos.distance(point) / maxDist : 0F;
        float order = this.invertOrder.get() ? 1F - t : t;
        float u = Math.min(Math.max((d - order * s) / (1F - s), 0F), 1F);

        return u * u * u * (u * (u * 6F - 15F) + 10F);
    }


    public Vector3f displacedPosition(int index, Vector3f origPos, Vector3f center, Vector3f point, float d)
    {
        if (d <= 0F)
        {
            return new Vector3f(origPos);
        }

        Vector3f disp = new Vector3f();

        if (this.pointMode.get())
        {
            float pointS = this.pointStrength.get();

            if (pointS != 0F)
            {
                Vector3f pull = new Vector3f(point).sub(origPos).mul(pointS);

                if (this.pointAway.get())
                {
                    pull.negate();
                }

                disp.add(pull);
            }
        }
        else
        {
            float dirS = this.dirStrength.get();

            if (dirS != 0F)
            {
                disp.add(dirFromYawPitch(this.dirYaw.get(), this.dirPitch.get()).mul(dirS));
            }

            float radS = this.radialStrength.get();

            if (radS != 0F)
            {
                Vector3f radial = new Vector3f(origPos).sub(center);

                if (radial.lengthSquared() > 1e-6F)
                {
                    disp.add(radial.normalize().mul(radS));
                }
            }
        }

        float ran = this.randomAmount.get();

        if (ran != 0F)
        {
            disp.add(randomUnit(this.seed.get(), index).mul(ran));
        }

        disp.mul(d);

        return new Vector3f(origPos).add(disp);
    }


    public Vector3f initialVelocity(int index, Vector3f origPos, Vector3f center)
    {
        Vector3f v = new Vector3f();
        float dirS = this.dirStrength.get();

        if (dirS != 0F)
        {
            v.add(dirFromYawPitch(this.dirYaw.get(), this.dirPitch.get()).mul(dirS));
        }

        float radS = this.radialStrength.get();

        if (radS != 0F)
        {
            Vector3f radial = new Vector3f(origPos).sub(center);

            if (radial.lengthSquared() > 1e-6F)
            {
                v.add(radial.normalize().mul(radS));
            }
        }

        float ran = this.randomAmount.get();

        if (ran != 0F)
        {
            v.add(randomUnit(this.seed.get(), index).mul(ran));
        }

        float explosion = this.physExplosionStrength.get();

        if (explosion != 0F)
        {
            Vector3f fromPoint = new Vector3f(origPos).add(0.5F, 0.5F, 0.5F).sub(this.point());
            float dist = fromPoint.length();
            float radius = Math.max(1F, this.physExplosionRadius.get());
            float falloff = Math.max(0F, 1F - dist / radius);

            if (falloff > 0F)
            {
                Vector3f dir = dist > 1e-4F ? fromPoint.div(dist) : dirFromYawPitch(this.dirYaw.get(), this.dirPitch.get());
                float cone = Math.min(Math.max(this.physExplosionCone.get(), 0F), 1F);

                if (cone > 0F)
                {
                    dir.lerp(dirFromYawPitch(this.dirYaw.get(), this.dirPitch.get()), cone);

                    if (dir.lengthSquared() < 1e-6F)
                    {
                        dir.set(dirFromYawPitch(this.dirYaw.get(), this.dirPitch.get()));
                    }
                    else
                    {
                        dir.normalize();
                    }
                }

                v.add(dir.mul(explosion * falloff * falloff));
            }
        }

        return v;
    }


    public Vector3f initialAngularVelocity(int index)
    {
        float amount = this.rotationAmount.get();

        if (amount <= 0F)
        {
            return new Vector3f();
        }

        Vector4f spin = this.bakedSpin(index);

        return new Vector3f(spin.x, spin.y, spin.z).mul(amount * spin.w * (float) Math.PI);
    }


    public Quaternionf blockSpin(int index, float d)
    {
        float amount = this.rotationAmount.get();

        if (amount <= 0F || d <= 0F)
        {
            return new Quaternionf();
        }

        int h = (this.seed.get() ^ 0x9e3779b9) * 73856093 ^ index * 83492791;
        Vector3f axis = new Vector3f(hashFloat(h, 4), hashFloat(h, 5), hashFloat(h, 6));

        if (axis.lengthSquared() < 1e-6F)
        {
            axis.set(0F, 1F, 0F);
        }
        else
        {
            axis.normalize();
        }

        float magnitude = hashFloat(h, 7) * 0.5F + 0.5F;
        float angle = d * amount * magnitude * (float) (Math.PI * 2D);

        return new Quaternionf().fromAxisAngleRad(axis.x, axis.y, axis.z, angle);
    }


    public void fillTestStructure(int size)
    {
        this.blocks.clearBlocks();

        int s = Math.max(1, size);

        for (int x = 0; x < s; x++)
        {
            for (int y = 0; y < s; y++)
            {
                for (int z = 0; z < s; z++)
                {
                    this.blocks.addBlock(x, y, z, Blocks.STONE.getDefaultState());
                }
            }
        }
    }


    private static Vector3f dirFromYawPitch(float yawDeg, float pitchDeg)
    {
        float yaw = (float) Math.toRadians(yawDeg);
        float pitch = (float) Math.toRadians(pitchDeg);

        return new Vector3f(
            (float) (Math.sin(yaw) * Math.cos(pitch)),
            (float) Math.sin(pitch),
            (float) (Math.cos(yaw) * Math.cos(pitch))
        );
    }


    private static Vector3f randomUnit(int seed, int index)
    {
        int h = seed * 73856093 ^ index * 19349663;
        Vector3f v = new Vector3f(hashFloat(h, 1), hashFloat(h, 2), hashFloat(h, 3));

        if (v.lengthSquared() < 1e-6F)
        {
            return new Vector3f(0F, 1F, 0F);
        }

        return v.normalize();
    }


    private static float hashFloat(int h, int salt)
    {
        int x = h * 0x27d4eb2d + salt * 0x165667b1;

        x ^= x >>> 15;
        x *= 0x85ebca6b;
        x ^= x >>> 13;

        return (x & 0xFFFFFF) / (float) 0xFFFFFF * 2F - 1F;
    }
}
