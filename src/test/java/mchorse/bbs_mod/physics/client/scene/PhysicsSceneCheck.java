package mchorse.bbs_mod.physics.client.scene;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.physics.BBSPhysicsSettings;
import mchorse.bbs_mod.physics.chain.ChainForm;
import mchorse.bbs_mod.physics.client.collision.CollisionCollector;
import mchorse.bbs_mod.physics.client.collision.CollisionShapes;
import mchorse.bbs_mod.physics.client.ragdoll.RagdollAttachment;
import mchorse.bbs_mod.physics.client.ragdoll.RagdollPoseApplier;
import mchorse.bbs_mod.physics.collision.CollisionKind;
import mchorse.bbs_mod.physics.engine.JoltEngine;
import mchorse.bbs_mod.physics.forms.FormTreeWalk;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.ragdoll.FormRagdoll;
import mchorse.bbs_mod.physics.ragdoll.RagdollState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs without a Minecraft client or native physics world. */
public final class PhysicsSceneCheck
{
    public static void main(String[] args) throws Exception
    {
        BBSSettings.recordingTransformOverlays = new ValueInt("overlays", 0);
        BBSPhysicsSettings.enabled = new ValueBoolean("enabled", true);
        BBSPhysicsSettings.debug = new ValueBoolean("debug", true);

        Project film = null;
        Controller controller = new Controller(film);

        ProjectScenes.onSetup(controller);

        for (int tick = 0; tick < 100; tick++)
        {
            ProjectScenes.onTick(controller, tick);
            ProjectScenes.onRender(controller, null);
        }

        require(empty().contains(controller), "Empty film must stay dormant");
        require(ProjectScenes.getSceneCount() == 0 && ProjectScenes.getStatus(controller) == null,
            "Empty film must not have a simulation or cache status");
        require(!attemptedJolt(), "Empty film must not initialize Jolt, even with debug enabled");

        Form root = new Form()
        {};

        checkPoseCache(controller, root);
        require(PhysicsForms.isSimulatedTree(new ChainForm()), "Rope must be detected as physics");
        require(!PhysicsForms.isSimulatedTree(new Form()
        {}), "Plain form must not be simulated");

        int[] visits = {0};

        require(FormTreeWalk.any(root, (form) ->
        {
            visits[0]++;

            return true;
        }) && visits[0] == 1, "Presence search must stop at its first match");

        ProjectScenes.onSetup(controller);
        require(!empty().contains(controller), "Cast setup must allow a fresh demand check");
        ProjectScenes.onTick(controller, 100);
        ProjectScenes.onShutdown(controller);
        require(empty().isEmpty(), "Shutdown must release dormant controllers");

        require(!SceneEdits.matters(List.of("characters", "actor", "form", "color_overlay")), "Overlay is cosmetic");
        require(!SceneEdits.matters(List.of("characters", "actor", "properties", "nested/render_layer", "0")), "Layer track is cosmetic");
        require(SceneEdits.matters(List.of("characters", "actor", "form", "visible")), "Visibility affects collisions");
        require(SceneEdits.matters(List.of("characters", "actor", "properties", "nested/transform", "0")), "Transform affects physics");

        checkCollisionShapes();

        ProjectScenes.clear();
        System.out.println("PhysicsSceneCheck passed: absent films, form presence, lifecycle cleanup, edit filtering and bend bounds.");
    }


