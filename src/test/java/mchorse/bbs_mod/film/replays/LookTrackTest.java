package mchorse.bbs_mod.film.replays;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.film.replays.LookAtHelper;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/**
 * Headless unit verification test asserting dedicated LookTrack channel isolation,
 * rotation offset delta application, legacy data migration, and look channel reset.
 */
public class LookTrackTest
{
    private static int failures;


    public static void main(String[] args)
    {
        KeyframeFactories.setup();
        testChannelRegistration();
        testApplyLookDelta();
        testLegacyDataMigration();
        testResetLookPreservesBaseRotation();
        testComputeForReplayAndLookAt();
        testBatchUndoGuard();
        testReentrantBatchUndoGuard();
        if (failures > 0)
        {
            throw new AssertionError(failures + " LookTrack checks failed");
        }

        System.out.println("LookTrackTest: all checks passed!");
    }


    private static void testChannelRegistration()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("test_channels");
        KeyframeChannel<Double> lookYaw = LookTrack.getOrCreateLookYaw(keyframes);
        KeyframeChannel<Double> lookPitch = LookTrack.getOrCreateLookPitch(keyframes);

        check(lookYaw != null, "Look yaw channel exists");
        check(lookPitch != null, "Look pitch channel exists");
        check(LookTrack.TRACK_LOOK_YAW.equals(lookYaw.getId()), "Look yaw channel id is bbs:look_yaw");
        check(LookTrack.TRACK_LOOK_PITCH.equals(lookPitch.getId()), "Look pitch channel id is bbs:look_pitch");
        check(keyframes.yaw != lookYaw, "Look yaw does not clobber base yaw channel");
        check(keyframes.pitch != lookPitch, "Look pitch does not clobber base pitch channel");
    }


    private static void testApplyLookDelta()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("test_apply");
        keyframes.yaw.insert(0.0F, 10.0D);
        keyframes.pitch.insert(0.0F, 20.0D);

        KeyframeChannel<Double> lookYaw = LookTrack.getOrCreateLookYaw(keyframes);
        KeyframeChannel<Double> lookPitch = LookTrack.getOrCreateLookPitch(keyframes);

        lookYaw.insert(0.0F, 15.0D);
        lookPitch.insert(0.0F, -5.0D);

        IEntity entity = createMockEntity();
        keyframes.apply(0.0F, entity);

        check(Math.abs(entity.getYaw() - 25.0F) < 0.001F, "Entity yaw has look delta applied (10 + 15 = 25)");
        check(Math.abs(entity.getPitch() - 15.0F) < 0.001F, "Entity pitch has look delta applied (20 - 5 = 15)");
        check(Math.abs(keyframes.yaw.interpolate(0.0F) - 10.0D) < 0.001D, "Base yaw keyframe untouched");
        check(Math.abs(keyframes.pitch.interpolate(0.0F) - 20.0D) < 0.001D, "Base pitch keyframe untouched");
    }


    private static void testLegacyDataMigration()
    {
        MapType data = new MapType();
        KeyframeChannel<Double> legacyYaw = new KeyframeChannel<>(LookTrack.LEGACY_LOOK_YAW, KeyframeFactories.DOUBLE);
        legacyYaw.insert(0.0F, 45.0D);
        data.put(LookTrack.LEGACY_LOOK_YAW, legacyYaw.toData());

        KeyframeChannel<Double> legacyPitch = new KeyframeChannel<>(LookTrack.LEGACY_LOOK_PITCH, KeyframeFactories.DOUBLE);
        legacyPitch.insert(0.0F, -30.0D);
        data.put(LookTrack.LEGACY_LOOK_PITCH, legacyPitch.toData());

        ReplayKeyframes loaded = new ReplayKeyframes("test_legacy");
        loaded.fromData(data);

        KeyframeChannel<Double> lookYaw = LookTrack.getOrCreateLookYaw(loaded);
        KeyframeChannel<Double> lookPitch = LookTrack.getOrCreateLookPitch(loaded);

        check(lookYaw != null && !lookYaw.isEmpty(), "Migrated look yaw channel not empty");
        check(lookPitch != null && !lookPitch.isEmpty(), "Migrated look pitch channel not empty");
        check(Math.abs(lookYaw.interpolate(0.0F) - 45.0D) < 0.001D, "Legacy look yaw value migrated correctly");
        check(Math.abs(lookPitch.interpolate(0.0F) - -30.0D) < 0.001D, "Legacy look pitch value migrated correctly");
    }


    private static void testResetLookPreservesBaseRotation()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("actor_reset");
        keyframes.yaw.insert(0.0F, 120.0D);
        keyframes.pitch.insert(0.0F, 15.0D);

        KeyframeChannel<Double> lookYaw = LookTrack.getOrCreateLookYaw(keyframes);
        KeyframeChannel<Double> lookPitch = LookTrack.getOrCreateLookPitch(keyframes);

        lookYaw.insert(0.0F, 30.0D);
        lookPitch.insert(0.0F, 10.0D);

        check(LookTrack.hasLookKeys(keyframes), "Has look keys before reset");

        LookAtHelper.resetLook(keyframes);

        check(!LookTrack.hasLookKeys(keyframes), "Look keys cleared after reset");
        check(lookYaw.isEmpty(), "Look yaw is empty");
        check(lookPitch.isEmpty(), "Look pitch is empty");
        check(!keyframes.yaw.isEmpty(), "Base yaw is preserved");
        check(!keyframes.pitch.isEmpty(), "Base pitch is preserved");
        check(Math.abs(keyframes.yaw.interpolate(0.0F) - 120.0D) < 0.001D, "Base yaw value preserved");
        check(Math.abs(keyframes.pitch.interpolate(0.0F) - 15.0D) < 0.001D, "Base pitch value preserved");

        IEntity entity = createMockEntity();
        keyframes.apply(0.0F, entity);

        check(Math.abs(entity.getYaw() - 120.0F) < 0.001F, "Entity yaw matches base yaw after reset");
        check(Math.abs(entity.getPitch() - 15.0F) < 0.001F, "Entity pitch matches base pitch after reset");
    }


    private static void testComputeForReplayAndLookAt()
    {
        ReplayKeyframes src = new ReplayKeyframes("src");
        src.x.insert(0.0F, 0.0D);
        src.y.insert(0.0F, 0.0D);
        src.z.insert(0.0F, 0.0D);
        src.yaw.insert(0.0F, 10.0D);
        src.pitch.insert(0.0F, 20.0D);

        ReplayKeyframes target = new ReplayKeyframes("target");
        target.x.insert(0.0F, 0.0D);
        target.y.insert(0.0F, 10.0D);
        target.z.insert(0.0F, 10.0D);

        LookAtHelper.BakedReplay baked = LookAtHelper.computeForKeyframes(src, target, 0.0F, true, null);
        check(baked != null, "Baked replay generated");
        baked.apply();

        KeyframeChannel<Double> lookYaw = LookTrack.getOrCreateLookYaw(src);
        KeyframeChannel<Double> lookPitch = LookTrack.getOrCreateLookPitch(src);

        check(lookYaw != null && !lookYaw.isEmpty(), "Look yaw baked");
        check(lookPitch != null && !lookPitch.isEmpty(), "Look pitch baked");
        check(Math.abs(src.yaw.interpolate(0.0F) - 10.0D) < 0.001D, "Base yaw keyframe still untouched after bake");
        check(Math.abs(src.pitch.interpolate(0.0F) - 20.0D) < 0.001D, "Base pitch keyframe still untouched after bake");

        IEntity entity = createMockEntity();
        src.apply(0.0F, entity);

        check(Math.abs(entity.getYaw() - 0.0F) < 0.01F, "Entity yaw correctly oriented toward target");
        check(Math.abs(entity.getPitch() - -45.0F) < 0.01F, "Entity pitch correctly oriented toward target");
    }



    private static void testBatchUndoGuard()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("test_batch_undo");
        UIFormUndoHandler handler = new UIFormUndoHandler(new UIElement());

        keyframes.preCallback(handler::handlePreValues);

        KeyframeChannel<Double> lookYaw = LookTrack.getOrCreateLookYaw(keyframes);

        handler.submitUndo(true);
        UIFormUndoHandler.setBatchLock(true);

        try
        {
            for (int t = 0; t < 10; t++)
            {
                lookYaw.insertInheriting((float) t, (double) t * 5.0D);
                handler.submitUndo();
            }

            check(handler.getUndoManager().getTotalUndos() == 0, "Batch lock suppresses intermediate per-frame undo pushes");
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);
        }

        handler.submitUndo(true);
        check(handler.getUndoManager().getTotalUndos() == 1, "Forced submit after unlock pushes single undo entry");
    }

    private static void testReentrantBatchUndoGuard()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("test_reentrant_batch");
        UIFormUndoHandler handler = new UIFormUndoHandler(new UIElement());

        keyframes.preCallback(handler::handlePreValues);

        KeyframeChannel<Double> lookYaw = LookTrack.getOrCreateLookYaw(keyframes);

        handler.submitUndo(true);
        UIFormUndoHandler.setBatchLock(true);
        UIFormUndoHandler.setBatchLock(true);

        try
        {
            lookYaw.insertInheriting(0F, 15.0D);
            UIFormUndoHandler.setBatchLock(false);
            handler.submitUndo();
            check(handler.getUndoManager().getTotalUndos() == 0, "Releasing inner batch lock keeps outer batch lock active");
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);
        }

        handler.submitUndo(true);
        check(handler.getUndoManager().getTotalUndos() == 1, "Releasing outer batch lock allows final forced undo commit");
    }


    private static IEntity createMockEntity()
    {
        Map<String, Object> props = new HashMap<>();
        props.put("extraVariables", new float[10]);

        return (IEntity) Proxy.newProxyInstance(
            IEntity.class.getClassLoader(),
            new Class<?>[] {IEntity.class},
            (proxy, method, args) ->
            {
                String name = method.getName();

                if (name.startsWith("set") && args != null && args.length == 1)
                {
                    String prop = Character.toLowerCase(name.charAt(3)) + name.substring(4);
                    props.put(prop, args[0]);

                    return null;
                }

                if (name.startsWith("get") && (args == null || args.length == 0))
                {
                    String prop = Character.toLowerCase(name.charAt(3)) + name.substring(4);
                    Object val = props.get(prop);

                    if (val != null)
                    {
                        return val;
                    }

                    if (method.getReturnType() == float.class)
                    {
                        return 0.0F;
                    }

                    if (method.getReturnType() == double.class)
                    {
                        return 0.0D;
                    }

                    if (method.getReturnType() == int.class)
                    {
                        return 0;
                    }

                    if (method.getReturnType() == boolean.class)
                    {
                        return false;
                    }

                    return null;
                }

                if (name.equals("isMainHandInHotbar"))
                {
                    return true;
                }
                if (name.equals("getExtraVariables"))
                {
                    return props.get("extraVariables");
                }

                if (method.getReturnType() == float.class)
                {
                    return 0.0F;
                }

                if (method.getReturnType() == double.class)
                {
                    return 0.0D;
                }

                if (method.getReturnType() == int.class)
                {
                    return 0;
                }

                if (method.getReturnType() == boolean.class)
                {
                    return false;
                }

                return null;
            }
        );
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
