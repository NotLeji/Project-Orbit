package mchorse.bbs_mod.physics.client.scene;

import java.util.List;

import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.mcp.workspace.McpProjectController;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.physics.BBSPhysics;
import mchorse.bbs_mod.physics.BBSPhysicsSettings;
import mchorse.bbs_mod.physics.collision.FormCollisions;
import mchorse.bbs_mod.physics.engine.JoltEngine;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.actions.ImpulseActionClip;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.utils.clips.Clip;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Keeps one {@link ProjectScene} per running film and takes the four calls BBS makes into it.
 *
 * <p>Scenes are keyed by the controller object rather than by the film's id, because the editor
 * throws its controller away and builds a new one whenever the cast changes — two controllers for
 * the same film are two different scenes, and treating them as one would hand a rebuilt cast the
 * old simulation.</p>
 *
 * <p>Nothing in here is allowed to take BBS down with it. The calls arrive from inside BBS's own
 * tick and render — it posts them there itself (see {@code FilmEvents}) — so an exception would
 * land in the middle of the host's frame. Every entry point therefore catches, reports once and drops the scene: a film
 * without physics is a far better outcome than a film that crashes the game.</p>
 */
public class ProjectScenes
{
    private static final Map<BaseProjectController, ProjectScene> SCENES = new IdentityHashMap<>();

