package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.BoxShape;
import com.github.stephengold.joltjni.MassProperties;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.SwingTwistConstraintSettings;
import com.github.stephengold.joltjni.TwoBodyConstraint;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EConstraintSpace;
import com.github.stephengold.joltjni.enumerate.EMotionQuality;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import com.github.stephengold.joltjni.enumerate.EOverrideMassProperties;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.physics.client.collision.MobCollisionHelper;
import mchorse.bbs_mod.physics.destruction.FormDestructionConfig;
import mchorse.bbs_mod.physics.destruction.FormDestructionState;
import mchorse.bbs_mod.physics.destruction.FormDestructions;
import mchorse.bbs_mod.physics.engine.BodyDrive;
import mchorse.bbs_mod.physics.engine.KinematicDrive;
import mchorse.bbs_mod.physics.engine.PhysicsCache;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.physics.engine.PhysicsMath;
import mchorse.bbs_mod.physics.engine.PhysicsWorld;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.vfx.destruction.FormMeshCapture;
import mchorse.bbs_mod.vfx.destruction.FormMeshSnapshot;
import mchorse.bbs_mod.vfx.destruction.MeshFractureEngine;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Live ProjectScene rig implementing {@link FormDestructionConfig.SubMode#INTACT_SHATTER},
 * {@link FormDestructionConfig.SubMode#LIMB_DISMEMBER}, and
 * {@link FormDestructionConfig.SubMode#RAGDOLL_SHATTER} for all non-Structure forms
 * (including auto-measured native {@link MobForm} limbs).
 */
public final class FormDestructionRig implements SceneRig
{
    private final Form form;
    private final String path;
    private final FormDestructionConfig config;
    private final FormDestructionState state;
    private final int[] bodies;
    private final int[] channels;
    private final String[] labels;
    private final String[] parentLabels;
    private final Vector3f[] restCentroids;
    private final List<JointEntry> joints;
    private final boolean[] detached;
    private final boolean[] shattered;
    private final Matrix4f frame = new Matrix4f();
    private final Vector3f position = new Vector3f();
    private final Vector3f velocity = new Vector3f();
    private final Quaternionf rotation = new Quaternionf();
    private final RVec3 jPos = new RVec3();
    private final Quat jRot = new Quat();
    private final Vec3 jVel = new Vec3();
    private final KinematicDrive kDrive = new KinematicDrive();
    private final BodyDrive bDrive = new BodyDrive();


    public static FormDestructionRig build(PhysicsWorld physics, Form form, String path,
        IEntity entity, MatrixCache matrices, Matrix4f actorWorld, ProjectScene scene)
    {
        MatrixCacheEntry entry = matrices.get(path);

        if (entry == null || entry.matrix() == null)
        {
            return null;
        }

        FormDestructionConfig config = FormDestructions.get(form);
        FormDestructionConfig.SubMode subMode = FormDestructions.supportsSubModes(form)
            ? config.subMode()
            : FormDestructionConfig.SubMode.INTACT_SHATTER;

        List<PieceSpec> specs = buildSpecs(form, entity, config, subMode);

        if (specs.isEmpty())
        {
            return null;
        }

        int cap = Math.min(FormDestructions.MAX_LIVE_BODIES, Math.min(specs.size(), physics.remainingBodyCapacity()));

        if (cap <= 0)
        {
            return null;
        }

        int[] bodyIds = new int[cap];
        int[] channels = new int[cap];
        String[] labels = new String[cap];
        String[] parents = new String[cap];
        Vector3f[] centroids = new Vector3f[cap];
        Vector3f[] pivots = new Vector3f[cap];
        Map<String, Integer> labelToIndex = new HashMap<>();
        boolean startDynamic = subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER && PhysicsForms.getAuthority(form) < 1F;

        for (int i = 0; i < cap; i++)
        {
            PieceSpec spec = specs.get(i);
            float hx = Math.max(0.03F, spec.halfExtents.x);
            float hy = Math.max(0.03F, spec.halfExtents.y);
            float hz = Math.max(0.03F, spec.halfExtents.z);
            BoxShape shape = new BoxShape(new Vec3(hx, hy, hz), Math.min(0.015F, Math.min(hx, Math.min(hy, hz)) * 0.5F));
            BodyCreationSettings settings = new BodyCreationSettings(
                shape,
                new RVec3(spec.center.x, spec.center.y, spec.center.z),
                Quat.sIdentity(),
                startDynamic ? EMotionType.Dynamic : EMotionType.Kinematic,
                startDynamic ? PhysicsLayers.MOVING : PhysicsLayers.BONE
            );

            MassProperties massProps = shape.getMassProperties();

            massProps.scaleToMass(Math.max(0.05F, config.shardMass()));
            settings.setOverrideMassProperties(EOverrideMassProperties.CalculateInertia);
            settings.setMassPropertiesOverride(massProps);
            settings.setFriction(config.shardFriction());
            settings.setRestitution(config.shardRestitution());
            settings.setMotionQuality(EMotionQuality.LinearCast);
            bodyIds[i] = physics.createAndAddBody(settings, startDynamic ? EActivation.Activate : EActivation.DontActivate);
            channels[i] = scene.addChannel();
            labels[i] = spec.label;
            parents[i] = spec.parent;
            centroids[i] = new Vector3f(spec.center);
            pivots[i] = new Vector3f(spec.pivot);
            labelToIndex.put(spec.label, i);
        }

        List<JointEntry> joints = new ArrayList<>();

        if (subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER)
        {
            for (int i = 0; i < cap; i++)
            {
                String parentName = parents[i];

                if (parentName == null || parentName.isEmpty())
                {
                    continue;
                }

                Integer pIdx = labelToIndex.get(parentName);

                if (pIdx == null || pIdx == i)
                {
                    continue;
                }

                SwingTwistConstraintSettings cs = new SwingTwistConstraintSettings();
                Vector3f axis = new Vector3f(centroids[i]).sub(pivots[i]);

                if (axis.lengthSquared() < 1e-6F)
                {
                    axis.set(0F, -1F, 0F);
                }
                else
                {
                    axis.normalize();
                }

                Vector3f plane = PhysicsMath.perpendicular(axis);
                RVec3 pivotPoint = new RVec3(pivots[i].x, pivots[i].y, pivots[i].z);

                cs.setSpace(EConstraintSpace.WorldSpace);
                cs.setPosition1(pivotPoint);
                cs.setPosition2(pivotPoint);
                cs.setTwistAxis1(new Vec3(axis.x, axis.y, axis.z));
                cs.setTwistAxis2(new Vec3(axis.x, axis.y, axis.z));
                cs.setPlaneAxis1(new Vec3(plane.x, plane.y, plane.z));
                cs.setPlaneAxis2(new Vec3(plane.x, plane.y, plane.z));
                cs.setNormalHalfConeAngle(0.75F);
                cs.setPlaneHalfConeAngle(0.75F);
                cs.setTwistMinAngle(-0.5F);
                cs.setTwistMaxAngle(0.5F);

                TwoBodyConstraint constraint = physics.getBodies().createConstraint(cs, bodyIds[pIdx], bodyIds[i]);

                if (constraint != null)
                {
                    physics.getSystem().addConstraint(constraint);
                    joints.add(new JointEntry(constraint, pIdx, i));
                }
            }
        }

        FormDestructionState state = new FormDestructionState(subMode, List.of(labels), centroids);

        FormDestructions.setState(form, state);
        BBSLog.info("DESTRUCTION", "FORM_PHYS_RIG",
            "form", form.getFormIdOrName(),
            "subMode", subMode.id,
            "pieces", cap,
            "joints", joints.size());

        return new FormDestructionRig(form, path, config, state, bodyIds, channels, labels, parents, centroids, joints);
    }


    private static List<PieceSpec> buildSpecs(Form form, IEntity entity, FormDestructionConfig config, FormDestructionConfig.SubMode subMode)
    {
        List<PieceSpec> specs = new ArrayList<>();

        if (subMode == FormDestructionConfig.SubMode.LIMB_DISMEMBER || subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER)
        {
            if (form instanceof MobForm mobForm)
            {
                List<MobCollisionHelper.LimbBox> limbs = MobCollisionHelper.measureLimbs(mobForm, 0F);

                for (MobCollisionHelper.LimbBox limb : limbs)
                {
                    specs.add(new PieceSpec(limb.name(), limb.parentName(), limb.center(), limb.halfExtents(), limb.pivot()));
                }
            }
            else if (form instanceof ModelForm modelForm)
            {
                ModelInstance instance = ModelFormRenderer.getModel(modelForm);
                IModel model = instance == null ? null : instance.model;

                if (model != null)
                {
                    FormRenderingContext ctx = new FormRenderingContext()
                        .set(FormRenderType.ENTITY, entity, new MatrixStack(),
                            LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0F);
                    FormMeshSnapshot snap = FormMeshCapture.capture(form, ctx, true);

                    if (snap != null && !snap.boneBounds.isEmpty())
                    {
                        Map<String, FormMeshSnapshot.BoneBounds> sorted = new TreeMap<>(snap.boneBounds);

                        for (FormMeshSnapshot.BoneBounds bb : sorted.values())
                        {
                            String parent = model.getParentGroupKey(bb.name());
                            Vector3f pivot = new Vector3f(bb.center().x, bb.center().y + bb.halfExtents().y, bb.center().z);

                            specs.add(new PieceSpec(bb.name(), parent == null ? "" : parent, bb.center(), bb.halfExtents(), pivot));
                        }
                    }
                }
            }

            if (!specs.isEmpty())
            {
                return specs;
            }
        }

        /* INTACT_SHATTER (or fallback when a model has no separated bones). */
        FormRenderingContext ctx = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, new MatrixStack(),
                LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0F);
        FormMeshSnapshot snap = FormMeshCapture.capture(form, ctx, form.vfxDestruction().includeBodyParts.get());

        if (snap != null && !snap.isEmpty())
        {
            int style = subMode == FormDestructionConfig.SubMode.INTACT_SHATTER
                ? config.fractureStyle()
                : FormDestructionProperties.STYLE_LIMB;
            List<MeshFractureEngine.FractureShard> shards = MeshFractureEngine.fracture(
                snap.mesh, style, Math.min(config.pieceCount(), FormDestructions.MAX_LIVE_BODIES), 0, 0.15F
            );

            for (int i = 0; i < shards.size(); i++)
            {
                MeshFractureEngine.FractureShard s = shards.get(i);
                String name = "shard_" + i;
                Vector3f center = new Vector3f(s.cx(), s.cy(), s.cz());

                specs.add(new PieceSpec(name, "", center, new Vector3f(s.hx(), s.hy(), s.hz()), center));
            }
        }

        if (specs.isEmpty())
        {
            /* Minimal fallback cluster so physics destruction always has valid pieces. */
            specs.add(new PieceSpec("top", "", new Vector3f(0F, 1.35F, 0F), new Vector3f(0.25F, 0.35F, 0.25F), new Vector3f(0F, 1F, 0F)));
            specs.add(new PieceSpec("mid", "", new Vector3f(0F, 0.75F, 0F), new Vector3f(0.3F, 0.3F, 0.2F), new Vector3f(0F, 0.75F, 0F)));
            specs.add(new PieceSpec("bot", "", new Vector3f(0F, 0.3F, 0F), new Vector3f(0.25F, 0.3F, 0.2F), new Vector3f(0F, 0.3F, 0F)));
        }

        return specs;
    }


    private FormDestructionRig(Form form, String path, FormDestructionConfig config, FormDestructionState state,
        int[] bodies, int[] channels, String[] labels, String[] parentLabels, Vector3f[] restCentroids, List<JointEntry> joints)
    {
        this.form = form;
        this.path = path;
        this.config = config;
        this.state = state;
        this.bodies = bodies;
        this.channels = channels;
        this.labels = labels;
        this.parentLabels = parentLabels;
        this.restCentroids = restCentroids;
        this.joints = joints;
        this.detached = new boolean[bodies.length];
        this.shattered = new boolean[bodies.length];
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
        this.kDrive.setDeltaTime(update.physics.getDeltaTime());
        this.captureFrame(update);

        BodyInterface bodyApi = update.physics.getBodies();

        if (update.reset)
        {
            this.reset(bodyApi);
        }

        this.frame.getUnnormalizedRotation(this.rotation).normalize();
        this.jRot.set(this.rotation.x, this.rotation.y, this.rotation.z, this.rotation.w);

        float authority = this.state.subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER
            ? PhysicsForms.getAuthority(this.form)
            : 1F;

        for (int i = 0; i < this.bodies.length; i++)
        {
            if (this.shattered[i])
            {
                continue;
            }

            if (this.detached[i])
            {
                continue;
            }

            this.frame.transformPosition(this.position.set(this.restCentroids[i]));
            this.jPos.set(this.position.x, this.position.y, this.position.z);

            if (this.state.subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER && authority < 1F && !update.reset)
            {
                bodyApi.setMotionType(this.bodies[i], EMotionType.Dynamic, EActivation.Activate);
                bodyApi.setObjectLayer(this.bodies[i], PhysicsLayers.MOVING);

                if (authority > 0F)
                {
                    this.bDrive.setDeltaTime(update.physics.getDeltaTime());
                    this.bDrive.apply(bodyApi, this.bodies[i], this.jPos, this.jRot, authority);
                }

                continue;
            }

            if (update.reset)
            {
                this.kDrive.place(bodyApi, this.bodies[i], this.jPos, this.jRot);
            }
            else
            {
                this.kDrive.move(bodyApi, this.bodies[i], this.jPos, this.jRot);
            }
        }
    }


    private void reset(BodyInterface bodyApi)
    {
        for (int i = 0; i < this.bodies.length; i++)
        {
            this.detached[i] = false;
            this.shattered[i] = false;
            bodyApi.setMotionType(this.bodies[i], EMotionType.Kinematic, EActivation.DontActivate);
            bodyApi.setObjectLayer(this.bodies[i], PhysicsLayers.BONE);
        }

        for (JointEntry j : this.joints)
        {
            j.constraint.setEnabled(true);
            j.severed = false;
        }
    }


    /**
     * Severs a named limb/bone (called by {@code TearActionClip}).
     */
    public boolean tear(PhysicsWorld physics, String bone, float vx, float vy, float vz)
    {
        BodyInterface bodyApi = physics.getBodies();
        boolean matched = false;

        for (int i = 0; i < this.labels.length; i++)
        {
            if (this.labels[i].equalsIgnoreCase(bone))
            {
                this.detachIndex(bodyApi, i);
                this.jVel.set(vx, vy, vz);
                bodyApi.setLinearVelocity(this.bodies[i], this.jVel);
                bodyApi.activateBody(this.bodies[i]);
                matched = true;

                BBSLog.once("form-phys-dismember-" + this.form.getFormIdOrName() + "-" + bone, "DESTRUCTION", "FORM_PHYS_DISMEMBER",
                    "form", this.form.getFormIdOrName(),
                    "bone", bone);
            }
        }

        return matched;
    }


    private void detachIndex(BodyInterface bodyApi, int index)
    {
        this.detached[index] = true;
        bodyApi.setObjectLayer(this.bodies[index], PhysicsLayers.MOVING);
        bodyApi.setMotionType(this.bodies[index], EMotionType.Dynamic, EActivation.Activate);

        for (JointEntry j : this.joints)
        {
            if (!j.severed && (j.a == index || j.b == index))
            {
                j.constraint.setEnabled(false);
                j.severed = true;
            }
        }
    }


    @Override
    public void impulse(PhysicsWorld physics, SceneImpulse push)
    {
        BodyInterface bodyApi = physics.getBodies();
        float breakThreshold = this.config.breakStrength();
        float shatterThreshold = this.config.shatterStrength();

        for (int i = 0; i < this.bodies.length; i++)
        {
            if (this.shattered[i])
            {
                continue;
            }

            RVec3 center = bodyApi.getCenterOfMassPosition(this.bodies[i]);

            if (!push.velocityAt((float) center.xx(), (float) center.yy(), (float) center.zz(), this.velocity))
            {
                continue;
            }

            float speedSq = this.velocity.lengthSquared();

            if (!this.detached[i] && speedSq > breakThreshold * breakThreshold)
            {
                this.detachIndex(bodyApi, i);
                BBSLog.once("form-phys-break-" + this.form.getFormIdOrName() + "-" + this.labels[i], "DESTRUCTION", "FORM_PHYS_BREAK",
                    "form", this.form.getFormIdOrName(),
                    "piece", this.labels[i],
                    "speed", String.format(Locale.ROOT, "%.2f", Math.sqrt(speedSq)));
            }
            else if (this.detached[i]
                && (this.state.subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER || this.config.limbSubShatter())
                && speedSq > shatterThreshold * shatterThreshold)
            {
                this.shattered[i] = true;
                bodyApi.setObjectLayer(this.bodies[i], PhysicsLayers.GHOST);
                bodyApi.setMotionType(this.bodies[i], EMotionType.Kinematic, EActivation.DontActivate);
                continue;
            }

            if (this.detached[i] || this.state.subMode == FormDestructionConfig.SubMode.RAGDOLL_SHATTER)
            {
                push.apply(bodyApi, this.bodies[i]);
            }
        }
    }


    @Override
    public void record(PhysicsWorld physics, ProjectScene scene, PhysicsCache cache, int tick)
    {
        BodyInterface bodyApi = physics.getBodies();

        for (int i = 0; i < this.bodies.length; i++)
        {
            bodyApi.getPositionAndRotation(this.bodies[i], this.jPos, this.jRot);
            this.position.set((float) this.jPos.xx(), (float) this.jPos.yy(), (float) this.jPos.zz());
            this.rotation.set(this.jRot.getX(), this.jRot.getY(), this.jRot.getZ(), this.jRot.getW());

            float auth = this.shattered[i]
                ? FormDestructionState.AUTH_SHATTERED
                : (this.detached[i] ? FormDestructionState.AUTH_DETACHED : FormDestructionState.AUTH_INTACT);

            cache.write(tick, this.channels[i], this.position, this.rotation, auth);
        }

        this.state.renderFrame(this.frame);
    }


    @Override
    public void readCache(PhysicsCache cache, int tick, boolean teleport)
    {
        this.state.read(cache, this.channels, tick, teleport);
    }


    @Override
    public boolean needsRenderFrame()
    {
        return this.state.isBroken();
    }


    @Override
    public void renderFrame(RigUpdate update)
    {
        this.captureFrame(update);
        this.state.renderFrame(this.frame);
    }


    @Override
    public void release()
    {
        FormDestructions.setState(this.form, null);
    }


    private record PieceSpec(String label, String parent, Vector3f center, Vector3f halfExtents, Vector3f pivot)
    {}


    private static final class JointEntry
    {
        final TwoBodyConstraint constraint;
        final int a;
        final int b;
        boolean severed;


        JointEntry(TwoBodyConstraint constraint, int a, int b)
        {
            this.constraint = constraint;
            this.a = a;
            this.b = b;
        }
    }
}
