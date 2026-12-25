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
        "BBS Orbit MCP Server (Minecraft 1.21.1, 20 ticks/sec, 25 consolidated Blender/Roblox-style tools).",
        "Follow this 5-phase filmmaking workflow and NEVER guess tool names, parameter keys, models, bones, or world heights:",
        "1. Discover: call bbs_session(action='status'), mc_world(action='heightmap'), bbs_form(action='models') + bbs_form(action='model_inspect') before placing actors, cameras, or poses.",
        "2. Open & Sync: call bbs_film(action='create'|'open', id). Structured mutators auto-save and live-sync McpWorkspace, UIProjectPanel, and active world project controllers; after creating a project, id is active everywhere. Never open UI or pass target='user_ui'/'user_screen' unless mcpAllowUserControl is enabled.",
        "3. Build: call bbs_session(action='task_begin', label='...') before a multi-step edit sequence and bbs_session(action='task_end') when done so Ctrl+Z undoes the whole task cleanly in one step. Call bbs_session(action='guide', topic) or read bbs://guide/<topic> (overview, film-camera-export, actors-animation-pov, world-lights-physics, ai-player-workspace-vision, model-editor) before calling unfamiliar tools. Key rules: id is optional once a film is open; use 0-based replayIndex and clipIndex; steps in bbs_batch; entries in bbs_keyframe(action='set_bulk'); exact lowercase interp keys (cubic_inout, not cubic_in_out); data as SNBT string (e.g. \"{selector:0}\"); integer or preset string for mc_world(action='set_time'); bbs_clip(timeline='pov_actions', type='chat') + clip_keyframe for chat; bbs_clip(action='add', type='bbs:path') before bbs_clip(action='path').",
        "4. Verify visually BEFORE export: call bbs_film(action='summary') and bbs_render(action='storyboard') (1..16 ticks) or bbs_render(action='frame', tick=0) and inspect rendered frames for clipping, buried actors, or dark exposure. Models without native image vision can pass format='text'|'ascii'|'emoji'|'hybrid' (optional cols/rows/ticks) to bbs_render, bbs_model(preview), or bbs_form(preview) for exact pure-CPU block/entity/bone perception. Never batch bbs_export with preview.",
        "5. Export offscreen: call bbs_export(action='start', filename='name_no_ext') (defaults to offscreen target='ai_workspace') and poll bbs_export(action='status') until exporting=false."
    );

    private static final String RESOURCE_ROOT = "/assets/bbs/mcp/guide/";

    private static final List<GuideEntry> GUIDES = List.of(
        new GuideEntry(
            "overview",
            "bbs://guide/overview",
            "BBS MCP Overview & Workflow",
            "5-phase filmmaking workflow across 25 unified tools, live sync rules, high-impact traps, and minimal pattern.",
            "overview.md",
            List.of("start", "workflow", "skill", "main", "index")
        ),
        new GuideEntry(
            "film-camera-export",
            "bbs://guide/film-camera-export",
            "Film, Clips, Camera, Playback, Render, Export & Batch Reference",
            "bbs_film (projects, legacy alias: film), bbs_clip, bbs_camera, bbs_playback, bbs_render, bbs_export, bbs_ui, bbs_session, and bbs_batch.",
            "film-camera-export.md",
            List.of("project", "projects", "film", "camera", "vfx", "audio", "preview", "export", "batch", "script", "clip", "render", "playback", "ui", "session")
        ),
        new GuideEntry(
            "actors-animation-pov",
            "bbs://guide/actors-animation-pov",
            "Actors, Keyframes, Forms, Poses, Rigging & POV Reference",
            "bbs_actor, bbs_keyframe, bbs_form, bbs_pose, bbs_lipsync, body parts, IK/constraints, morphs, character actions, and POV clips.",
            "actors-animation-pov.md",
            List.of("actors", "actor", "character", "characters", "replay", "replays", "animation", "pose", "rig", "ik", "morph", "pov", "keyframe", "form", "lipsync")
        ),
        new GuideEntry(
            "world-lights-physics",
            "bbs://guide/world-lights-physics",
            "World, Entities, Commands, Lights, Physics & Scene Reference",
            "mc_world, mc_entity, mc_command, bbs_light, bbs_physics, bbs_scene, ModelBlocks, structures, assets, and settings.",
            "world-lights-physics.md",
            List.of("world", "build", "scan", "lights", "light", "lezylight", "physics", "structure", "assets", "settings", "scene", "entity", "command")
        ),
        new GuideEntry(
            "ai-player-workspace-vision",
            "bbs://guide/ai-player-workspace-vision",
            "AI Player, Interaction, Inventory, Recording & Vision Reference",
            "mc_ai, mc_interact, mc_inventory, mc_record, offscreen bbs_render vision/sight, isolation, and pause rules.",
            "ai-player-workspace-vision.md",
            List.of("ai", "workspace", "player", "vision", "sight", "record", "isolation", "interact", "inventory")
        ),
        new GuideEntry(
            "model-editor",
            "bbs://guide/model-editor",
            "3D Model Editor Authoring & Studio Preview Reference",
            "bbs_model Blockbench-style bones, cubes, meshes, batch_edit, UV packing, UV-aligned texture painting, animations, config, and studio preview.",
            "model-editor.md",
            List.of("model", "modeling", "model_editor", "blockbench", "cube", "bone", "uv", "texture", "mesh", "studio")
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
                "Unknown guide topic: " + topic + ". Valid topics: overview, film-camera-export, actors-animation-pov, world-lights-physics, ai-player-workspace-vision, model-editor"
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
