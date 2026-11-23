package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.Body;
import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import com.github.stephengold.joltjni.readonly.ConstShape;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.physics.client.collision.CollisionCollector;
import mchorse.bbs_mod.physics.client.collision.CollisionShapes;
import mchorse.bbs_mod.physics.client.collision.JoltShapes;
import mchorse.bbs_mod.physics.collision.CollisionKind;
import mchorse.bbs_mod.physics.engine.KinematicDrive;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.physics.engine.PhysicsWorld;
import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.utils.StringUtils;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Kinematic Jolt bodies built from a POV replay's first-person hand and bodypart form
 * ({@code pov_base_form}), sharing the replay's {@link ActorCollisionGroup} so POV hands
 * push other replays' physics models without self-colliding with the POV actor's own physics.
 */
public final class PovHandRig implements SceneRig
{
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final double PARKED_Y = -10_000D;
    private static final float FALLBACK_HAND_HALF = 0.14F;
    private static final float FALLBACK_PART_HALF = 0.18F;

    private final Replay replay;
    private final IEntity entity;
    private final Form workingForm;
    private final List<Part> parts = new ArrayList<>();
    private final KinematicDrive move = new KinematicDrive();

    private final Matrix4f worldMatrix = new Matrix4f();
    private final Vector3f translation = new Vector3f();
    private final Quaternionf orientation = new Quaternionf();
    private final RVec3 target = new RVec3();
    private final Quat targetRotation = new Quat();


    public static List<CollisionCollector.Piece> collectPieces(Form workingForm, IEntity entity)
    {
        return collectPieces(workingForm, entity, false);
    }


    public static List<CollisionCollector.Piece> collectPieces(Form workingForm, IEntity entity, boolean autoMeasure)
    {
        if (workingForm == null || entity == null)
        {
            return Collections.emptyList();
        }

        FormRenderer<?> renderer = FormUtilsClient.getRenderer(workingForm);
        List<CollisionCollector.Piece> pieces = new ArrayList<>();

        if (renderer != null)
        {
            FilmScene.ensureAnimators(workingForm);

            MatrixCache matrices = renderer.collectMatrices(entity, 0F);

            if (matrices != null)
            {
                pieces.addAll(CollisionCollector.collectActor(workingForm, matrices));
            }
        }

        if (autoMeasure)
        {
            appendAutoMeasuredPieces(workingForm, pieces);
        }

        return pieces;
    }


    static void appendAutoMeasuredPieces(Form workingForm, List<CollisionCollector.Piece> pieces)
    {
        Set<String> existing = new HashSet<>();

        for (CollisionCollector.Piece piece : pieces)
        {
            existing.add(piece.path());
        }

        boolean addedHand = false;

        if (workingForm instanceof ModelForm modelForm)
        {
            ModelInstance instance = resolveModelInstance(modelForm);
            IModel model = instance == null ? null : instance.model;

            if (model != null)
            {
                addedHand |= appendAutoArmBranch(model, instance.getFpMain(), HandBoneUtils.resolveMainBone(workingForm), existing, pieces);
                addedHand |= appendAutoArmBranch(model, instance.getFpOffhand(), HandBoneUtils.resolveOffhandBone(workingForm), existing, pieces);
            }
        }

        if (!addedHand)
        {
            String mainBone = HandBoneUtils.resolveMainBone(workingForm);

            if (mainBone != null && !mainBone.isEmpty() && existing.add(mainBone))
            {
                pieces.add(fallbackBoxPiece(mainBone, FALLBACK_HAND_HALF));
            }
        }

        for (BodyPart part : workingForm.parts.getAllTyped())
        {
            Form partForm = part.getForm();

            if (partForm == null)
            {
                continue;
            }

            appendAutoBodyPart(part, partForm, existing, pieces);
        }
    }


    private static boolean appendAutoArmBranch(IModel model, ArmorSlot slot, String fallbackBone,
        Set<String> existing, List<CollisionCollector.Piece> pieces)
    {
        String rootGroup = resolveArmGroup(model, slot, fallbackBone);

        if (rootGroup == null)
        {
            return false;
        }

        Vector3f scale = slotScale(slot);
        boolean added = false;

        if (model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (!isInBranch(group, rootGroup) || existing.contains(group.id))
                {
                    continue;
                }

                List<CollisionShapes.SubShape> shapes = CollisionShapes.measure(model, group.id, scale);

                if (!shapes.isEmpty())
                {
                    existing.add(group.id);
                    pieces.add(new CollisionCollector.Piece(group.id, group.id, shapes));
                    added = true;
                }
            }
        }
        else if (!existing.contains(rootGroup))
        {
            List<CollisionShapes.SubShape> shapes = CollisionShapes.measure(model, rootGroup, scale);

            if (!shapes.isEmpty())
            {
                existing.add(rootGroup);
                pieces.add(new CollisionCollector.Piece(rootGroup, rootGroup, shapes));
                added = true;
            }
        }

