---
name: bbs-mcp
description: Use when operating the Minecraft BBS Orbit MCP server to inspect worlds, build or edit projects (legacy: films), animate characters/actors (legacy: replays), lip-sync, place cameras/lights/physics, grade/mask VFX, control the AI player, use TACZ replay tools, preview frames, or export videos. Enforces intent-based routing and batch-first execution.
---

# BBS Orbit MCP Filmmaking (25 Core Tools + Optional TACZ Addon)

**Core principle:** Never guess a tool name, parameter key, asset ID, bone name, interpolation key, or world elevation. Match the user's request via the **Intent Router** below, pack multi-step calls into **`bbs_batch`**, and visually verify before any export.

## 1. Intent Router (Match User Request -> Workflow & Stop Condition)

| User Request | Read First | Recommended Flow | Stop Condition |
|---|---|---|---|
| **Scout / inspect world or project** | `world-lights-physics.md` | 1 read-only `bbs_batch` (`bbs_session(status)` + `bbs_film(summary)` + `mc_world(heightmap)` / `bbs_render(sight)`). | Report findings; do not mutate or export. |
| **Build new project from scratch** | `film-camera-export.md` + `actors-animation-pov.md` | (1) Discovery `bbs_batch` -> (2) Build `bbs_batch` (`task_begin`..`task_end`) -> (3) `bbs_render(storyboard)` QA -> fix batch if needed -> `bbs_export(start)` + poll `status`. | Exported MP4 verified (`exporting: false`). |
| **Edit existing project** (characters/actors, keyframes, poses, camera, lights) | Domain ref matching edit | `bbs_film(summary)` (if unknown) -> 1 edit `bbs_batch` (`task_begin` -> bulk ops -> `task_end`) -> `bbs_render(frame\|storyboard)` QA. | Stop after visual QA unless user asked to export. |
| **3D Model authoring (Blockbench-style)** | `references/model-editor.md` | `bbs_model(create)` -> `bbs_model(batch_edit)` + `uv_auto_pack` + `texture_create` -> `bbs_model(preview, angle="sheet")` QA. | Stop after visual QA unless attaching to project. |
| **Crowd / multi-character placement** | `actors-animation-pov.md` | `bbs_actor(action="place", brushMode=...)` + `bbs_actor(action="batch_set")` / `bbs_form(action="copy_to")` inside `bbs_batch`. Never loop `add`/`set`. | Stop after visual QA unless export requested. |
| **Color grading & masks / VFX** | `film-camera-export.md` | `bbs_clip(action="add"\|"set", type="bbs:color")` + `bbs_clip(action="mask", subAction=...)` in `bbs_batch` -> `bbs_render(frame)`. | Stop after frame QA unless export requested. |
| **Lip-sync dialogue** | `actors-animation-pov.md` | `bbs_lipsync(action="status")` -> `generate_audio` or `generate_text` (optional `bbs_keyframe` tweaks on `lipsync` track). | Stop after `lipsync` track populated / QA. |
| **AI player interaction / live recording** | `ai-player-workspace-vision.md` | `mc_ai` + `mc_interact`/`mc_inventory` + `mc_record(start/step/stop)`. | Stop after `mc_record(stop)` + `summary`/QA. |
| **TACZ gunfight / ballistics** (if `tacz_*` tools exist) | `actors-animation-pov.md` (§6) | `tacz_catalog` -> `tacz_replay_equip_gun` -> `tacz_replay_actions` + `tacz_physics_impulses` (or `tacz_ai_gun` for live AI capture). | Stop after visual QA unless export requested. |
| **Export only** | `film-camera-export.md` | Optional `bbs_export(settings_get/set)` -> `bbs_export(start, filename)` -> poll `bbs_export(status)` until `exporting: false`. | Export complete. |

## 2. Batch-First Execution Protocol (Mandatory 5-Phase Workflow)