    /** Films with no simulation: do not rescan their form trees on every tick. */
    private static final Set<BaseProjectController> EMPTY = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * Controllers whose scene threw on the way up or on the way forward.
     *
     * <p>Without this the report above is not the whole story. {@link #onTick} builds a scene for a
     * controller it has not seen yet, so a film that throws while assembling is assembled again on
     * the very next tick — and assembling collects the world's blocks, tens of thousands of boxes,
     * from scratch each time. What the author sees is not a line in the log but a game that
     * crawls, which is how one broken form reads as "the addon is slow". So a failure is
     * remembered: reported once, then the film plays without physics until something happens that
     * could plausibly have fixed it — the cast is rebuilt, or the author edits the film.</p>
     */
    private static final Set<BaseProjectController> FAILED = Collections.newSetFromMap(new IdentityHashMap<>());

    private ProjectScenes()
    {}

    private static boolean isEnabled()
    {
        return BBSPhysicsSettings.enabled != null && BBSPhysicsSettings.enabled.get() && JoltEngine.available();
    }

    /** The film's cast was assembled or rebuilt: the old simulation no longer describes it. */
    public static void onSetup(BaseProjectController controller)
    {
        drop(controller);
        dropOthersOf(controller);

        /* Construction is deferred until onTick. Repeated cast notifications before that tick
         * must not each allocate a Jolt world and collect the same Minecraft blocks. */
    }

    private static void create(BaseProjectController controller)
    {
        try
        {
            dropOthersOf(controller);

            if (!hasSimulation(controller.film))
            {
                EMPTY.add(controller);
                return;
            }

            if (!isEnabled())
            {
                FAILED.add(controller);
                return;
            }

            ProjectScene scene = new ProjectScene(controller);

            SCENES.put(controller, scene);

            BBSPhysics.LOGGER.info("Physics scene is up for film \"{}\": {} bodies around ({}, {}, {}), on world collision from {} blocks.",
                controller.film == null ? "?" : controller.film.getId(),
                scene.getWorld().getBodyCount(),
                scene.getOriginX(), scene.getOriginY(), scene.getOriginZ(),
                scene.getWorldBoxes());
        }
        catch (Throwable e)
        {
            BBSPhysics.LOGGER.error("Failed to build a physics scene for a film, it will play without physics.", e);

            fail(controller);
        }
    }

    /** The film reached {@code tick} and every actor is already updated to it. */
    public static void onTick(BaseProjectController controller, int tick)
    {
        if (BBSPhysicsSettings.enabled == null || !BBSPhysicsSettings.enabled.get())
        {
            /* Switched off while a film was running. The scene goes now rather than at shutdown:
             * a Jolt world is native memory, and "physics is off" should mean the addon is not
             * holding any. It builds itself again on the next tick if it is switched back on. */
            drop(controller);

            return;
        }

        ProjectScene scene = SCENES.get(controller);

        if (scene == null)
        {
            if (FAILED.contains(controller) || EMPTY.contains(controller))
            {
                return;
            }

            /* A controller that started ticking without ever announcing its cast — build the scene
             * on first sight rather than never. */
            create(controller);

            scene = SCENES.get(controller);

            if (scene == null)
            {
                return;
            }
        }

        else if (scene.needsRebuild())
        {
            /* The author changed how much of the world takes part. That is the set of bodies, not
             * their state, so no amount of re-simulating fixes it — the scene is assembled again,
             * here, rather than at the next time the cast happens to change. */
            onSetup(controller);
            create(controller);

            scene = SCENES.get(controller);

            if (scene == null)
            {
                return;
            }
        }

        try
        {
            scene.tick(tick);
        }
        catch (Throwable e)
        {
            BBSPhysics.LOGGER.error("A physics scene failed to reach tick {} and was dropped.", tick, e);

            fail(controller);
        }
    }

    /**
     * The editor changed one value of a film — a keyframe, a form, a track.
     *
     * <p>Only the scenes of <em>that</em> film start over, and only when the value is something the
     * simulation reads (see {@link SceneEdits}): a label, a colour or a shadow changes nothing
     * physical, and a re-simulation for it was the bar going grey for no reason. A value that
     * belongs to no film — the model editor, a setting — is not a film edit at all.</p>
     */
    public static void onFilmEdited(BaseValue value)
    {
        if (value == null)
        {
            return;
        }

        Project film = SceneEdits.filmOf(value);

        if (film == null)
        {
            return;
        }

        if (value != film && !SceneEdits.matters(value.getPath().strings) && !requiresRebuild(value, film, hasAnyPovRig(film)))
        {
            return;
        }

        onFilmEdited(film, List.of(value));
    }


    public static void onFilmEdited(Project film, List<BaseValue> values)
    {
        boolean hasExistingPovRig = hasAnyPovRig(film);
        boolean significant = false;
        boolean rebuild = false;
        boolean impulseEdit = true;

        for (BaseValue value : values)
        {
            boolean structural = requiresRebuild(value, film, hasExistingPovRig);

            if (value != film && !structural && !SceneEdits.matters(value.getPath().strings))
            {
                continue;
            }

            significant = true;
            rebuild |= structural;
            boolean impulse = false;

            for (BaseValue parent = value; parent != null && parent != film; parent = parent.getParent())
            {
                if (parent instanceof ImpulseActionClip)
                {
                    impulse = true;

                    break;
                }
            }

            impulseEdit &= impulse;
        }

        if (!significant)
        {
            return;
        }

        FAILED.removeIf(controller -> sameFilm(controller.film, film));
        EMPTY.removeIf(controller -> sameFilm(controller.film, film));

        Iterator<Map.Entry<BaseProjectController, ProjectScene>> scenes = SCENES.entrySet().iterator();

        while (scenes.hasNext())
        {
            Map.Entry<BaseProjectController, ProjectScene> entry = scenes.next();
            Project other = entry.getKey().film;

            /* Identity first, then the id: the editor and its controller normally share the very
             * same film object, but a controller rebuilt around a reloaded film would not. */
            if (sameFilm(other, film))
            {
                if (!hasSimulation(other))
                {
                    BaseProjectController controller = entry.getKey();
                    entry.getValue().close();
                    scenes.remove();
                    EMPTY.add(controller);
                }
                else if (rebuild)
                {
                    /* POV base-form/clip/collision edits change the Jolt body set itself; drop
                     * the scene so the next tick rebuilds PovHandRig cleanly. */
                    entry.getValue().close();
                    scenes.remove();
                }
                else
                {
                    entry.getValue().invalidate(impulseEdit);
                }
            }
        }
    }

    /** The film's actors have been drawn; the scene may draw its own things into the same pass. */
    public static void onRender(BaseProjectController controller, WorldRenderContext context)
    {
        ProjectScene scene = SCENES.get(controller);

        if (scene == null || BBSPhysicsSettings.debug == null || !BBSPhysicsSettings.debug.get() || !isEnabled())
        {
            return;
        }

        try
        {
            SceneDebugRenderer.render(scene, context);
        }
        catch (Throwable e)
        {
            BBSPhysics.LOGGER.error("A physics scene failed to draw its debug overlay and was dropped.", e);

            /* Remembered as a failure, not merely dropped: rebuilding the scene is no answer to a
             * drawing bug, so the next tick would build it again only for the next frame to throw
             * again — the same crawl as a scene that cannot be assembled. */
            fail(controller);
        }
    }

    /** The live scene of this controller, or null when it has none. */
    public static ProjectScene get(BaseProjectController controller)
    {
        return controller == null ? null : SCENES.get(controller);
    }

    /**
     * What the simulation of this film is doing, or null when it has none — physics switched off,
     * a controller without a scene, or a film that failed to build one.
     */
    public static SceneStatus getStatus(BaseProjectController controller)
    {
        ProjectScene scene = controller == null ? null : SCENES.get(controller);

        return scene == null ? null : scene.getStatus();
    }

    /**
     * The same, found by the film itself rather than by its controller — for the editor's UI, which
     * knows which film it is showing but not which controller is playing it.
     *
     * <p>Identity first, then the film's id: the editor's panel and its controller normally hold
     * the very same object, but a controller rebuilt around a reloaded film would not, and a cache
     * bar that silently vanished after a reload would be a puzzle rather than a signal.</p>
     */
    public static SceneStatus getStatus(Project film)
    {
        if (film == null)
        {
            return null;
        }

        ProjectScene byId = null;

        for (Map.Entry<BaseProjectController, ProjectScene> entry : SCENES.entrySet())
        {
            BaseProjectController controller = entry.getKey();

            if (controller.film == film)
            {
                return entry.getValue().getStatus();
            }

            if (controller.film != null && controller.film.getId().equals(film.getId()))
            {
                byId = entry.getValue();
            }
        }

        return byId == null ? null : byId.getStatus();
    }

    /** The film is gone. */
    public static void onShutdown(BaseProjectController controller)
    {
        drop(controller);
    }

    private static void drop(BaseProjectController controller)
    {
        ProjectScene scene = SCENES.remove(controller);

        if (scene != null)
        {
            scene.close();
        }

        /* Forgetting the controller means forgetting why it has no scene as well. Every fresh
         * attempt starts here — {@link #onSetup} drops before it builds — so the mark being set
         * after the drop, by {@link #fail}, is what makes an attempt one attempt. */
        FAILED.remove(controller);
        EMPTY.remove(controller);
    }

    /** The scene is gone and is not to be built again until an edit or a rebuilt cast says so. */
    private static void fail(BaseProjectController controller)
    {
        drop(controller);

        FAILED.add(controller);
    }

    /**
     * Closes scenes belonging to earlier controllers of the same film.
     *
     * <p>The film editor does not reuse its controller: every rebuild of the cast constructs a
     * brand new {@code FilmEditorController} and drops the previous one on the floor, without ever
     * shutting it down. Keyed by controller identity, that would leave a Jolt world — native
     * memory a garbage collector will never come back for — behind on every edit. One film has one
     * live controller, so any other controller holding a scene for this film is a leftover.</p>
     */
    private static void dropOthersOf(BaseProjectController controller)
    {
        if (controller.film == null)
        {
            return;
        }

        String filmId = controller.film.getId();

        SCENES.entrySet().removeIf((entry) ->
        {
            BaseProjectController other = entry.getKey();
            boolean stale = isStale(controller, filmId, other);

            if (stale)
            {
                entry.getValue().close();
            }

            return stale;
        });

        /* A leftover that failed holds no scene, so the sweep above never sees it — and a mark left
         * behind keeps a discarded controller, its film and its cast alive for as long as the game
         * runs. The mark is the leftover's only trace, so it is swept on the same terms. */
        FAILED.removeIf((other) -> isStale(controller, filmId, other));
        EMPTY.removeIf((other) -> isStale(controller, filmId, other));
    }

    private static boolean hasAnyPovRig(Project film)
    {
        if (film == null)
        {
            return false;
        }

        for (Map.Entry<BaseProjectController, ProjectScene> entry : SCENES.entrySet())
        {
            if (sameFilm(entry.getKey().film, film) && entry.getValue().hasPovHandRig())
            {
                return true;
            }
        }

        return false;
    }


    private static boolean requiresRebuild(BaseValue value, Project film, boolean hasExistingPovRig)
    {
        if (value == null)
        {
            return false;
        }

        if (isPovClipValue(value, film))
        {
            return true;
        }

        if (film != null && value == film.camera && (hasPovClip(film) || hasExistingPovRig))
        {
            return true;
        }

        List<String> segments = value.getPath().strings;

        for (String segment : segments)
        {
            if (segment.equals("pov_base_form") || segment.equals("fp")
                || segment.equals("pov_hand_physics") || segment.equals(FormCollisions.KEY))
            {
                return true;
            }

            if (hasExistingPovRig && segment.equals("parts"))
            {
                return true;
            }
        }

        return false;
    }


    private static boolean hasPovClip(Project film)
    {
        if (film == null || film.camera == null)
        {
            return false;
        }

        for (Clip clip : film.camera.get())
        {
            if (clip instanceof PovClip)
            {
                return true;
            }
        }

        return false;
    }


    private static boolean isPovClipValue(BaseValue value, Project film)
    {
        for (BaseValue current = value; current != null && current != film; current = current.getParent())
        {
            if (current instanceof PovClip)
            {
                return true;
            }
        }

        return false;
    }

    /** Reads authored flags only: no model loading, matrix evaluation or native initialization. */
    private static boolean hasSimulation(Project film)
    {
        if (film != null)
        {
            for (Character replay : film.replays.getList())
            {
                if (replay.enabled.get() && PhysicsForms.isSimulatedTree(replay.form.get()))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean sameFilm(Project other, Project film)
    {
        return other == film || other != null && other.getId().equals(film.getId());
    }

    private static boolean isStale(BaseProjectController controller, String filmId, BaseProjectController other)
    {
        return other != controller
            && other.film != null
            && filmId.equals(other.film.getId())
            && (controller instanceof McpProjectController) == (other instanceof McpProjectController);
    }

    /**
     * Closes every scene. Called when the client leaves a world, where controllers are dropped
     * without shutting down and their native worlds would otherwise be left behind.
     */
    public static void clear()
    {
        Iterator<ProjectScene> it = SCENES.values().iterator();

        while (it.hasNext())
        {
            it.next().close();
            it.remove();
        }

        FAILED.clear();
        EMPTY.clear();
    }

    public static int getSceneCount()
    {
        return SCENES.size();
    }
}
