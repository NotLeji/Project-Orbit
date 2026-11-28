---
name: bbs-mcp
description: Use when operating the Minecraft BBS Orbit MCP server to inspect worlds, build films, animate actors, place cameras, lights, or physics, preview frames, or export videos, especially when tempted to guess tool parameters, skip visual inspection, or touch user UI.
---

# BBS Orbit MCP Filmmaking

## Overview

**Core principle:** Never guess a tool name, parameter key, asset ID, bone name, interpolation key, or world elevation. Every BBS MCP video follows a strict 5-phase loop: **Discover, Isolate, Build, Visually Verify, Export Offscreen.**

All 94 tools are documented by domain in `references/` (and bundled in the MCP server via `bbs_guide(topic)` / `bbs://guide/*`). Read the matching reference file BEFORE calling tools in that domain:

| Task | Load Reference |
|---|---|
| Film CRUD, camera clips/paths, envelopes, curves, screen VFX, audio, preview, export, `bbs_batch`/`bbs_script` | `references/film-camera-export.md` |
| Replays, keyframes, poses, body parts, IK/constraints, morphs, replay actions, POV clips & POV actions | `references/actors-animation-pov.md` |
| World scan/build, time/weather/entities, LezyLight scene, physics form/scene, ModelBlocks, structures, assets, settings | `references/world-lights-physics.md` |
| Isolated `bbs_ai_workspace`, AI actor recording, `mc_ai_player`/`interact`/`inventory`, offscreen `mc_ai_vision`/`mc_ai_sight` | `references/ai-player-workspace-vision.md` |

## Mandatory 5-Phase Workflow

1. **Discover first.** Never assume coordinates, model keys, bones, clip types, or existing films.
   - Run `bbs_session_status` (or `mc_get_status`) for active dimension, player position, workspace state.
   - Run `mc_world_scan(action="heightmap", x, z)` before placing any actor, light, or camera.
   - Run `bbs_model_search` + `bbs_model_inspect(model)` before setting models, poses, or bone keyframes.
   - Run `bbs_camera_clip_types(type?)`, `bbs_form_types(type?)`, or `bbs_assets_list(type)` when unsure of exact property keys or asset paths.

2. **Isolate in AI workspace.** Never disturb the human player or call `bbs_ui_open_dashboard` / `target="user_ui"` / `target="user_screen"` (all throw under default `mcpAllowUserControl=false`).
   - After `bbs_film_create(id)`, immediately call `bbs_ai_workspace(action="open_film", id)` because `bbs_film_create` does not notify `FilmBridge`.
   - Keep `target` at its default (`"ai_workspace"` / `"ai"`). Offscreen preview and offscreen MP4 export both work cleanly under default `mcpAllowUserControl=false`.

3. **Build with exact schemas.**
   - Use **20 ticks/sec** (`duration = seconds * 20`).
   - Always pass `id` (never `film`) and 0-based `replayIndex` (never `replay` or `replayId`).
   - Create a `PathClip` with `bbs_camera_add_clip(id, type="bbs:path", tick, duration)` first, then add points with `bbs_camera_path(id, clipIndex, action="add", ...)`.
   - Structured mutators (`bbs_replay_*`, `bbs_camera_*`, `bbs_pose`, `bbs_light_scene`, etc.) auto-save to disk and sync `McpWorkspace`. Only call `bbs_film_save` when writing raw SNBT `data`.

4. **Visually verify BEFORE export.** Never export a film you have not seen rendered.
   - Call `bbs_film_summary(id)` to verify duration, clips, replays, and populated channels.
   - Call `bbs_storyboard_preview(id, ticks=[...])` (up to 16 ticks spanning start, action beats, camera moves, end) OR `bbs_camera_preview(id, tick)` at critical ticks.
   - Inspect every rendered image for terrain/tree clipping, buried or floating actors, wrong facing, broken poses, or dark exposure. Fix and re-verify before exporting.

5. **Export offscreen and poll to completion.**
   - Call `bbs_film_export(id, filename="my_video")` (no `.mp4` extension; defaults to offscreen `target="ai_workspace"`).
   - Poll `bbs_film_export_status` until `exporting: false` and confirm `videoFolder` + `movieName` with no `lastError`.

## High-Impact Traps (Check Before Calling)

