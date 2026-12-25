package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.Body;
import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.MassProperties;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.SphereShape;
import com.github.stephengold.joltjni.SwingTwistConstraint;
import com.github.stephengold.joltjni.SwingTwistConstraintSettings;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionQuality;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import com.github.stephengold.joltjni.enumerate.EOverrideMassProperties;
import com.github.stephengold.joltjni.readonly.ConstShape;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.physics.BBSPhysics;
import mchorse.bbs_mod.physics.chain.FormChain;
import mchorse.bbs_mod.physics.chain.FormChains;
import mchorse.bbs_mod.physics.client.collision.CollisionCollector;
import mchorse.bbs_mod.physics.client.collision.CollisionShapes;
import mchorse.bbs_mod.physics.client.collision.JoltShapes;
import mchorse.bbs_mod.physics.collision.CollisionKind;
import mchorse.bbs_mod.physics.engine.BodyDrive;
import mchorse.bbs_mod.physics.engine.KinematicDrive;
import mchorse.bbs_mod.physics.engine.PhysicsCache;
import mchorse.bbs_mod.physics.engine.PhysicsJoints;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.physics.engine.PhysicsMath;
import mchorse.bbs_mod.physics.engine.PhysicsWorld;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.ragdoll.RagdollState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One model's hanging strands: the bones an author ticked into the chain modifier, each as a rigid
 * capsule on a springy cone joint, hanging off whatever the bone tree says they hang off.
 *
 * <p><b>The same machinery as the chain form, aimed at bones instead of at segments of its own</b>
 * (Э8's second half). A strand is worked out from the bone tree rather than stored: a claimed bone
 * whose parent is not claimed starts one, and it runs down through claimed children, so two braids
 * off one root are simply two strands sharing an anchor. What holds the top is, in order of
 * preference: the kinematic body of the parent bone when the author marked that bone up for
 * collision, and otherwise a kinematic pin of our own driven along the parent bone's frame. The
 * second case is the common one — nobody marks up a scalp — and it is what makes "add the modifier,
 * tick the hair, it swings" true without any collision setup at all.</p>
 *
 * <p><b>The pose comes back exactly the way the ragdoll's does</b>: recorded in the model's flipped
 * group space and substituted into {@code ModelGroup.orient}/{@code offset} between IK and the old
 * chain solver, through the very same applier. Which is also why the old solver has to be silenced
 * on these bones — see {@code ChainMute}: two owners for one strand is one strand doing neither
 * thing convincingly.</p>
 *
 * <p><b>What the strands collide with is the actor's own markup</b> (Вемпи's call): the segments sit
 * in the props layer, so they land on the marked bones of the character they belong to — mark the
 * body up and the hair rests on the shoulders. The one pair that must not exist is a strand's first
 * segment against the bone it hangs from: those shapes overlap by construction at the anchor, and
 * a kinematic bone cannot give way, so the depenetration would fire the hair off the head.</p>
 */
public class BoneChainRig implements SceneRig
{
    /** How far a joint lets a strand bend — wide, because the strand's shape is the spring's job. */
    private static final float TWIST_DEGREES = 45F;

    /** The shortest a bone may be measured as, so a leaf with no child still gets a body. */
    private static final float MIN_LENGTH = 0.05F;

    /**
     * The thickness of the invisible stand-in an unshaped bone is weighed by. Never collides with
     * anything — it exists so that Jolt has a shape to take inertia from, and a thin rod's inertia
     * is what makes a strand swing like a strand rather than spin like a needle.
     */
    private static final float INERTIA_RADIUS = 0.02F;

    private final ModelForm form;
    private final String formPath;
    private final RagdollState state = new RagdollState();

    private final List<Segment> segments = new ArrayList<>();
    private final List<Joint> joints = new ArrayList<>();

    /** The pins this rig drives itself: one per strand whose anchor bone has no body of its own. */
    private final List<Pin> pins = new ArrayList<>();

