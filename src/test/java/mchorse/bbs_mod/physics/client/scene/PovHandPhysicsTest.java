package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.Body;
import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.BoxShape;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.physics.client.collision.CollisionCollector;
import mchorse.bbs_mod.physics.engine.KinematicDrive;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.physics.engine.PhysicsWorld;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Headless checks for POV camera-to-world projection and Jolt kinematic-vs-dynamic collision
 * isolation across replays.
 */
public final class PovHandPhysicsTest
{
    public static void main(String[] args) throws Exception
    {
        StructureDestructionCheck.loadJolt();
        testCameraWorldCardinalDirections();
        testPovKinematicPushesOtherReplayButNotOwnGroup();
        testReplayToggleResolvesWithoutCollisionMarkup();

        System.out.println("PovHandPhysicsTest passed");
    }


    private static void testCameraWorldCardinalDirections()
    {
        assertLookDir(0F, 0F, 0F, 0F, 1F, "yaw 0 looks +Z");
        assertLookDir(90F, 0F, -1F, 0F, 0F, "yaw 90 looks -X");
        assertLookDir(180F, 0F, 0F, 0F, -1F, "yaw 180 looks -Z");
        assertLookDir(-90F, 0F, 1F, 0F, 0F, "yaw -90 looks +X");
        assertLookDir(0F, 90F, 0F, -1F, 0F, "pitch +90 looks -Y (down)");
        assertLookDir(0F, -90F, 0F, 1F, 0F, "pitch -90 looks +Y (up)");

        Matrix4f cameraWorld = PovHandPhysicsPose.computeCameraWorld(10D, 65D, -4D, 0F, 0F);
        Vector3f handInFront = cameraWorld.transformPosition(new Vector3f(0F, 0F, -1F));

        assertNear(handInFront.x, 10F, "hand X");
        assertNear(handInFront.y, 65F, "hand Y");
        assertNear(handInFront.z, -3F, "hand Z (1m in front along +Z)");
    }


    private static void testPovKinematicPushesOtherReplayButNotOwnGroup()
    {
        double otherZ = sweepPovHandAgainstDynamic(false);

        if (otherZ <= 1.2D)
        {
            throw new AssertionError("Expected POV kinematic hand to shove other replay's dynamic body along +Z, got z=" + otherZ);
        }

        double ownZ = sweepPovHandAgainstDynamic(true);

        if (Math.abs(ownZ - 0.8D) > 0.01D)
        {
            throw new AssertionError("Expected POV kinematic hand to ignore own replay's ragdoll group, got z=" + ownZ);
        }
    }


    private static void testReplayToggleResolvesWithoutCollisionMarkup()
    {
        ModelForm form = new ModelForm();

        form.model.set("player/steve");

        if (PovHandPhysicsPose.resolvePhysicsForm(false, true, null, form) != null)
        {
            throw new AssertionError("Unmarked replay with povHandPhysics=false must not resolve a POV physics form");
        }

        if (PovHandPhysicsPose.resolvePhysicsForm(false, false, form, form) != null)
        {
            throw new AssertionError("Unmarked customBase with povHandPhysics=false must not resolve a POV physics form");
        }

        Form resolved = PovHandPhysicsPose.resolvePhysicsForm(true, true, null, form);

        if (resolved != form)
        {
            throw new AssertionError("Replay with povHandPhysics=true must resolve its POV hand form without manual Collision markup");
        }

        List<CollisionCollector.Piece> auto = new ArrayList<>();

        PovHandRig.appendAutoMeasuredPieces(form, auto);

        if (auto.size() != 1 || !"right_arm".equals(auto.get(0).path()))
        {
            throw new AssertionError("Expected single fallback right_arm piece when model cache is absent, got " + auto.size());
        }

        PovHandRig.appendAutoMeasuredPieces(form, auto);

        if (auto.size() != 1)
        {
            throw new AssertionError("Expected auto-measure not to duplicate existing right_arm piece, got " + auto.size());
        }
    }


    private static double sweepPovHandAgainstDynamic(boolean sameGroup)
    {
        try (PhysicsWorld world = new PhysicsWorld())
        {
            world.setGravity(0F);

            BodyInterface bodies = world.getBodies();
            ActorCollisionGroup povGroup = new ActorCollisionGroup(1, 4);
            ActorCollisionGroup targetGroup = sameGroup ? povGroup : new ActorCollisionGroup(2, 4);

            int povHandSub = povGroup.claimBone();
            int targetSub = targetGroup.claimPart();

            povGroup.seal();

            if (!sameGroup)
            {
                targetGroup.seal();
            }

            BodyCreationSettings handSettings = new BodyCreationSettings(
                new BoxShape(0.3F, 0.3F, 0.3F), new RVec3(0D, 1D, 0D), Quat.sIdentity(),
                EMotionType.Kinematic, PhysicsLayers.BONE
            );
            handSettings.setCollisionGroup(povGroup.of(povHandSub));
            Body handBody = world.createBody(handSettings);
            int handId = handBody.getId();
            bodies.addBody(handId, EActivation.Activate);

            BodyCreationSettings targetSettings = new BodyCreationSettings(
                new BoxShape(0.3F, 0.3F, 0.3F), new RVec3(0D, 1D, 0.8D), Quat.sIdentity(),
                EMotionType.Dynamic, PhysicsLayers.MOVING
            );
            targetSettings.setCollisionGroup(targetGroup.of(targetSub));
            int targetId = world.createAndAddBody(targetSettings, EActivation.Activate);

            KinematicDrive drive = new KinematicDrive();
            drive.setDeltaTime(world.getDeltaTime());

            for (int tick = 1; tick <= 8; tick++)
            {
                Matrix4f cameraWorld = PovHandPhysicsPose.computeCameraWorld(0D, 1D, 0D, 0F, 0F);
                Vector3f pos = cameraWorld.transformPosition(new Vector3f(0F, 0F, -0.2F * tick));

                drive.move(bodies, handId, new RVec3(pos.x, pos.y, pos.z), Quat.sIdentity());
                world.step();
            }

            return bodies.getCenterOfMassPosition(targetId).zz();
        }
    }


    private static void assertLookDir(float yaw, float pitch, float ex, float ey, float ez, String label)
    {
        Matrix4f m = PovHandPhysicsPose.computeCameraWorld(0D, 0D, 0D, yaw, pitch);
        Vector3f dir = m.transformDirection(new Vector3f(0F, 0F, -1F));

        if (Math.abs(dir.x - ex) > 1.0e-4F || Math.abs(dir.y - ey) > 1.0e-4F || Math.abs(dir.z - ez) > 1.0e-4F)
        {
            throw new AssertionError(label + ": expected (" + ex + "," + ey + "," + ez + ") got (" + dir.x + "," + dir.y + "," + dir.z + ")");
        }
    }


    private static void assertNear(float actual, float expected, String label)
    {
        if (Math.abs(actual - expected) > 1.0e-4F)
        {
            throw new AssertionError(label + ": expected " + expected + " got " + actual);
        }
    }
}