        return added;
    }


    private static void appendAutoBodyPart(BodyPart part, Form partForm, Set<String> existing, List<CollisionCollector.Piece> pieces)
    {
        String partId = part.getId();
        boolean measuredAny = false;

        if (partForm instanceof ModelForm modelForm)
        {
            ModelInstance instance = resolveModelInstance(modelForm);
            IModel model = instance == null ? null : instance.model;

            if (model != null)
            {
                Vector3f scale = safeScale(part.transform.get().scale);

                for (String bone : model.getAllGroupKeys())
                {
                    String path = StringUtils.combinePaths(partId, bone);

                    if (existing.contains(path))
                    {
                        measuredAny = true;

                        continue;
                    }

                    List<CollisionShapes.SubShape> shapes = CollisionShapes.measure(model, bone, scale);

                    if (!shapes.isEmpty())
                    {
                        existing.add(path);
                        pieces.add(new CollisionCollector.Piece(path, bone, shapes));
                        measuredAny = true;
                    }
                }
            }
        }

        if (!measuredAny && !existing.contains(partId))
        {
            existing.add(partId);
            pieces.add(fallbackBoxPiece(partId, FALLBACK_PART_HALF));
        }
    }


    private static ModelInstance resolveModelInstance(ModelForm form)
    {
        return BBSModClient.getModels() == null ? null : ModelFormRenderer.getModel(form);
    }


    private static String resolveArmGroup(IModel model, ArmorSlot slot, String fallbackBone)
    {
        if (slot != null && !slot.group.isEmpty() && model.getAllGroupKeys().contains(slot.group))
        {
            return slot.group;
        }

        if (fallbackBone != null && !fallbackBone.isEmpty() && model.getAllGroupKeys().contains(fallbackBone))
        {
            return fallbackBone;
        }

        return null;
    }


    private static boolean isInBranch(ModelGroup group, String rootGroupId)
    {
        ModelGroup current = group;

        while (current != null)
        {
            if (current.id.equals(rootGroupId))
            {
                return true;
            }

            current = current.parent;
        }

        return false;
    }


    private static Vector3f slotScale(ArmorSlot slot)
    {
        return slot == null ? new Vector3f(1F) : safeScale(slot.transform.scale);
    }


    private static Vector3f safeScale(Vector3f raw)
    {
        if (raw == null || raw.x < 1.0e-4F || raw.y < 1.0e-4F || raw.z < 1.0e-4F)
        {
            return new Vector3f(1F);
        }

        return new Vector3f(raw);
    }


    private static CollisionCollector.Piece fallbackBoxPiece(String path, float half)
    {
        CollisionShapes.SubShape box = new CollisionShapes.SubShape(
            CollisionKind.BOX,
            new Vector3f(half, half, half),
            new Vector3f(),
            new Quaternionf()
        );

        return new CollisionCollector.Piece(path, path, List.of(box));
    }


    public static PovHandRig build(PhysicsWorld physics, Replay replay, IEntity entity, Form workingForm,
        List<CollisionCollector.Piece> pieces, FilmScene scene, ActorCollisionGroup group)
    {
        if (workingForm == null || pieces == null || pieces.isEmpty())
        {
            return null;
        }

        PovHandRig rig = new PovHandRig(replay, entity, workingForm);
        BodyInterface bodies = physics.getBodies();

        for (CollisionCollector.Piece piece : pieces)
        {
            ConstShape shape = JoltShapes.build(piece.shapes());

            if (shape == null)
            {
                continue;
            }

            BodyCreationSettings settings = new BodyCreationSettings(shape, new RVec3(0D, PARKED_Y, 0D), Quat.sIdentity(), EMotionType.Kinematic, PhysicsLayers.BONE);
            int sub = group.claimBone();

            settings.setFriction(0.6F);
            settings.setCollisionGroup(group.of(sub));

            Body body = physics.createBody(settings);
            int id = body.getId();

            bodies.addBody(id, EActivation.Activate);
            rig.parts.add(new Part(piece.path(), id, body, sub));

            SceneBody debug = new SceneBody(id, 0.2F, 0.9F, 0.8F);

            debug.addShapes(piece.shapes());
            scene.addDebugBody(debug);
        }

        return rig.parts.isEmpty() ? null : rig;
    }


    private PovHandRig(Replay replay, IEntity entity, Form workingForm)
    {
        this.replay = replay;
        this.entity = entity;
        this.workingForm = workingForm;
    }


    @Override
    public boolean usesActorPose()
    {
        return false;
    }


    @Override
    public void update(RigUpdate update)
    {
        this.move.setDeltaTime(update.physics.getDeltaTime());

        if (this.parts.isEmpty())
        {
            return;
        }

        FilmScene scene = update.scene;
        BodyInterface bodies = update.physics.getBodies();
        float exactTick = this.replay.getTick(scene.getPoseTick());
        Map<String, Matrix4f> worldMatrices = PovHandPhysicsPose.evaluateWorldMatrices(this.replay, this.entity, this.workingForm, exactTick);

        for (Part part : this.parts)
        {
            Matrix4f world = worldMatrices.get(part.path);

            if (world == null)
            {
                this.target.set(0D, PARKED_Y, 0D);
                this.targetRotation.set(0F, 0F, 0F, 1F);
                this.move.place(bodies, part.id, this.target, this.targetRotation);

                continue;
            }

            SceneMath.toScenePose(IDENTITY, world, scene, this.worldMatrix, this.translation, this.orientation, this.target, this.targetRotation);

            if (update.reset)
            {
                this.move.place(bodies, part.id, this.target, this.targetRotation);
            }
            else
            {
                this.move.move(bodies, part.id, this.target, this.targetRotation);
            }
        }
    }


    public record Part(String path, int id, Body body, int sub)
    {}
}