    /* The frame the answer is expressed against — the model's flipped group space, per tick. */
    private final Matrix4f base = new Matrix4f();
    private final Matrix4f baseInverse = new Matrix4f();
    private boolean baseValid;

    /* Scratch: all of this runs per segment per tick. */
    private final Matrix4f worldMatrix = new Matrix4f();
    private final Matrix4f poseFrame = new Matrix4f();
    private final Vector3f translation = new Vector3f();
    private final Quaternionf orientation = new Quaternionf();
    private final RVec3 scratchPosition = new RVec3();
    private final Quat scratchRotation = new Quat();
    private final RVec3 currentPosition = new RVec3();
    private final Quat currentRotation = new Quat();
    private final Vec3 linear = new Vec3();

    /** The velocity blend that pulls a segment towards its pose — held, because it carries scratch. */
    private final BodyDrive drive = new BodyDrive();

    /** The steer-or-place move of everything kinematic here — held, because it carries scratch. */
    private final KinematicDrive move = new KinematicDrive();

    private boolean kinematic;
    private boolean recorded;
    private boolean lost;
    private boolean misfed;

    private float lastStiffness = Float.NaN;
    private float lastDamping = Float.NaN;
    private float lastGravity = Float.NaN;
    private float lastFalloff = Float.NaN;
    private float lastBend = Float.NaN;

    /** The sub-step count the bones' damping was converted for — part of the rate's arithmetic. */
    private int dampedSteps;

    private BoneChainRig(ModelForm form, String formPath)
    {
        this.form = form;
        this.formPath = formPath;
    }

    /**
     * Builds the strands of one chain-enabled model form, or returns null when nothing could be
     * built — a model that has not loaded, or a modifier with no bones ticked yet.
     *
     * @param rig    the actor's kinematic bones, for hanging a strand off a marked-up bone; may be null
     * @param group  the actor's collision group, shared with its bones and ragdolls
     */
    public static BoneChainRig build(PhysicsWorld physics, ModelForm form, String formPath, List<CollisionCollector.Piece> claimed, BoneRig rig, MatrixCache matrices, Matrix4f actorWorld, ProjectScene scene, ActorCollisionGroup group)
    {
        FormChain config = FormChains.get(form);

        if (!config.enabled() || config.bones().isEmpty())
        {
            return null;
        }

        ModelInstance instance = ModelFormRenderer.getModel(form);

        if (instance == null || instance.model == null)
        {
            BBSPhysics.LOGGER.info("A chain modifier is on '{}', whose model has not finished loading; the scene will be built again when it has.", form.getDisplayName());

            return null;
        }

        IModel model = instance.model;
        BoneChainRig chain = new BoneChainRig(form, formPath);
        Map<String, CollisionCollector.Piece> marked = new HashMap<>();

        for (CollisionCollector.Piece piece : claimed)
        {
            marked.put(piece.label(), piece);
        }

        Map<String, Segment> byBone = chain.buildSegments(physics, model, config, formPath, marked, matrices, actorWorld, scene, group);

        if (chain.segments.isEmpty())
        {
            return null;
        }

        chain.kinematic = PhysicsForms.isKinematic(form);
        excuseSelfCollision(config, chain.segments, group);
        chain.buildJoints(physics, model, config, formPath, rig, matrices, actorWorld, scene, group, byBone);

        FormChains.setState(form, chain.state);
        chain.dampedSteps = physics.getCollisionSteps();

        return chain;
    }