| Trap | Exact Rule |
|---|---|
| Parameter names | Always `id` (not `film`), `replayIndex` (not `replay`/`replayId`), `steps` in `bbs_batch`/`bbs_script` (not `calls`), `entries` in `bbs_keyframes_add_bulk` (not `channels`), `filename` in `bbs_film_export` (not `output`). |
| Interpolation typos | Exact lowercase keys: `cubic_inout` (NOT `cubic_in_out` or `CubicInOut`). `bbs_pose`, `bbs_form_property_keyframe`, `bbs_camera_path`, `bbs_clip_envelope`, and `bbs_keyframe_curve` silently fall back to `linear` on typos. |
| Camera clip vs replay ticks | `bbs_camera_clip_keyframe` uses **clip-relative** ticks and deletes with `keyframeIndex` (removes all matches on `tick`). `bbs_keyframe_delete` and `bbs_form_property_keyframe` use **film-absolute** ticks and delete with `index`. |
| `mc_ai_vision` `tick=0` | With `source="film_camera"`, `tick=0` falls back to `ws.cursor`, and `x/y/z/yaw/pitch/fov` overrides are ignored. Use `bbs_camera_preview(id, tick=0)` or `bbs_ai_workspace(action="seek", tick=0)` first. |
| `mc_set_time` type | Pass integer ticks (`12600`) OR preset string (`"day"`, `"noon"`, `"night"`, `"midnight"`). Passing `"12600"` as a string throws. |
| `data` string trap | `data` on `bbs_camera_add_clip`, `bbs_camera_set_clip`, `bbs_replay_actions`, `bbs_pov_actions`, `bbs_screen_fx`, and `bbs_film_save` MUST be an SNBT/JSON **string** (e.g. `"{selector:0}"`), NEVER a raw JSON object. |
| Chat & POV clips | `bbs_replay_actions` blocks `bbs:chat`. For POV chat, add `bbs_pov_actions(type="chat")` then `action="add_keyframe"` on `executed_text` (or `chat_text`); for cinematic subtitles, use `bbs_screen_fx(type="subtitle")`. `PovClip` FOV channel is `fov_keyframes` (not `fov`). |
| AI actor recording | Recording is controlled by `bbs_ai_workspace(action="record_start"|"record_step"|"record_stop")`, while movement is `mc_ai_player(action="move")` and block use is `mc_ai_interact(action="use_block")`. |
| Batching | `bbs_batch` and `bbs_script` share one handler supporting `$prev.<key>` and `$step[i].<key>` (exact full-string values, top-level keys only). Never batch `bbs_film_export` before inspecting `bbs_storyboard_preview`. |

## Minimal Verified Pattern

```json
{"tool":"bbs_script","arguments":{"steps":[
  {"tool":"bbs_film_create","arguments":{"id":"demo"}},
  {"tool":"bbs_ai_workspace","arguments":{"action":"open_film","id":"demo"}},
  {"tool":"bbs_replay_add","arguments":{"id":"demo","model":"player/steve","x":100,"y":64,"z":200}},
  {"tool":"bbs_camera_add_clip","arguments":{"id":"demo","type":"bbs:path","tick":0,"duration":100}},
  {"tool":"bbs_camera_path","arguments":{"id":"demo","clipIndex":"$prev.clipIndex","action":"add","x":97,"y":66,"z":196,"yaw":-35,"pitch":10,"fov":60}},
  {"tool":"bbs_camera_path","arguments":{"id":"demo","clipIndex":"$step[3].clipIndex","action":"add","x":103,"y":66,"z":196,"yaw":35,"pitch":10,"fov":60}}
]}}
```
Then inspect visually with `bbs_storyboard_preview(id="demo", ticks=[0, 25, 50, 75, 99])` BEFORE calling `bbs_film_export`.

## Rationalizations and Red Flags

| Excuse | Reality |
|---|---|
| "User is in a hurry, skip discovery/storyboard and export now" | One 1-call `bbs_storyboard_preview` takes seconds; exporting a buried actor or clipped camera wastes minutes re-encoding. |
| "I remember the parameter names (`film`, `replay`, `cubic_in_out`)" | Wrong keys fail or silently degrade to `linear`. Check the matching `references/*.md` file first. |
| "Exporting will hijack the human player under `mcpAllowUserControl=false`" | `bbs_film_export` defaults to `target="ai_workspace"` (`McpOffscreenVideoExporter`) and runs completely offscreen. |
| "I can call `bbs_film_save` without `data` to flush changes" | `bbs_film_save` requires raw SNBT `data`. Structured mutators already save to disk and sync `McpWorkspace`. |
| "I'll pack build + preview + export into one `bbs_batch`" | You cannot inspect preview images inside the same batch as export. Always inspect preview output in a separate turn before exporting. |

**Red Flags — STOP and correct immediately:**
- Writing `"film"`, `"replay"`, `"calls"`, `"channels"`, `"cubic_in_out"`, or `"target":"offscreen"` in tool arguments.
- Calling `bbs_film_export` without first viewing a `bbs_storyboard_preview` or `bbs_camera_preview` render.
- Calling `bbs_ui_open_dashboard` or `target="user_ui"` when the user did not enable `mcpAllowUserControl`.
- Guessing `y=64`, a model ID, or a bone name without querying `mc_world_scan`, `bbs_model_search`, or `bbs_model_inspect`.