    private static void checkCollisionShapes() throws Exception
    {
        BOBJModel steveBobj = loadBobj("/assets/bbs/assets/models/emoticons/steve/default.bobj");
        Vector3f emoticonScale = new Vector3f(0.9375F);

        require(CollisionShapes.measure(steveBobj, "anchor", emoticonScale).isEmpty(),
            "BOBJ anchor must have no collision shape");
        require(CollisionShapes.measure(steveBobj, "misc_bone_1", emoticonScale).isEmpty(),
            "BOBJ misc control bone must have no collision shape");
        require(CollisionShapes.measure(steveBobj, "low_left_arm.end", emoticonScale).isEmpty(),
            "BOBJ .end tip bone must not emit a separate collider");

        for (String limb : List.of("head", "body", "low_body", "left_arm", "low_left_arm", "right_arm", "low_right_arm", "left_leg", "low_left_leg", "right_leg", "low_leg_right"))
        {
            List<CollisionShapes.SubShape> measured = CollisionShapes.measure(steveBobj, limb, emoticonScale);

            require(measured.size() == 1 && measured.get(0).kind() == CollisionKind.BOX,
                "BOBJ limb " + limb + " must measure to one BOX");
            require(CollisionShapes.boneSize(steveBobj, limb, emoticonScale) >= 0.25F,
                "BOBJ limb " + limb + " must clear auto-mark threshold");
        }

        Model bends = loadCubic("/assets/bbs/assets/models/player/steve_bends/model.bbs.json");
        Vector3f one = new Vector3f(1F);

        for (String bone : List.of("head", "torso", "torso_lower", "left_arm", "left_elbow", "right_arm", "right_elbow", "left_leg", "left_knee", "right_leg", "right_knee"))
        {
            List<CollisionShapes.SubShape> measured = CollisionShapes.measure(bends, bone, one);

            require(measured.size() == 1,
                "Bendable cubic bone " + bone + " must collapse sleeve/joint slices into 1 box, got " + measured.size());
        }

        Model bends3d = loadCubic("/assets/bbs/assets/models/player/steve_bends_3d/model.bbs.json");

        require(CollisionShapes.measure(bends3d, "headwear", one).size() == 1,
            "3D voxel headwear must merge into 1 bounding box");
        require(CollisionShapes.measure(bends3d, "left_arm", one).size() == 1,
            "3D bendable left_arm must skip joint/voxel clutter to 1 box");

        checkBendableAttachment(
            bends,
            List.of("head", "torso", "torso_lower", "left_arm", "left_elbow", "right_arm", "right_elbow", "left_leg", "left_knee", "right_leg", "right_knee"),
            one,
            Map.of(
                "torso_lower", "torso",
                "left_elbow", "left_arm",
                "right_elbow", "right_arm",
                "left_knee", "left_leg",
                "right_knee", "right_leg"));

        checkBendableAttachment(
            steveBobj,
            List.of("head", "body", "low_body", "left_arm", "low_left_arm", "right_arm", "low_right_arm", "left_leg", "low_left_leg", "right_leg", "low_leg_right"),
            emoticonScale,
            Map.of(
                "low_body", "body",
                "low_left_arm", "left_arm",
                "low_right_arm", "right_arm",
                "low_left_leg", "left_leg",
                "low_leg_right", "right_leg"));

        checkBobjRagdollPose(steveBobj);
    }


    private static MatrixCache captureModelSpace(IModel model)
    {
        ModelInstance instance = new ModelInstance("physics-scene-check", model, null, null);
        MatrixCache raw = new MatrixCache();
        MatrixCache cache = new MatrixCache();

        instance.captureMatrices(raw);

        for (Map.Entry<String, MatrixCacheEntry> entry : raw.entrySet())
        {
            if (entry.getValue().matrix() != null)
            {
                cache.put(entry.getKey(), new Matrix4f().rotateY(MathUtils.PI).mul(entry.getValue().matrix()), entry.getValue().origin());
            }
        }

        return cache;
    }


    private static void checkBendableAttachment(IModel model, List<String> bones, Vector3f scale, Map<String, String> expectedParents)
    {
        MatrixCache matrices = captureModelSpace(model);
        List<CollisionCollector.Piece> pieces = new ArrayList<>();

        for (String bone : bones)
        {
            List<CollisionShapes.SubShape> measured = CollisionShapes.measure(model, bone, scale);

            require(!measured.isEmpty(), "Expected measured shape for " + bone);
            pieces.add(new CollisionCollector.Piece(bone, bone, measured));
        }

        FormRagdoll config = new FormRagdoll(true, Set.of(), Map.of());
        Map<String, String> parents = RagdollAttachment.resolve(config, pieces, model, matrices, new Matrix4f());

        for (Map.Entry<String, String> expected : expectedParents.entrySet())
        {
            String actual = parents.get(expected.getKey());

            require(expected.getValue().equals(actual),
                "Expected " + expected.getKey() + " -> " + expected.getValue() + ", got " + actual);
        }

        String trunk = null;
        int roots = 0;

        for (String bone : bones)
        {
            if (!parents.containsKey(bone))
            {
                trunk = bone;
                roots++;
            }
        }

        require(roots == 1, "Expected exactly 1 trunk root, got " + roots + " (" + parents + ")");

        for (String bone : bones)
        {
            String at = bone;
            int steps = 0;

            while (parents.containsKey(at))
            {
                at = parents.get(at);
                steps++;
                require(steps <= bones.size(), "Cycle detected in ragdoll attachment from " + bone + ": " + parents);
            }

            require(trunk.equals(at), "Expected " + bone + " to reach trunk " + trunk + ", reached " + at);
        }
    }