1. **Batch discovery into 1 call.** Pack read-only checks (`bbs_session(status)`, `mc_world(heightmap)`, `bbs_form(models)`, `bbs_form(model_inspect)`, `bbs_scene(assets)`, `bbs_film(summary)`) into a single `bbs_batch`. Keep discovery batches 100% read-only so they work even under `mcpReadOnly=true`.
2. **Batch builds/edits into 1–2 calls with unified undo.** Wrap multi-step mutations inside `bbs_session(action="task_begin", label="...")` ... `bbs_session(action="task_end")` so the user gets a single `Ctrl+Z`. Chain outputs with `$prev.<key>` and `$step[i].<key>` (0-based; resolves top-level keys recursively inside step argument objects and arrays).
3. **Prefer bulk primitives over per-item loops:**
   - Keyframes: `bbs_keyframe(action="set_bulk", entries=[...])` instead of repeated `set`.
   - Bone posing/keyframes: `bbs_pose(action="set_bone", bones={...})` and `bbs_pose(action="keyframe_bone", entries=[...])`.
   - Multi-character/actor placement/edits: `bbs_actor(action="place", brushMode=...)` and `bbs_actor(action="batch_set", indices=[...])`.
   - Visual verification: `bbs_render(action="storyboard", ticks=[...])` (up to 16 ticks in 1 PNG) instead of repeated `frame` calls. For AI models without native image vision, pass `format="text"|"ascii"|"emoji"|"hybrid"` (with optional `cols`/`rows`/`ticks`) to `bbs_render` (`vision`, `frame`, `storyboard`, `form_preview`, `model_preview`), `bbs_model(preview)`, or `bbs_form(preview)` for exact pure-CPU block/entity/bone perception.
4. **Batch fast-path & guardrails:**
   - Pure project/client steps run in **one main-thread pass** with coalesced disk saves and live `FilmBridge` sync. Mixing server/async tools (`mc_*`, `bbs_form:morph_*`, `bbs_scene` non-`assets`, `bbs_actor:bake`) still executes in one round-trip, just off the inline fast-path.
   - **Never nest `bbs_batch`** (rejected).
   - **Never bundle `bbs_export` into a build/preview batch.** Always inspect `bbs_render(storyboard|frame)` (PNG or `format="text"|"ascii"|"emoji"|"hybrid"`) first, fix any clipping/lighting/pose bugs, then export.

## 3. Domain Reference Index

Read the matching reference file (or call `bbs_session(action="guide", topic)` / `bbs://guide/<topic>`) BEFORE calling unfamiliar tools:

| Domain | Reference File / Topic | Tools |
|---|---|---|
| Project (legacy: Film), Clips, Masks, Camera, Playback, Render, Export, UI, Session, Batch | `references/film-camera-export.md` (`film-camera-export`) | `bbs_film`, `bbs_clip`, `bbs_camera`, `bbs_playback`, `bbs_render`, `bbs_export`, `bbs_ui`, `bbs_session`, `bbs_batch` |
| Characters/Actors (legacy: Replays), Keyframes, Forms, Poses, Rigging, Lip Sync & Optional TACZ | `references/actors-animation-pov.md` (`actors-animation-pov`) | `bbs_actor`, `bbs_keyframe`, `bbs_form`, `bbs_pose`, `bbs_lipsync` (+ optional `tacz_*`) |
| World, Entities, Commands, Lights, Physics & Scene | `references/world-lights-physics.md` (`world-lights-physics`) | `mc_world`, `mc_entity`, `mc_command`, `bbs_light`, `bbs_physics`, `bbs_scene` |
| AI Player, Interaction, Inventory, Recording & Offscreen Vision | `references/ai-player-workspace-vision.md` (`ai-player-workspace-vision`) | `mc_ai`, `mc_interact`, `mc_inventory`, `mc_record` |
| 3D Model Editor, Bones, Cubes, UVs, Textures & Studio Preview | `references/model-editor.md` (`model-editor`) | `bbs_model` |

## 4. High-Impact Rules & Traps