    private Map<String, Segment> buildSegments(PhysicsWorld physics, IModel model, FormChain config, String formPath, Map<String, CollisionCollector.Piece> marked, MatrixCache matrices, Matrix4f actorWorld, ProjectScene scene, ActorCollisionGroup group)
    {
        BodyInterface bodies = physics.getBodies();
        Map<String, Segment> byBone = new HashMap<>();
        boolean kinematic = PhysicsForms.isKinematic(this.form);
        float boneMass = Math.max(config.mass(), 0.01F) / config.bones().size();

        for (String bone : config.bones())
        {
            RigBone boneGroup = model.getBone(bone);
            String path = StringUtils.combinePaths(formPath, bone);
            MatrixCacheEntry entry = matrices == null ? null : matrices.get(path);

            if (boneGroup == null || entry == null || entry.matrix() == null)
            {
                continue;
            }

            CollisionCollector.Piece piece = marked.get(bone);
            List<CollisionShapes.SubShape> shapes = piece == null ? null : piece.shapes();
            boolean collides = shapes != null && !shapes.isEmpty();
            ConstShape shape = segmentShape(model, bone, formPath, matrices, entry, shapes, collides);

            if (shape == null)
            {
                continue;
            }

            SceneMath.toScenePose(actorWorld, entry.matrix(), scene, this.worldMatrix, this.translation, this.orientation, this.scratchPosition, this.scratchRotation);

            BodyCreationSettings settings = new BodyCreationSettings(
                shape,
                new RVec3(this.scratchPosition),
                new Quat(this.scratchRotation),
                kinematic ? EMotionType.Kinematic : EMotionType.Dynamic,
                layer(collides, kinematic));

            settings.setFriction(0.4F);
            settings.setRestitution(0.05F);
            settings.setGravityFactor(config.gravity());
            settings.setAngularDamping(PhysicsMath.bodyDamping(config.damping(), physics.getCollisionSteps()));
            settings.setLinearDamping(PhysicsMath.bodyDamping(config.damping(), physics.getCollisionSteps()));
            settings.setMotionQuality(EMotionQuality.LinearCast);
            settings.setMassPropertiesOverride(new MassProperties().setMass(boneMass));
            settings.setOverrideMassProperties(EOverrideMassProperties.CalculateInertia);

            int sub = group.claimChain();

            settings.setCollisionGroup(group.of(sub));

            Body body = physics.createBody(settings);

            bodies.addBody(body.getId(), EActivation.Activate);

            Segment segment = new Segment(bone, path, body.getId(), body, sub, scene.addChannel(), collides);

            this.segments.add(segment);
            byBone.put(bone, segment);

            if (collides)
            {
                SceneBody debug = new SceneBody(body.getId(), 0.4F, 1F, 0.75F);

                debug.addShapes(shapes);
                scene.addDebugBody(debug);
            }
        }

        return byBone;
    }


    private static ConstShape segmentShape(IModel model, String bone, String formPath, MatrixCache matrices, MatrixCacheEntry entry, List<CollisionShapes.SubShape> shapes, boolean collides)
    {
        if (collides)
        {
            return JoltShapes.build(shapes);
        }

        Vector3f towards = childDirection(model, bone, formPath, matrices, entry);
        float length = Math.max(towards.length(), MIN_LENGTH);

        towards.normalize();

        return JoltShapes.leaf(new CollisionShapes.SubShape(
            CollisionKind.CAPSULE,
            new Vector3f(INERTIA_RADIUS, Math.max(length / 2F - INERTIA_RADIUS, 0.005F), INERTIA_RADIUS),
            new Vector3f(towards).mul(length / 2F),
            new Quaternionf().rotationTo(new Vector3f(0F, 1F, 0F), towards)));
    }


    private static void excuseSelfCollision(FormChain config, List<Segment> segments, ActorCollisionGroup group)
    {
        if (config.selfCollision())
        {
            return;
        }

        for (int i = 0; i < segments.size(); i++)
        {
            for (int j = i + 1; j < segments.size(); j++)
            {
                group.excuse(segments.get(i).sub, segments.get(j).sub);
            }
        }
    }


