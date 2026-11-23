package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.Body;
import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import com.github.stephengold.joltjni.readonly.ConstShape;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.physics.client.collision.CollisionCollector;
import mchorse.bbs_mod.physics.client.collision.JoltShapes;
import mchorse.bbs_mod.physics.engine.KinematicDrive;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.physics.engine.PhysicsWorld;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Kinematic Jolt bodies built from a POV replay's first-person hand and bodypart form
 * ({@code pov_base_form}), sharing the replay's {@link ActorCollisionGroup} so POV hands
 * push other replays' physics models without self-colliding with the POV actor's own physics.
 */
public final class PovHandRig implements SceneRig
{
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final double PARKED_Y = -10_000D;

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
        if (workingForm == null || entity == null)
        {
            return Collections.emptyList();
        }

        FormRenderer<?> renderer = FormUtilsClient.getRenderer(workingForm);

        if (renderer == null)
        {
            return Collections.emptyList();
        }

        FilmScene.ensureAnimators(workingForm);

        MatrixCache matrices = renderer.collectMatrices(entity, 0F);

        if (matrices == null)
        {
            return Collections.emptyList();
        }

        return CollisionCollector.collectActor(workingForm, matrices);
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