| Topic | Exact Rule |
|---|---|
| Timing & indices | **20 ticks/sec** (`duration = seconds * 20`). All indices (`replayIndex`, `clipIndex`, `index`, `$step[i]`) are **0-based**. Once a project (legacy: film) is open in `McpWorkspace` or `UIFilmPanel`, `id` is optional. |
| Terminology aliases | **Project** replaces legacy `film` (`bbs_film`); **Character** replaces legacy `replay` (`replayIndex`). Tool/parameter names keep legacy identifiers for compatibility. |
| Isolation | Default `target="ai_workspace"` / `"ai"`. Never touch `user_ui`, `open_dashboard`, `screen`, or real players unless `mcpAllowUserControl=true`. |
| Interpolation keys | Lowercase exact keys: `cubic_inout` (NOT `cubic_in_out`). Full 40-key list in `bbs_clip(action="types")`. |
| Clip vs entity ticks | `bbs_clip(action="clip_keyframe")` and `bbs_clip(action="mask")` use **clip-relative** ticks (`0..duration`). `bbs_keyframe` uses **project-absolute** (legacy: film-absolute) ticks. |
| `mc_world` `set_time` | Pass integer ticks (`12600`) or preset (`"day"`, `"noon"`, `"night"`, `"midnight"`). Numeric string `"6000"` throws. |
| `data` parameter | Raw SNBT string (e.g. `"{selector:0}"`), NEVER a raw JSON object. Prefer structured `properties` maps where available. |
| Chat in POV clips | `bbs_clip(timeline="actions")` blocks `bbs:chat`. Use `bbs_clip(action="add", timeline="pov_actions", type="chat")` + `clip_keyframe` on `executed_text`. |
| Path camera order | Create clip with `bbs_clip(action="add", timeline="camera", type="bbs:path", ...)` BEFORE adding points with `bbs_clip(action="path", subAction="add", ...)`. |

## 5. Verified Batch Patterns

**Discovery batch (read-only, 1 call):**
```json
{"tool":"bbs_batch","arguments":{"steps":[
  {"tool":"bbs_session","arguments":{"action":"status"}},
  {"tool":"mc_world","arguments":{"action":"heightmap","x":100,"z":200,"radius":4}},
  {"tool":"bbs_form","arguments":{"action":"models","query":"steve","limit":20}}
]}}
```

**Scene build batch (single undo + coalesced save + variable chaining):**
```json
{"tool":"bbs_batch","arguments":{"steps":[
  {"tool":"bbs_session","arguments":{"action":"task_begin","label":"Build demo scene"}},
  {"tool":"bbs_film","arguments":{"action":"create","id":"demo"}},
  {"tool":"bbs_actor","arguments":{"action":"add","id":"demo","model":"player/steve","x":100,"y":64,"z":200}},
  {"tool":"bbs_keyframe","arguments":{"action":"set_bulk","id":"demo","replayIndex":"$prev.replayIndex","entries":[
    {"channel":"z","tick":0,"value":"200","interp":"cubic_inout"},
    {"channel":"z","tick":100,"value":"206","interp":"cubic_inout"}
  ]}},
  {"tool":"bbs_clip","arguments":{"action":"add","id":"demo","timeline":"camera","type":"bbs:path","tick":0,"duration":100}},
  {"tool":"bbs_clip","arguments":{"action":"path","id":"demo","clipIndex":"$prev.clipIndex","subAction":"add","x":97,"y":66,"z":196,"yaw":-35,"pitch":10,"fov":60}},
  {"tool":"bbs_clip","arguments":{"action":"path","id":"demo","clipIndex":"$step[4].clipIndex","subAction":"add","x":103,"y":66,"z":202,"yaw":35,"pitch":10,"fov":60}},
  {"tool":"bbs_session","arguments":{"action":"task_end"}}
]}}
```
Then visually verify with `bbs_render(action="storyboard", id="demo", ticks=[0, 25, 50, 75, 99])` before calling `bbs_export(action="start", id="demo", filename="demo")` (only if export was requested).