    private void buildJoints(PhysicsWorld physics, IModel model, FormChain config, String formPath, BoneRig rig, MatrixCache matrices, Matrix4f actorWorld, ProjectScene scene, ActorCollisionGroup group, Map<String, Segment> byBone)
    {
        Map<String, Integer> depths = new HashMap<>();
        Map<String, String> roots = new HashMap<>();
        Map<String, Integer> lengths = new HashMap<>();

        for (Segment segment : this.segments)
        {
            RigBone above = model.getBone(segment.bone);
            String root = segment.bone;
            int depth = 0;

            above = above == null ? null : above.getParentBone();

            while (above != null && byBone.containsKey(above.getBoneName()))
            {
                root = above.getBoneName();
                depth += 1;
                above = above.getParentBone();
            }

            depths.put(segment.bone, depth);
            roots.put(segment.bone, root);
            lengths.merge(root, depth + 1, Math::max);
        }

        for (Segment segment : this.segments)
        {
            RigBone boneGroup = model.getBone(segment.bone);
            RigBone parentGroup = boneGroup == null ? null : boneGroup.getParentBone();
            Segment parent = parentGroup == null ? null : byBone.get(parentGroup.getBoneName());

            Body anchorBody;
            int anchorSub;

            if (parent != null)
            {
                anchorBody = parent.body;
                anchorSub = parent.sub;
            }
            else
            {
                Anchor made = this.anchorFor(physics, parentGroup, formPath, rig, matrices, actorWorld, scene, group);

                if (made == null)
                {
                    continue;
                }

                anchorBody = made.body();
                anchorSub = made.sub();
            }

            int index = depths.getOrDefault(segment.bone, 0);
            int count = lengths.getOrDefault(roots.get(segment.bone), index + 1);

            this.joints.add(new Joint(this.joint(physics, scene, anchorBody, segment, matrices, actorWorld, config, index, count), index, count));
            group.excuse(segment.sub, anchorSub);
        }
    }

    /**
     * Where this bone's capsule points, in the bone's own frame: towards its first child's pivot.
     * A leaf — the last bone of a strand — has nothing to point at, so it continues straight down
     * the bone's own axis, which is where a strand of hair goes anyway.
     */
    private static Vector3f childDirection(IModel model, String bone, String formPath, MatrixCache matrices, MatrixCacheEntry entry)
    {
        Matrix4f inverse = new Matrix4f(entry.matrix()).invert();

        for (String child : model.getDirectChildrenKeys(bone))
        {
            MatrixCacheEntry childEntry = matrices.get(StringUtils.combinePaths(formPath, child));

            if (childEntry == null || childEntry.matrix() == null)
            {
                continue;
            }

            Vector3f local = new Matrix4f(inverse).mul(childEntry.matrix()).getTranslation(new Vector3f());

            if (local.lengthSquared() > 1.0e-8F)
            {
                return local;
            }
        }

        return new Vector3f(0F, -0.15F, 0F);
    }

    /**
     * What a strand's top hangs from when the bone above it is not itself a strand: the marked-up
     * bone's kinematic body if the author gave it one, and otherwise a kinematic pin built here and
     * driven along that bone every tick.
     *
     * <p>The pin is what makes the modifier work with no collision setup at all. A scalp is not a
     * thing anyone marks up, so without it the common case — tick the hair, nothing else — would
     * leave every strand hanging from nothing.</p>
     */
    private Anchor anchorFor(PhysicsWorld physics, RigBone parentGroup, String formPath, BoneRig rig, MatrixCache matrices, Matrix4f actorWorld, ProjectScene scene, ActorCollisionGroup group)
    {
        if (parentGroup == null)
        {
            return null;
        }

        String path = StringUtils.combinePaths(formPath, parentGroup.getBoneName());
        MatrixCacheEntry entry = matrices == null ? null : matrices.get(path);

        if (entry == null || entry.matrix() == null)
        {
            return null;
        }

        if (rig != null)
        {
            BoneRig.Part part = rig.find(path);

            if (part != null)
            {
                return new Anchor(part.body(), part.sub());
            }
        }

        for (Pin pin : this.pins)
        {
            if (pin.path.equals(path))
            {
                return new Anchor(pin.body, pin.sub);
            }
        }

        SceneMath.toScenePose(actorWorld, entry.matrix(), scene, this.worldMatrix, this.translation, this.orientation, this.scratchPosition, this.scratchRotation);

        int sub = group.claimChain();

        /* GHOST: it holds the strand through the joint and must meet nothing itself — an invisible
         * handle, not a collider the author never described. */
        BodyCreationSettings settings = new BodyCreationSettings(
            new SphereShape(0.02F),
            new RVec3(this.scratchPosition),
            new Quat(this.scratchRotation),
            EMotionType.Kinematic,
            PhysicsLayers.GHOST);

        settings.setCollisionGroup(group.of(sub));

        Body body = physics.createBody(settings);

        physics.getBodies().addBody(body.getId(), EActivation.Activate);

        this.pins.add(new Pin(path, body.getId(), body, sub));

        return new Anchor(body, sub);
    }