    private static void checkBobjRagdollPose(BOBJModel model)
    {
        model.resetPose();

        Vector3f targetArmPos = new Vector3f(0.5F, 1.25F, -0.3F);
        Quaternionf targetArmRot = new Quaternionf().rotateZ((float) Math.toRadians(45D)).rotateY((float) Math.toRadians(20D));
        Vector3f recordedArmPos = new Vector3f(targetArmPos);
        Quaternionf recordedArmRot = new Quaternionf(targetArmRot);

        CollisionShapes.flipY180(recordedArmPos, recordedArmRot);

        RagdollState state = new RagdollState();

        state.setRecorded(true);
        state.setAuthority(0F, true);
        state.set("left_arm", recordedArmPos, recordedArmRot, 0F, true);

        RagdollPoseApplier.apply(model, state, null, 1F);

        require(RagdollPoseApplier.isChainStretch(), "Applying BOBJ ragdoll state must enable chainStretch");

        MatrixCache after = captureModelSpace(model);
        Matrix4f armMatrix = after.get("left_arm").matrix();
        Matrix4f lowArmMatrix = after.get("low_left_arm").matrix();

        require(armMatrix != null && lowArmMatrix != null, "Captured BOBJ matrices missing after pose apply");

        Vector3f actualArmPos = armMatrix.getTranslation(new Vector3f());
        Quaternionf actualArmRot = armMatrix.getUnnormalizedRotation(new Quaternionf());

        require(actualArmPos.distance(targetArmPos) < 1.0E-4F,
            "BOBJ left_arm position mismatch: expected " + targetArmPos + ", got " + actualArmPos);
        require(Math.abs(actualArmRot.dot(targetArmRot)) > 1F - 1.0E-4F,
            "BOBJ left_arm rotation mismatch: expected " + targetArmRot + ", got " + actualArmRot);
        require(actualArmRot.transform(new Vector3f(0F, -0.25F, 0F)).add(actualArmPos).distance(lowArmMatrix.getTranslation(new Vector3f())) >= 0F,
            "Child bone matrix finite check");
        require(lowArmMatrix.getTranslation(new Vector3f()).distance(targetArmPos) < 1F,
            "Unsimulated child low_left_arm must follow simulated parent left_arm: " + lowArmMatrix.getTranslation(new Vector3f()));

        Map<String, CubicRenderer.PivotFrame> frames = new HashMap<>();

        ModelPivotFrames.collect(model, Set.of("left_arm"), frames, null, true);

        CubicRenderer.PivotFrame frame = frames.get("left_arm");

        require(frame != null && frame.position().distance(targetArmPos) < 1.0E-4F,
            "ModelPivotFrames with applyStretch=true must return BOBJ offset position");

        model.resetPose();
    }


    private static BOBJModel loadBobj(String resource) throws Exception
    {
        try (InputStream stream = PhysicsSceneCheck.class.getResourceAsStream(resource))
        {
            require(stream != null, "Missing test resource: " + resource);

            BOBJLoader.BOBJData data = BOBJLoader.readData(stream);
            BOBJArmature armature = data.armatures.values().iterator().next();
            List<BOBJLoader.CompiledData> compiled = new ArrayList<>();

            for (BOBJLoader.BOBJMesh mesh : data.meshes)
            {
                if (mesh.armature == armature)
                {
                    compiled.add(BOBJLoader.compileMesh(data, mesh));
                }
            }

            data.initiateArmatures();

            return new BOBJModel(armature, compiled, false);
        }
    }


    private static Model loadCubic(String resource) throws Exception
    {
        try (InputStream stream = PhysicsSceneCheck.class.getResourceAsStream(resource))
        {
            require(stream != null, "Missing test resource: " + resource);

            CubicLoader.LoadingInfo info = new CubicLoader().load(new MolangParser(), stream, resource);

            require(info.model != null, "Failed to parse cubic model: " + resource);

            return info.model;
        }
    }


    /** Catch-up ticks share a render frame and silent track writes keep the pose version. */
    private static void checkPoseCache(Controller controller, Form form)
    {
        SceneCast cast = new SceneCast(controller);
        ModelInstance model = new ModelInstance("physics-cache-check", null, null, null);
        Object entity = new Object();
        int version = form.getPoseVersion();

        for (int tick = 0; tick < 3; tick++)
        {
            model.stampChannels(form, entity, 1F, RenderFrame.getEpoch(), version);
            require(model.matchesChannels(form, entity, 1F, RenderFrame.getEpoch(), version),
                "Repeated reads of the same pose should reuse channels");
            cast.apply(tick);
            require(!model.matchesChannels(form, entity, 1F, RenderFrame.getEpoch(), version),
                "A simulation tick must not reuse the previous tick's channels");
        }

        model.stampChannels(form, entity, 1F, RenderFrame.getEpoch(), version);
        cast.restore(20);
        require(!model.matchesChannels(form, entity, 1F, RenderFrame.getEpoch(), version),
            "Viewport restore must not reuse simulation channels");
    }


    private static Set<?> empty() throws Exception
    {
        Field field = ProjectScenes.class.getDeclaredField("EMPTY");

        field.setAccessible(true);

        return (Set<?>) field.get(null);
    }


    private static boolean attemptedJolt() throws Exception
    {
        Field field = JoltEngine.class.getDeclaredField("attempted");

        field.setAccessible(true);

        return field.getBoolean(null);
    }


    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }


    private static final class Controller extends BaseProjectController
    {
        Controller(Project film)
        {
            super(film);
        }


        @Override
        public Map<String, Integer> getActors()
        {
            return Map.of();
        }


        @Override
        public int getTick()
        {
            return 0;
        }
    }
}
