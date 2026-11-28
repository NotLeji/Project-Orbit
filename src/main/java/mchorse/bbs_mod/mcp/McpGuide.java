package mchorse.bbs_mod.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Bundled MCP workflow instructions and classpath-backed filmmaking guides
 * served via MCP initialize instructions, resources/list+read, and bbs_guide.
 */
public class McpGuide
{
    public static final String SERVER_INSTRUCTIONS = String.join("\n",
        "BBS Orbit MCP Server (Minecraft 1.21.1, 20 ticks/sec).",
        "Follow this 5-phase filmmaking workflow and NEVER guess tool names, parameter keys, models, bones, or world heights:",
        "1. Discover: call bbs_session_status, mc_world_scan(action='heightmap'), bbs_model_search + bbs_model_inspect before placing actors, cameras, or poses.",
        "2. Isolate: after bbs_film_create(id), immediately call bbs_ai_workspace(action='open_film', id). Keep default target='ai_workspace'/'ai'; never call bbs_ui_open_dashboard or target='user_ui'/'user_screen' unless mcpAllowUserControl is enabled.",
        "3. Build: call bbs_guide(topic) or read bbs://guide/<topic> (film-camera-export, actors-animation-pov, world-lights-physics, ai-player-workspace-vision) before calling unfamiliar tools. Key rules: use id (not film), replayIndex (not replay/replayId), steps in bbs_batch/bbs_script, entries in bbs_keyframes_add_bulk, exact lowercase interp keys (cubic_inout, not cubic_in_out), data as SNBT string (e.g. \"{selector:0}\"), integer or preset string for mc_set_time, bbs_pov_actions(type='chat') + executed_text for chat, and bbs_camera_add_clip(type='bbs:path') before bbs_camera_path.",
        "4. Verify visually BEFORE export: call bbs_film_summary and bbs_storyboard_preview (1..16 ticks) or bbs_camera_preview(tick=0) and inspect rendered frames for clipping, buried actors, or dark exposure. Never batch bbs_film_export with preview.",
        "5. Export offscreen: call bbs_film_export(id, filename='name_no_ext') (defaults to safe offscreen target='ai_workspace') and poll bbs_film_export_status until exporting=false."
    );

    private static final String RESOURCE_ROOT = "/assets/bbs/mcp/guide/";

    private static final List<GuideEntry> GUIDES = List.of(
        new GuideEntry(
            "overview",
            "bbs://guide/overview",
            "BBS MCP Overview & Workflow",
            "5-phase filmmaking workflow, high-impact traps, minimal verified pattern, and red flags.",
            "overview.md",
            List.of("overview", "start", "workflow", "skill", "main", "index")
        ),
        new GuideEntry(
            "film-camera-export",
            "bbs://guide/film-camera-export",
            "Film, Camera, VFX, Audio, Preview & Export Reference",
            "Film CRUD, camera clips/paths, 40 interpolation keys, envelopes, curves, screen VFX, audio, storyboard/preview, offscreen export, and batch/script.",
            "film-camera-export.md",
            List.of("film-camera-export", "film", "camera", "vfx", "audio", "preview", "export", "batch", "script")
        ),
        new GuideEntry(
            "actors-animation-pov",
            "bbs://guide/actors-animation-pov",
            "Actors, Replays, Animation, Rigging & POV Reference",
            "Replays, entity keyframes, models/forms, poses, body parts, IK/constraints, morphs, replay actions, POV clips (28 channels), and POV actions.",
            "actors-animation-pov.md",
            List.of("actors-animation-pov", "actors", "actor", "replay", "replays", "animation", "pose", "rig", "ik", "morph", "pov")
        ),
        new GuideEntry(
            "world-lights-physics",
            "bbs://guide/world-lights-physics",
            "World, Lights, Physics, Structures & Assets Reference",
            "Minecraft server/world scan & build, time/weather/entities, LezyLight scene, physics form/scene, ModelBlocks, structures, assets, and settings.",
            "world-lights-physics.md",
            List.of("world-lights-physics", "world", "build", "scan", "lights", "light", "lezylight", "physics", "structure", "assets", "settings")
        ),
        new GuideEntry(
            "ai-player-workspace-vision",
            "bbs://guide/ai-player-workspace-vision",
            "Isolated AI Workspace, AI Player & Offscreen Vision Reference",
            "McpWorkspace isolation table, AI actor recording, mc_ai_player/interact/inventory, mc_ai_vision, mc_ai_sight, and pause/read-only rules.",
            "ai-player-workspace-vision.md",
            List.of("ai-player-workspace-vision", "ai", "workspace", "player", "vision", "sight", "record", "isolation")
        )
    );


    public static List<GuideEntry> getGuides()
    {
        return GUIDES;
    }


    public static JsonObject buildResourcesListResult()
    {
        JsonArray resources = new JsonArray();

        for (GuideEntry entry : GUIDES)
        {
            JsonObject item = new JsonObject();
            item.addProperty("uri", entry.uri());
            item.addProperty("name", entry.name());
            item.addProperty("description", entry.description());
            item.addProperty("mimeType", "text/markdown");
            resources.add(item);
        }

        JsonObject result = new JsonObject();
        result.add("resources", resources);

        return result;
    }


    public static JsonObject readResource(String uri)
    {
        GuideEntry entry = findByUri(uri);

        if (entry == null)
        {
            throw new IllegalArgumentException("Unknown resource URI: " + uri);
        }

        JsonObject content = new JsonObject();
        content.addProperty("uri", entry.uri());
        content.addProperty("mimeType", "text/markdown");
        content.addProperty("text", loadMarkdown(entry));

        JsonArray contents = new JsonArray();
        contents.add(content);

        JsonObject result = new JsonObject();
        result.add("contents", contents);

        return result;
    }


    public static String readTopic(String topic)
    {
        String key = topic == null || topic.isBlank() ? "overview" : topic.trim().toLowerCase(Locale.ROOT);
        GuideEntry entry = findByTopic(key);

        if (entry == null)
        {
            throw new IllegalArgumentException(
                "Unknown guide topic: " + topic + ". Valid topics: overview, film-camera-export, actors-animation-pov, world-lights-physics, ai-player-workspace-vision"
            );
        }

        return loadMarkdown(entry);
    }


    private static GuideEntry findByUri(String uri)
    {
        if (uri == null || uri.isBlank())
        {
            return null;
        }

        String trimmed = uri.trim();

        for (GuideEntry entry : GUIDES)
        {
            if (entry.uri().equals(trimmed))
            {
                return entry;
            }
        }

        return null;
    }


    private static GuideEntry findByTopic(String key)
    {
        for (GuideEntry entry : GUIDES)
        {
            if (entry.id().equals(key) || entry.uri().equalsIgnoreCase(key) || entry.aliases().contains(key))
            {
                return entry;
            }
        }

        return null;
    }


    private static String loadMarkdown(GuideEntry entry)
    {
        String path = RESOURCE_ROOT + entry.resourceFile();

        try (InputStream in = McpGuide.class.getResourceAsStream(path))
        {
            if (in == null)
            {
                throw new IllegalStateException("Missing bundled MCP guide resource: " + path);
            }

            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Failed to read bundled MCP guide resource: " + path, e);
        }
    }


    public record GuideEntry(
        String id,
        String uri,
        String name,
        String description,
        String resourceFile,
        List<String> aliases
    )
    {}
}
