---
name: bbs-mcp
description: Use when operating the Minecraft BBS Orbit MCP server to inspect worlds, build films, animate actors, place cameras, lights, or physics, preview frames, or export videos, especially when tempted to guess tool parameters, skip visual inspection, or touch user UI.
---

# BBS Orbit MCP Filmmaking (23 Consolidated Tools)

## Overview

**Core principle:** Never guess a tool name, parameter key, asset ID, bone name, interpolation key, or world elevation. Every BBS MCP video follows a strict 5-phase loop: **Discover, Open & Sync, Build, Visually Verify, Export Offscreen.**

All 23 consolidated tools follow a Blender/Roblox-style `action` dispatcher pattern and are documented by domain in `references/*.md` (also bundled in the MCP server via `bbs_session(action="guide", topic)` / `bbs://guide/*`). Read the matching reference file BEFORE calling tools in that domain:

| Domain | Reference File | Tools |
|---|---|---|
| Film, Clips, Camera, Playback, Render, Export, UI, Session, Batch | `references/film-camera-export.md` | `bbs_film`, `bbs_clip`, `bbs_camera`, `bbs_playback`, `bbs_render`, `bbs_export`, `bbs_ui`, `bbs_session`, `bbs_batch` |
| Actors, Keyframes, Forms, Poses & Rigging | `references/actors-animation-pov.md` | `bbs_actor`, `bbs_keyframe`, `bbs_form`, `bbs_pose` |
| World, Entities, Commands, Lights, Physics & Scene | `references/world-lights-physics.md` | `mc_world`, `mc_entity`, `mc_command`, `bbs_light`, `bbs_physics`, `bbs_scene` |
| AI Player, Interaction, Inventory, Recording & Offscreen Vision | `references/ai-player-workspace-vision.md` | `mc_ai`, `mc_interact`, `mc_inventory`, `mc_record` |

## Mandatory 5-Phase Workflow

1. **Discover first.**
   - Call `bbs_session(action="status")` for game status, workspace, user panel, and AI player.
   - Call `mc_world(action="heightmap", x, z)` before placing actors, lights, or cameras.
   - Call `bbs_form(action="models")` and `bbs_form(action="model_inspect", model)` before setting models, poses, or bone keyframes.
   - Call `bbs_clip(action="types")`, `bbs_form(action="types")`, or `bbs_scene(action="assets", type)` when inspecting schemas or assets.

2. **Open & Sync cleanly.**
   - Call `bbs_film(action="create", id)` (auto-opens in `McpWorkspace`) or `bbs_film(action="open", id)`. Once a film is active in `UIFilmPanel` or `McpWorkspace`, `id` becomes optional on film editing tools!
   - All mutators auto-save to disk AND push live updates to `McpWorkspace`, open `UIFilmPanel` (camera, replays, actions, POV editors, preview), and active `BBSModClient.getFilms()` world controllers.
   - Keep default `target="ai_workspace"` / `"ai"`. UI takeover (`bbs_ui(action="open_dashboard")`, `target="user_ui"`, `bbs_render(action="screen")`) requires `mcpAllowUserControl=true`.

3. **Build with exact schemas.**
   - Wrap multi-tool edits in `bbs_session(action="task_begin", label="...")` ... `bbs_session(action="task_end")` so the user can undo the entire task with a single `Ctrl+Z`.
   - Pack multiple edits into one `bbs_batch` call (single main-thread pass, coalesced disk save) instead of spamming individual tool calls.
   - Timeline rate is **20 ticks/sec** (`duration = seconds * 20`). Indices (`replayIndex`, `clipIndex`, `index`) are **0-based**.
   - Create a path camera with `bbs_clip(action="add", timeline="camera", type="bbs:path", tick, duration)` first, then add points with `bbs_clip(action="path", clipIndex, subAction="add", ...)`.
   - Set/keyframe actor transforms and form properties with `bbs_keyframe`.

4. **Visually verify BEFORE export.**
   - Call `bbs_film(action="summary")` to inspect duration, clips, replays, and tracks.
   - Call `bbs_render(action="storyboard", ticks=[...])` (1..16 ticks) or `bbs_render(action="frame", tick=0)` and inspect the PNG renders for terrain clipping, dark lighting, or pose bugs BEFORE exporting.

5. **Export offscreen and poll.**
   - Call `bbs_export(action="start", filename="my_video")` (no `.mp4` extension).
   - Poll `bbs_export(action="status")` until `exporting: false`.

## High-Impact Rules & Traps

| Topic | Exact Rule |
|---|---|
| Interpolation keys | Lowercase exact keys: `cubic_inout` (NOT `cubic_in_out`). Full 40-key list in `bbs_clip(action="types")`. |
| Camera clip vs entity ticks | `bbs_clip(action="clip_keyframe")` uses **clip-relative** ticks (`0..duration`) and deletes via `keyframeIndex` (or removes all matching `tick`). `bbs_keyframe` uses **film-absolute** ticks. |
| `mc_world` `set_time` | Pass integer ticks (`12600`) or preset (`"day"`, `"noon"`, `"night"`, `"midnight"`). Numeric string `"6000"` throws. |
| `data` parameter | Raw SNBT string (e.g. `"{selector:0}"`), NEVER a raw JSON object. Prefer structured `properties` maps where available. |
| Chat in POV clips | `bbs_clip` with `timeline="actions"` blocks `bbs:chat`. Use `bbs_clip(action="add", timeline="pov_actions", type="chat")` + `clip_keyframe` on `executed_text`. |
| Batching & Undo | `bbs_batch` accepts `steps: [{tool, arguments}]` with `$prev.<key>` and `$step[i].<key>` top-level value substitution and coalesces film saves into one pass. Wrap multi-call tasks in `bbs_session(action="task_begin")` / `task_end` for unified `Ctrl+Z`. Never mix `bbs_export` into a preview batch. |

## Minimal Verified Pattern

```json
{"tool":"bbs_batch","arguments":{"steps":[
  {"tool":"bbs_film","arguments":{"action":"create","id":"demo"}},
  {"tool":"bbs_actor","arguments":{"action":"add","id":"demo","model":"player/steve","x":100,"y":64,"z":200}},
  {"tool":"bbs_clip","arguments":{"action":"add","id":"demo","timeline":"camera","type":"bbs:path","tick":0,"duration":100}},
  {"tool":"bbs_clip","arguments":{"action":"path","id":"demo","clipIndex":"$prev.clipIndex","subAction":"add","x":97,"y":66,"z":196,"yaw":-35,"pitch":10,"fov":60}},
  {"tool":"bbs_clip","arguments":{"action":"path","id":"demo","clipIndex":"$step[2].clipIndex","subAction":"add","x":103,"y":66,"z":196,"yaw":35,"pitch":10,"fov":60}}
]}}
```
Then call `bbs_render(action="storyboard", id="demo", ticks=[0, 25, 50, 75, 99])` before calling `bbs_export(action="start", id="demo", filename="demo")`.