    /**
     * One cone joint at a bone's pivot, with the stiffness spring on its motors.
     *
     * @param index how far down its strand this bone sits, the strand's top bone being 0 — the
     *              spring softens towards the tip, see {@link PhysicsJoints#tune}
     */
    private SwingTwistConstraint joint(PhysicsWorld physics, ProjectScene scene, Body anchor, Segment segment, MatrixCache matrices, Matrix4f actorWorld, FormChain config, int index, int count)
    {
        MatrixCacheEntry entry = matrices.get(segment.path);

        this.worldMatrix.set(actorWorld).mul(entry.matrix());
        this.worldMatrix.getTranslation(this.translation);
        this.worldMatrix.getUnnormalizedRotation(this.orientation);

        RVec3 point = new RVec3(
            this.translation.x - scene.getOriginX(),
            this.translation.y - scene.getOriginY(),
            this.translation.z - scene.getOriginZ());

        /* The cone leans around the strand's own direction at rest — the bone's local down carried
         * into the world, so a strand keeps whatever way the author combed it. */
        Vector3f axis = this.orientation.transform(new Vector3f(0F, -1F, 0F)).normalize();
        Vector3f plane = PhysicsMath.perpendicular(axis);

        SwingTwistConstraintSettings settings = new SwingTwistConstraintSettings();

        settings.setPosition1(point);
        settings.setPosition2(point);
        settings.setTwistAxis1(new Vec3(axis.x, axis.y, axis.z));
        settings.setTwistAxis2(new Vec3(axis.x, axis.y, axis.z));
        settings.setPlaneAxis1(new Vec3(plane.x, plane.y, plane.z));
        settings.setPlaneAxis2(new Vec3(plane.x, plane.y, plane.z));
        /* The bend is the author's: wide for hair, narrow for a braid that must not fold. */
        settings.setNormalHalfConeAngle((float) Math.toRadians(config.bend()));
        settings.setPlaneHalfConeAngle((float) Math.toRadians(config.bend()));
        settings.setTwistMinAngle((float) Math.toRadians(-TWIST_DEGREES));
        settings.setTwistMaxAngle((float) Math.toRadians(TWIST_DEGREES));

        SwingTwistConstraint constraint = (SwingTwistConstraint) settings.create(anchor, segment.body);

        physics.getSystem().addConstraint(constraint);

        PhysicsJoints.tune(constraint, config.stiffness(), config.damping(), index, count, 1F - config.falloff());

        return constraint;
    }

    @Override
    public Form getForm()
    {
        return this.form;
    }

    @Override
    public PoseEvaluation.Kind poseKind()
    {
        return PoseEvaluation.Kind.CHAIN;
    }

