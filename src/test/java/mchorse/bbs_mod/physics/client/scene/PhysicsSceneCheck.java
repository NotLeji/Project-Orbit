package mchorse.bbs_mod.physics.client.scene;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.physics.BBSPhysicsSettings;
import mchorse.bbs_mod.physics.chain.ChainForm;
import mchorse.bbs_mod.physics.client.collision.CollisionShapes;
import mchorse.bbs_mod.physics.collision.CollisionKind;
import mchorse.bbs_mod.physics.engine.JoltEngine;
import mchorse.bbs_mod.physics.forms.FormTreeWalk;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import org.joml.Vector3f;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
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

        Film film = null;
        Controller controller = new Controller(film);

        FilmScenes.onSetup(controller);

        for (int tick = 0; tick < 100; tick++)
        {
            FilmScenes.onTick(controller, tick);
            FilmScenes.onRender(controller, null);
        }

        require(empty().contains(controller), "Empty film must stay dormant");
        require(FilmScenes.getSceneCount() == 0 && FilmScenes.getStatus(controller) == null,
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

        FilmScenes.onSetup(controller);
        require(!empty().contains(controller), "Cast setup must allow a fresh demand check");
        FilmScenes.onTick(controller, 100);
        FilmScenes.onShutdown(controller);
        require(empty().isEmpty(), "Shutdown must release dormant controllers");

        require(!SceneEdits.matters(List.of("replays", "actor", "form", "color_overlay")), "Overlay is cosmetic");
        require(!SceneEdits.matters(List.of("replays", "actor", "properties", "nested/render_layer", "0")), "Layer track is cosmetic");
        require(SceneEdits.matters(List.of("replays", "actor", "form", "visible")), "Visibility affects collisions");
        require(SceneEdits.matters(List.of("replays", "actor", "properties", "nested/transform", "0")), "Transform affects physics");

        checkCollisionShapes();

        FilmScenes.clear();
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
        Field field = FilmScenes.class.getDeclaredField("EMPTY");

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


    private static final class Controller extends BaseFilmController
    {
        Controller(Film film)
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
