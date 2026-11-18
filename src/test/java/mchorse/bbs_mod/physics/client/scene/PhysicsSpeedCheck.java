package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BoxShape;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import mchorse.bbs_mod.physics.engine.BodyDrive;
import mchorse.bbs_mod.physics.engine.KinematicDrive;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.physics.engine.PhysicsTimeline;
import mchorse.bbs_mod.physics.engine.PhysicsWorld;
import mchorse.bbs_mod.physics.engine.SwingWindow;

/** Native integration checks: film ticks stay fixed while physical time changes. */
public final class PhysicsSpeedCheck
{
    public static void main(String[] args) throws Exception
    {
        StructureDestructionCheck.loadJolt();

        double normal = fall(1F, 40);
        double slow = fall(0.5F, 40);
        double fast = fall(2F, 40);

        require(slow > normal && normal > fast, "Speed must change distance fallen at the same film tick");
        require(Math.abs(normal - fall(2F, 20)) < 0.01D, "Equal physical time must match at 2x");
        require(Math.abs(normal - fall(0.5F, 80)) < 0.2D, "Equal physical time must match at 0.5x within integration tolerance");

        for (float speed : new float[] {0.1F, 0.5F, 1F, 2F, 4F})
        {
            follow(speed);
        }

        System.out.println("PhysicsSpeedCheck passed: time scaling, kinematic following, dynamic drive and release at 0.1x-4x.");
    }


    private static double fall(float speed, int ticks)
    {
        try (PhysicsWorld world = new PhysicsWorld())
        {
            world.setSpeed(speed);

            int id = body(world, EMotionType.Dynamic);
            PhysicsTimeline timeline = new PhysicsTimeline(world);

            for (int i = 0; i < ticks; i++)
            {
                timeline.step((tick) -> {});
            }

            require(timeline.getTick() == ticks, "Film tick must not be scaled");

            return world.getBodies().getPosition(id).yy();
        }
    }


    private static void follow(float speed)
    {
        try (PhysicsWorld world = new PhysicsWorld())
        {
            world.setSpeed(speed);
            world.setGravity(0F);
            require(world.getDeltaTime() / world.getIntegrationSteps() <= PhysicsWorld.TICK / 3F + 1e-6F, "Sub-step must not grow");

            int id = body(world, EMotionType.Kinematic);
            KinematicDrive move = new KinematicDrive();

            move.setDeltaTime(world.getDeltaTime());

            Quat rotation = Quat.sIdentity();

            move.move(world.getBodies(), id, new RVec3(0.1D, 0D, 0D), rotation);
            world.step();
            require(Math.abs(world.getBodies().getPosition(id).xx() - 0.1D) < 1e-4D, "Kinematic body must reach the film pose");

            world.getBodies().setMotionType(id, EMotionType.Dynamic, EActivation.Activate);

            BodyDrive drive = new BodyDrive();

            drive.setDeltaTime(world.getDeltaTime());
            drive.apply(world.getBodies(), id, new RVec3(0.2D, 0D, 0D), rotation, 1F);
            world.step();
            require(Math.abs(world.getBodies().getPosition(id).xx() - 0.2D) < 1e-4D, "Driven body must reach the film pose");

            SwingWindow swing = new SwingWindow();

            swing.setDeltaTime(world.getDeltaTime());
            swing.push(new RVec3(0D, 0D, 0D), rotation);
            swing.push(new RVec3(0.1D, 0D, 0D), rotation);
            require(swing.release(world.getBodies(), id), "Release should retain animated motion");
            world.step();
            require(Math.abs(world.getBodies().getPosition(id).xx() - 0.3D) < 1e-4D, "Release must use the same physical time as the drive");
        }
    }


    private static int body(PhysicsWorld world, EMotionType type)
    {
        BodyCreationSettings settings = new BodyCreationSettings(new BoxShape(0.1F, 0.1F, 0.1F), new RVec3(), Quat.sIdentity(), type, PhysicsLayers.MOVING);

        settings.setLinearDamping(0F);
        settings.setAngularDamping(0F);

        return world.getBodies().createAndAddBody(settings, EActivation.Activate);
    }


    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