    /**
     * Runs before the world steps: keeps the pins on the bones they follow, the segments' motion
     * type in step with the handle, and drives them — kinematically at 1, by the velocity blend
     * below it.
     */
    @Override
    public void update(RigUpdate update)
    {
        this.drive.setDeltaTime(update.physics.getDeltaTime());
        this.move.setDeltaTime(update.physics.getDeltaTime());

        PhysicsWorld physics = update.physics;
        ProjectScene scene = update.scene;
        MatrixCache matrices = update.matrices;
        Matrix4f actorWorld = update.actorWorld;
        boolean reset = update.reset;

        this.captureFrame(update);
        this.applySettings(physics);

        BodyInterface bodies = physics.getBodies();

        float authority = PhysicsForms.getAuthority(this.form);
        boolean wanted = authority >= 1F;
        boolean put = reset;

        /* The sampled matrices already include the fallen parent pose. */
        for (Pin pin : this.pins)
        {
            MatrixCacheEntry entry = matrices == null ? null : matrices.get(pin.path);

            if (entry == null || entry.matrix() == null)
            {
                continue;
            }

            SceneMath.toScenePose(actorWorld, entry.matrix(), scene, this.worldMatrix, this.translation, this.orientation, this.scratchPosition, this.scratchRotation);

            if (reset)
            {
                this.move.place(bodies, pin.id, this.scratchPosition, this.scratchRotation);
            }
            else
            {
                /* Steered when the bone moved, placed when its keyframes cut — see KinematicDrive. */
                this.move.move(bodies, pin.id, this.scratchPosition, this.scratchRotation);
            }
        }

        if (wanted != this.kinematic)
        {
            for (Segment segment : this.segments)
            {
                bodies.setMotionType(segment.id, wanted ? EMotionType.Kinematic : EMotionType.Dynamic, EActivation.Activate);
                bodies.setObjectLayer(segment.id, layer(segment.collides, wanted));
            }

            this.kinematic = wanted;

            /* Taken back by the animation after hanging free: nowhere near its keyframes, and
             * steered there over one tick it would rake the whole set on the way. */
            put |= wanted;
        }

        for (Segment segment : this.segments)
        {
            MatrixCacheEntry entry = matrices == null ? null : matrices.get(segment.path);

            if (entry == null || entry.matrix() == null)
            {
                continue;
            }

            /* The same parent pose as the pins: the drive's target — the combed rest shape — moves with
             * the fallen bone the strand grows from, or the strand is pulled towards a hairstyle
             * hanging in mid-air. */
            SceneMath.toScenePose(actorWorld, entry.matrix(), scene, this.worldMatrix, this.translation, this.orientation, this.scratchPosition, this.scratchRotation);

            if (put)
            {
                this.move.place(bodies, segment.id, this.scratchPosition, this.scratchRotation);
            }
            else if (this.kinematic)
            {
                this.move.move(bodies, segment.id, this.scratchPosition, this.scratchRotation);
            }
            else if (authority > 0F)
            {
                this.drive(bodies, segment, authority);
            }
        }
    }

    /**
     * An impulse clip's push (Э5). A strand the animation owns outright takes nothing, the same
     * rule every other simulated thing follows.
     */
    @Override
    public void impulse(PhysicsWorld physics, SceneImpulse push)
    {
        if (PhysicsForms.getAuthority(this.form) >= 1F)
        {
            return;
        }

        BodyInterface bodies = physics.getBodies();

        for (Segment segment : this.segments)
        {
            bodies.getPositionAndRotation(segment.id, this.currentPosition, this.currentRotation);

            if (!push.velocityAt((float) this.currentPosition.xx(), (float) this.currentPosition.yy(), (float) this.currentPosition.zz(), this.translation))
            {
                continue;
            }

            Vec3 velocity = bodies.getLinearVelocity(segment.id);

            this.linear.set(
                velocity.getX() + this.translation.x,
                velocity.getY() + this.translation.y,
                velocity.getZ() + this.translation.z);

            if (PhysicsMath.finite(this.linear))
            {
                bodies.setLinearVelocity(segment.id, this.linear);
                bodies.activateBody(segment.id);
            }
        }
    }

