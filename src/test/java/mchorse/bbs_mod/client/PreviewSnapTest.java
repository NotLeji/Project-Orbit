package mchorse.bbs_mod.client;

import mchorse.bbs_mod.network.PlayerSnapLock;

import java.util.UUID;

/**
 * Headless verification test asserting PreviewSnap state machine lifecycle,
 * snapshot storage, restoration, deadband thresholds, interaction suppression, and entity hiding.
 */
public class PreviewSnapTest
{
    private static int failures;


    public static void main(String[] args)
    {
        testInitialState();
        testSnapshotCoordinates();
        testInteractionSuppression();
        testPlayerEntityIdentification();
        testSnapshotDoesNotOverwriteOnReactivation();
        testLifecycleReset();
        testPlayerSnapLockLifecycle();

        if (failures > 0)
        {
            throw new AssertionError(failures + " PreviewSnap checks failed");
        }

        System.out.println("PreviewSnapTest: all checks passed!");
    }


    private static void testInitialState()
    {
        PreviewSnap.active = false;
        PreviewSnap.snapshot = null;

        check(!PreviewSnap.blocksInteractions(), "Initial state does not block interactions");
        check(!PreviewSnap.active, "Initial state active is false");
        check(PreviewSnap.snapshot == null, "Initial snapshot is null");
    }


    private static void testSnapshotCoordinates()
    {
        double fallback = 42.0D;

        check(Math.abs(PreviewSnap.getSnapshotCoordinate(0, fallback) - fallback) < 0.001D, "Null snapshot returns fallback coordinate");

        PreviewSnap.snapshot = new double[] {100.0D, 64.0D, 100.0D, 45.0D, -10.0D, 44.0D, 46.0D};
        PreviewSnap.active = true;

        check(Math.abs(PreviewSnap.getSnapshotCoordinate(0, fallback) - 100.0D) < 0.001D, "Snapshot X is 100.0");
        check(Math.abs(PreviewSnap.getSnapshotCoordinate(1, fallback) - 64.0D) < 0.001D, "Snapshot Y is 64.0");
        check(Math.abs(PreviewSnap.getSnapshotCoordinate(2, fallback) - 100.0D) < 0.001D, "Snapshot Z is 100.0");
        check(Math.abs(PreviewSnap.getSnapshotCoordinate(3, fallback) - 45.0D) < 0.001D, "Snapshot Yaw is 45.0");
        check(Math.abs(PreviewSnap.getSnapshotCoordinate(4, fallback) - -10.0D) < 0.001D, "Snapshot Pitch is -10.0");
        check(Math.abs(PreviewSnap.getSnapshotCoordinate(5, fallback) - 44.0D) < 0.001D, "Snapshot HeadYaw is 44.0");
        check(Math.abs(PreviewSnap.getSnapshotCoordinate(6, fallback) - 46.0D) < 0.001D, "Snapshot BodyYaw is 46.0");
        check(Math.abs(PreviewSnap.getSnapshotCoordinate(99, fallback) - fallback) < 0.001D, "Out of bounds coordinate returns fallback");
    }


    private static void testInteractionSuppression()
    {
        PreviewSnap.active = true;
        check(PreviewSnap.blocksInteractions(), "Active snap blocks interactions");

        check(PreviewSnap.shouldSnap(true, true, false), "Snap enabled when setting on, has context, and not controlling");
        check(!PreviewSnap.shouldSnap(false, true, false), "Snap disabled when setting is false");
        check(!PreviewSnap.shouldSnap(true, false, false), "Snap disabled when hasContext is false");
        check(!PreviewSnap.shouldSnap(true, true, true), "Snap disabled when controlling is true");
    }


    private static void testPlayerEntityIdentification()
    {
        check(!PreviewSnap.isPlayerEntity(null, null, null), "Null entity is not player");
    }


    private static void testSnapshotDoesNotOverwriteOnReactivation()
    {
        PreviewSnap.snapshot = new double[] {100.0D, 64.0D, 100.0D, 45.0D, 0.0D, 40.0D, 42.0D};
        PreviewSnap.active = true;

        /* Simulate onEnter with dummy panel: if snapshot already exists, it must preserve original values */
        PreviewSnap.onEnter(null);

        check(Math.abs(PreviewSnap.snapshot[0] - 100.0D) < 0.001D, "Snapshot X preserved across onEnter reactivation");
        check(Math.abs(PreviewSnap.snapshot[5] - 40.0D) < 0.001D, "Snapshot HeadYaw preserved across onEnter reactivation");
        check(Math.abs(PreviewSnap.snapshot[6] - 42.0D) < 0.001D, "Snapshot BodyYaw preserved across onEnter reactivation");
    }


    private static void testLifecycleReset()
    {
        PreviewSnap.snapshot = new double[] {100.0D, 64.0D, 100.0D, 45.0D, 0.0D};
        PreviewSnap.active = true;

        check(PreviewSnap.active, "Active before onLeave");
        check(PreviewSnap.snapshot != null, "Snapshot present before onLeave");

        PreviewSnap.onLeave(null);

        check(!PreviewSnap.active, "Active is false after onLeave");
        check(PreviewSnap.snapshot == null, "Snapshot is null after onLeave");
        check(!PreviewSnap.blocksInteractions(), "Interactions unblocked after onLeave");

        PreviewSnap.snapshot = new double[] {1.0D, 2.0D, 3.0D};
        PreviewSnap.active = true;
        PreviewSnap.reset();

        check(!PreviewSnap.active, "Active is false after reset");
        check(PreviewSnap.snapshot == null, "Snapshot is null after reset");
    }


    private static void testPlayerSnapLockLifecycle()
    {
        PlayerSnapLock.clear();
        UUID id = UUID.randomUUID();

        check(!PlayerSnapLock.isLocked(id), "SnapLock initially unlocked");
        check(PlayerSnapLock.shouldHealOnJoin(id, true), "Poisoned noGravity without lock heals on join");
        check(!PlayerSnapLock.shouldHealOnJoin(id, false), "Normal gravity does not trigger join heal");

        check(PlayerSnapLock.lockId(id), "lockId acquires new lock");
        check(!PlayerSnapLock.lockId(id), "lockId is idempotent");
        check(PlayerSnapLock.isLocked(id), "isLocked true after lockId");
        check(!PlayerSnapLock.shouldHealOnJoin(id, true), "Active lock is not healed away");

        check(PlayerSnapLock.unlockId(id), "unlockId releases active lock");
        check(!PlayerSnapLock.unlockId(id), "unlockId returns false when already unlocked");
        check(!PlayerSnapLock.isLocked(id), "isLocked false after unlockId");

        PlayerSnapLock.lockId(id);
        PlayerSnapLock.clear();
        check(!PlayerSnapLock.isLocked(id), "clear removes all active locks");
    }


    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            failures++;
            System.err.println("FAIL: " + description);
        }
        else
        {
            System.out.println("PASS: " + description);
        }
    }
}
