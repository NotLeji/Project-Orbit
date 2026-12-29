package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.BoxShape;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.physics.engine.KinematicDrive;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.physics.engine.PhysicsWorld;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.vfx.forms.DestructionBlock;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * Optional kinematic collider proxy for {@link DestructionBoxForm} / {@code ExplosionForm} debris
 * so flying rubble blocks physically push and knock over ragdolls, crates, and destructible actors.
 */
public final class DestructionDebrisRig implements SceneRig
{
    private final DestructionBoxForm form;
    private final String path;
    private final int[] bodyIds;
    private final int[] blockIndices;
    private final Matrix4f frame = new Matrix4f();
    private final Vector3f orig = new Vector3f();
    private final Vector3f worldPos = new Vector3f();
    private final RVec3 jPos = new RVec3();
    private final KinematicDrive drive = new KinematicDrive();


    public static DestructionDebrisRig build(PhysicsWorld physics, DestructionBoxForm form, String path,
        MatrixCache matrices, Matrix4f actorWorld, ProjectScene scene)
    {
        if (!form.debrisCollidePhysics.get())
        {
            return null;
        }

        List<DestructionBlock> blocks = form.blocks.getAllTyped();

        if (blocks.isEmpty())
        {
            return null;
        }

        int requested = Math.max(8, Math.min(128, form.debrisPhysicsCap.get()));
        int count = Math.min(requested, Math.min(blocks.size(), physics.remainingBodyCapacity()));

        if (count <= 0)
        {
            return null;
        }

        int[] ids = new int[count];
        int[] indices = new int[count];
        float step = (float) blocks.size() / count;

        for (int i = 0; i < count; i++)
        {
            indices[i] = Math.min(blocks.size() - 1, Math.round(i * step));
            BoxShape shape = new BoxShape(new Vec3(0.45F, 0.45F, 0.45F), 0.02F);
            BodyCreationSettings settings = new BodyCreationSettings(
                shape, new RVec3(0D, 0D, 0D), Quat.sIdentity(),
                EMotionType.Kinematic, PhysicsLayers.BONE
            );

            settings.setFriction(0.6F);
            settings.setRestitution(0.15F);
            ids[i] = physics.createAndAddBody(settings, EActivation.DontActivate);
        }

        BBSLog.info("VFX_PHYS", "DEBRIS_COLLIDERS_BUILT",
            "form", form.getFormIdOrName(),
            "colliders", count,
            "totalBlocks", blocks.size());

        return new DestructionDebrisRig(form, path, ids, indices);
    }


    private DestructionDebrisRig(DestructionBoxForm form, String path, int[] bodyIds, int[] blockIndices)
    {
        this.form = form;
        this.path = path;
        this.bodyIds = bodyIds;
        this.blockIndices = blockIndices;
    }


    @Override
    public Form getForm()
    {
        return this.form;
    }


    @Override
    public void captureFrame(RigUpdate update)
    {
        MatrixCacheEntry entry = update.matrices.get(this.path);

        if (entry == null || entry.matrix() == null)
        {
            return;
        }

        this.frame.set(update.actorWorld).mul(entry.matrix());
        this.frame.m30((float) (this.frame.m30() - update.scene.getOriginX()));
        this.frame.m31((float) (this.frame.m31() - update.scene.getOriginY()));
        this.frame.m32((float) (this.frame.m32() - update.scene.getOriginZ()));
    }


    @Override
    public void update(RigUpdate update)
    {
        this.drive.setDeltaTime(update.physics.getDeltaTime());
        this.captureFrame(update);

        List<DestructionBlock> blocks = this.form.blocks.getAllTyped();

        if (blocks.isEmpty())
        {
            return;
        }

        Vector3f center = this.form.center();
        Vector3f point = this.form.point();
        float d = this.form.destruction.get();

        if (d <= 0F)
        {
            BodyInterface bodyApi = update.physics.getBodies();

            for (int id : this.bodyIds)
            {
                bodyApi.setObjectLayer(id, PhysicsLayers.GHOST);
            }

            return;
        }

        BodyInterface bodyApi = update.physics.getBodies();

        for (int i = 0; i < this.bodyIds.length; i++)
        {
            int idx = this.blockIndices[i];

            if (idx >= blocks.size())
            {
                continue;
            }

            bodyApi.setObjectLayer(this.bodyIds[i], PhysicsLayers.BONE);
            DestructionBlock block = blocks.get(idx);

            this.orig.set(block.x.get() + 0.5F, block.y.get() + 0.5F, block.z.get() + 0.5F);
            Vector3f displaced = this.form.displacedPosition(idx, this.orig, center, point, d);

            this.frame.transformPosition(this.worldPos.set(displaced));
            this.jPos.set(this.worldPos.x, this.worldPos.y, this.worldPos.z);

            if (update.reset)
            {
                this.drive.place(bodyApi, this.bodyIds[i], this.jPos, Quat.sIdentity());
            }
            else
            {
                this.drive.move(bodyApi, this.bodyIds[i], this.jPos, Quat.sIdentity());
            }
        }
    }
}