    /** Pushes the knobs that can change on a live strand — an author edits them with the film open. */
    private void applySettings(PhysicsWorld physics)
    {
        FormChain config = FormChains.get(this.form);

        float gravity = config.gravity();

        if (gravity != this.lastGravity)
        {
            for (Segment segment : this.segments)
            {
                physics.getBodies().setGravityFactor(segment.id, gravity);
            }

            this.lastGravity = gravity;
        }

        float stiffness = config.stiffness();
        float damping = config.damping();
        float falloff = config.falloff();
        float bend = config.bend();
        int steps = physics.getCollisionSteps();

        if (stiffness != this.lastStiffness || damping != this.lastDamping || falloff != this.lastFalloff)
        {
            for (Joint joint : this.joints)
            {
                PhysicsJoints.tune(joint.constraint(), stiffness, damping, joint.index(), joint.count(), 1F - falloff);
            }

            this.lastFalloff = falloff;
        }

        if (bend != this.lastBend)
        {
            for (Joint joint : this.joints)
            {
                joint.constraint().setNormalHalfConeAngle((float) Math.toRadians(bend));
                joint.constraint().setPlaneHalfConeAngle((float) Math.toRadians(bend));
            }

            this.lastBend = bend;
        }

        /* The knob's larger half: what the bones themselves shed. Pushed here as well as at build
         * time, or an author would drag the slider through a whole take and see only the springs
         * answer. The sub-step count is part of the rate's arithmetic, so a changed quality
         * setting re-pushes the same knob too. */
        if (damping != this.lastDamping || steps != this.dampedSteps)
        {
            float rate = PhysicsMath.bodyDamping(damping, steps);

            for (Segment segment : this.segments)
            {
                segment.body().getMotionProperties().setLinearDamping(rate);
                segment.body().getMotionProperties().setAngularDamping(rate);
            }

            this.dampedSteps = steps;
        }

        this.lastStiffness = stiffness;
        this.lastDamping = damping;
    }

    /** The velocity blend every driven body here uses — the reasoning lives in {@link BodyDrive}. */
    private void drive(BodyInterface bodies, Segment segment, float authority)
    {
        if (this.drive.apply(bodies, segment.id, this.scratchPosition, this.scratchRotation, authority))
        {
            return;
        }

        if (!this.misfed)
        {
            this.misfed = true;

            BBSPhysics.LOGGER.warn(
                "The drive for the chain bone '{}' of '{}' came out unusable — {} — so the strand is left to itself. The pose it is pulled towards is broken.",
                segment.bone, this.form.getDisplayName(), this.drive.describe());
        }
    }

    /**
     * Runs right after the world stepped: reads every strand bone, expresses it in the model's own
     * group space and writes it into the recording — the ragdoll's conversion, step for step (§10.1),
     * because the renderer substitutes both through the same applier.
     */
    @Override
    public void record(PhysicsWorld physics, ProjectScene scene, PhysicsCache cache, int tick)
    {
        float authority = PhysicsForms.getAuthority(this.form);

        if (!this.baseValid)
        {
            this.translation.zero();
            this.orientation.identity();

            for (Segment segment : this.segments)
            {
                cache.write(tick, segment.channel, this.translation, this.orientation, PhysicsCache.SILENT);
            }

            return;
        }

        BodyInterface bodies = physics.getBodies();

        for (Segment segment : this.segments)
        {
            bodies.getPositionAndRotation(segment.id, this.scratchPosition, this.scratchRotation);

            if (!SceneMath.isPoseFinite(this.scratchPosition, this.scratchRotation))
            {
                if (!this.lost)
                {
                    this.lost = true;

                    BBSPhysics.LOGGER.warn("The chain bone '{}' of '{}' left the world at tick {}; it is drawn from its keyframes from here on.", segment.bone, this.form.getDisplayName(), tick);
                }

                this.translation.zero();
                this.orientation.identity();

                cache.write(tick, segment.channel, this.translation, this.orientation, PhysicsCache.SILENT);

                continue;
            }

            SceneMath.toBonePivotFrame(scene, this.scratchPosition, this.scratchRotation, this.baseInverse, this.poseFrame, this.translation, this.orientation);

            cache.write(tick, segment.channel, this.translation, this.orientation, authority);
        }
    }

