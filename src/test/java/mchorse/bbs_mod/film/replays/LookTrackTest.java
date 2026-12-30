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
import java.util.List;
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
        testLiveLookAtNonDestructive();
        testLiveLookAtWeightAndTargetKeyframing();
        testLiveLookAtSerializationAndReset();
        testKeyframeLookAtBatchNonDestructive();
        testIndexedLookAtParity();
        if (failures > 0)
        {
            throw new AssertionError(failures + " LookTrack checks failed");
        }

        System.out.println("LookTrackTest: all checks passed!");
    }


    private static void testChannelRegistration()
    {
        CharacterKeyframes keyframes = new CharacterKeyframes("test_channels");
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
        CharacterKeyframes keyframes = new CharacterKeyframes("test_apply");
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

        CharacterKeyframes loaded = new CharacterKeyframes("test_legacy");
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
        CharacterKeyframes keyframes = new CharacterKeyframes("actor_reset");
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
        CharacterKeyframes src = new CharacterKeyframes("src");
        src.x.insert(0.0F, 0.0D);
        src.y.insert(0.0F, 0.0D);
        src.z.insert(0.0F, 0.0D);
        src.yaw.insert(0.0F, 10.0D);
        src.pitch.insert(0.0F, 20.0D);

        CharacterKeyframes target = new CharacterKeyframes("target");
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


    private static void testIndexedLookAtParity()
    {
        Character observer = new Character("obs", null);
        Character target = new Character("tgt", null);

        observer.keyframes.x.insert(0F, 0D);
        observer.keyframes.y.insert(0F, 0D);
        observer.keyframes.z.insert(0F, 0D);
        target.keyframes.x.insert(0F, 10D);
        target.keyframes.y.insert(0F, 0D);
        target.keyframes.z.insert(0F, 10D);

        KeyframeChannel<LookAtTarget> lookAt = LookTrack.getOrCreateLookAt(observer.keyframes);

        lookAt.insert(0F, new LookAtTarget("tgt", 1D, true));

        List<Character> list = List.of(observer, target);
        Map<String, Character> byId = new HashMap<>();

        byId.put(observer.getId(), observer);
        byId.put(target.getId(), target);

        IEntity viaList = createMockEntity();
        IEntity viaMap = createMockEntity();

        observer.keyframes.apply(0F, viaList);
        LookTrack.applyLiveLookAt(observer, list, 0F, viaList, null);

        observer.keyframes.apply(0F, viaMap);
        LookTrack.applyLiveLookAt(observer, byId, 0F, viaMap, null);

        check(Math.abs(viaList.getYaw() - viaMap.getYaw()) < 1e-4F, "Indexed LookTrack yaw matches linear list lookup");
        check(Math.abs(viaList.getPitch() - viaMap.getPitch()) < 1e-4F, "Indexed LookTrack pitch matches linear list lookup");
    }



    private static void testBatchUndoGuard()
    {
        CharacterKeyframes keyframes = new CharacterKeyframes("test_batch_undo");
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
        CharacterKeyframes keyframes = new CharacterKeyframes("test_reentrant_batch");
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


    private static CharacterKeyframes createTestKeyframes(String id, double x, double y, double z, double yaw, double pitch)
    {
        CharacterKeyframes keyframes = new CharacterKeyframes(id);
        keyframes.x.insert(0F, x);
        keyframes.y.insert(0F, y);
        keyframes.z.insert(0F, z);
        keyframes.yaw.insert(0F, yaw);
        keyframes.headYaw.insert(0F, yaw);
        keyframes.bodyYaw.insert(0F, yaw);
        keyframes.pitch.insert(0F, pitch);

        return keyframes;
    }


    private static void testLiveLookAtNonDestructive()
    {
        CharacterKeyframes source = createTestKeyframes("src_actor", 0D, 0D, 0D, 25D, 15D);
        CharacterKeyframes target = createTestKeyframes("tgt_actor", 0D, 0D, 10D, 0D, 0D);
        Map<String, CharacterKeyframes> targets = Map.of("tgt_actor", target);

        KeyframeChannel<LookAtTarget> lookAt = LookTrack.getOrCreateLookAt(source);
        lookAt.insert(0F, new LookAtTarget("tgt_actor", 1D, true));

        IEntity entity = createMockEntity();
        source.apply(0F, entity);
        LookTrack.applyLiveLookAt(source, targets, 0F, entity, null);

        check(Math.abs(entity.getYaw() - 0F) < 0.01F, "Live LookAt aims yaw at south target");
        check(Math.abs(entity.getHeadYaw() - 0F) < 0.01F, "Live LookAt aims headYaw at south target");
        check(Math.abs(entity.getBodyYaw() - 0F) < 0.01F, "Live LookAt aims bodyYaw at south target");
        check(Math.abs(entity.getPitch() - 0F) < 0.01F, "Live LookAt aims pitch at level target");
        check(Math.abs(source.yaw.interpolate(0F) - 25D) < 0.001D, "Live LookAt preserves base yaw keyframe");
        check(Math.abs(source.pitch.interpolate(0F) - 15D) < 0.001D, "Live LookAt preserves base pitch keyframe");

        /* Moving the target dynamically updates aim without touching any source keyframe */
        target.x.insert(0F, 10D);
        target.y.insert(0F, 10D);
        target.z.insert(0F, 0D);

        source.apply(0F, entity);
        LookTrack.applyLiveLookAt(source, targets, 0F, entity, null);

        check(Math.abs(entity.getYaw() - -90F) < 0.01F, "Live LookAt tracks moved target yaw (-90)");
        check(Math.abs(entity.getPitch() - -45F) < 0.01F, "Live LookAt tracks moved target pitch (-45)");
    }


    private static void testLiveLookAtWeightAndTargetKeyframing()
    {
        CharacterKeyframes source = createTestKeyframes("src_blend", 0D, 0D, 0D, 90D, 0D);
        CharacterKeyframes target = createTestKeyframes("tgt_blend", 0D, 0D, 10D, 0D, 0D);
        Map<String, CharacterKeyframes> targets = Map.of("tgt_blend", target);

        KeyframeChannel<LookAtTarget> lookAt = LookTrack.getOrCreateLookAt(source);
        lookAt.insert(0F, new LookAtTarget("tgt_blend", 0D, true));
        lookAt.insert(10F, new LookAtTarget("tgt_blend", 1D, true));
        lookAt.insert(20F, new LookAtTarget("", 1D, true));

        IEntity entity = createMockEntity();
        source.apply(5F, entity);
        LookTrack.applyLiveLookAt(source, targets, 5F, entity, null);
        check(Math.abs(entity.getYaw() - 45F) < 0.05F, "LookAt weight=0.5 blends halfway from base yaw (90) to target (0)");

        source.apply(15F, entity);
        LookTrack.applyLiveLookAt(source, targets, 15F, entity, null);
        check(Math.abs(entity.getYaw() - 45F) < 0.05F, "Clearing target keyframe fades weight back to base yaw");

        source.apply(20F, entity);
        LookTrack.applyLiveLookAt(source, targets, 20F, entity, null);
        check(Math.abs(entity.getYaw() - 90F) < 0.05F, "At target=\"\" keyframe entity returns to base yaw");
    }


    private static void testLiveLookAtSerializationAndReset()
    {
        CharacterKeyframes source = createTestKeyframes("src_ser", 0D, 0D, 0D, 30D, -10D);
        KeyframeChannel<LookAtTarget> lookAt = LookTrack.getOrCreateLookAt(source);
        lookAt.insert(4F, new LookAtTarget("tgt_123", 0.75D, false));

        MapType data = source.toData().asMap();
        CharacterKeyframes loaded = new CharacterKeyframes("loaded");
        loaded.fromData(data);

        KeyframeChannel<LookAtTarget> loadedCh = LookTrack.getOrCreateLookAt(loaded);
        check(!loadedCh.isEmpty(), "LookAt channel persisted across serialization");
        LookAtTarget val = loadedCh.interpolate(4F);
        check("tgt_123".equals(val.replay) && Math.abs(val.weight - 0.75D) < 0.001D && !val.pitch, "LookAtTarget fields preserved across serialization");

        LookAtHelper.resetLook(loaded);
        check(!LookTrack.hasLookKeys(loaded), "resetLook clears bbs:look_at channel");
        check(Math.abs(loaded.yaw.interpolate(0F) - 30D) < 0.001D, "resetLook keeps base yaw untouched");
    }


    private static void testKeyframeLookAtBatchNonDestructive()
    {
        CharacterKeyframes source = createTestKeyframes("src_batch", 0D, 0D, 0D, 45D, 10D);

        LookAtHelper.insertLookAtKeyframe(source, 12F, "tgt_batch");

        KeyframeChannel<LookAtTarget> lookAt = LookTrack.getOrCreateLookAt(source);
        check(lookAt.getKeyframes().size() == 1, "insertLookAtKeyframe inserts LookAt keyframe");
        check(Math.abs(lookAt.get(0).getTick() - 12F) < 0.001F, "insertLookAtKeyframe inserts at cursor tick");
        check("tgt_batch".equals(lookAt.get(0).getValue().replay), "insertLookAtKeyframe points at target id");
        check(Math.abs(source.yaw.interpolate(12F) - 45D) < 0.001D, "insertLookAtKeyframe leaves base yaw untouched");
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
                    String prop = java.lang.Character.toLowerCase(name.charAt(3)) + name.substring(4);
                    props.put(prop, args[0]);

                    return null;
                }

                if (name.startsWith("get") && (args == null || args.length == 0))
                {
                    String prop = java.lang.Character.toLowerCase(name.charAt(3)) + name.substring(4);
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