    /**
     * Puts the recorded strands for {@code tick} into the model's state, as a jump, and tells the
     * bake the model has bones to read off — the same way the ragdoll does, since the bake runs
     * the substitution for both at once.
     */
    @Override
    public void bake(PhysicsCache cache, int tick, PhysicsBake bake)
    {
        this.readCache(cache, tick, true);

        if (this.recorded)
        {
            bake.bones(this.form, this.formPath);
        }
    }

    /** Hands the renderer the recorded strands for the frame being drawn. */
    @Override
    public void readCache(PhysicsCache cache, int tick, boolean teleport)
    {
        boolean jumped = teleport || !this.recorded;
        boolean recorded = false;
        float authority = 1F;

        for (Segment segment : this.segments)
        {
            if (cache.read(tick, segment.channel, this.translation, this.orientation))
            {
                float own = cache.readAuthority(tick, segment.channel);

                this.state.set(segment.bone, this.translation, this.orientation, own, jumped);

                authority = recorded ? Math.min(authority, own) : own;
                recorded = true;
            }
        }

        this.recorded = recorded;

        this.state.setRecorded(recorded);
        this.state.setAuthority(authority, jumped);
    }

    /** Whether the simulation lost a strand bone on the tick it last recorded. */
    @Override
    public boolean isLost()
    {
        return this.lost;
    }

    /** The model frame, including physical ancestor forms, used to record the bone poses. */
    @Override
    public void captureFrame(RigUpdate update)
    {
        MatrixCacheEntry entry = update.matrices == null ? null : update.matrices.get(this.formPath);

        if (entry == null || entry.matrix() == null)
        {
            this.baseValid = false;

            return;
        }

        this.base.set(update.actorWorld).mul(entry.matrix()).rotateY(MathUtils.PI);

        this.baseInverse.set(this.base).invert();
        this.baseValid = true;
    }

    /** Lets go of the form: the strands go back to being drawn from their keyframes. */
    @Override
    public void release()
    {
        FormChains.setState(this.form, null);
    }

    /**
     * Which layer a segment belongs in: the props layer while it is loose and collides, the bone
     * layer while the animation owns it, and the layer that meets nothing when the author has given
     * it no shape — a strand with no markup swings through everything, deliberately.
     */
    private static int layer(boolean collides, boolean kinematic)
    {
        if (!collides)
        {
            return PhysicsLayers.GHOST;
        }

        return kinematic ? PhysicsLayers.BONE : PhysicsLayers.MOVING;
    }

    /**
     * One claimed bone as a strand segment. {@code collides} is whether the Collision tab gave it
     * a shape.
     */
    private record Segment(String bone, String path, int id, Body body, int sub, int channel, boolean collides)
    {}

    /** A kinematic handle following a bone that has no body of its own — see {@link #anchorFor}. */
    private record Pin(String path, int id, Body body, int sub)
    {}

    /** What a strand's top was jointed to, and its subgroup — for the collision excuse. */
    /**
     * One joint with where it sits along its own strand: the root of a strand is 0 and the tip is
     * {@code count - 1}, which is what the spring's falloff is measured on. Kept rather than
     * recomputed because an author dragging the stiffness slider re-tunes every joint per tick.
     */
    private record Joint(SwingTwistConstraint constraint, int index, int count)
    {}

    private record Anchor(Body body, int sub)
    {}
}
