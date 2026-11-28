# BBS MCP Reference: Isolated AI Workspace, AI Player & Offscreen Vision (6 Tools)

## Isolation Architecture (Do Not Disrupt the Human Player)

Under default settings (`mcpAllowUserControl=false`):
- **Safe & isolated by default (`target="ai_workspace"` / `"ai"`)**: `bbs_ai_workspace`, `mc_ai_vision`, `mc_ai_sight`, `bbs_camera_preview`, `bbs_storyboard_preview`, `bbs_screenshot`, `bbs_film_playback`, `bbs_camera_set_mode`, `bbs_viewport_camera`, `bbs_film_export`, `bbs_film_export_queue`, `bbs_physics_scene`, `bbs_replay_bake`, `bbs_morph`, `mc_teleport_player` (no `player`), `mc_player_hide` (no `player`).
- **Always blocked unless `mcpAllowUserControl=true`**: `bbs_ui_open_dashboard`, any `target="user_ui"` or `target="user_screen"`, `bbs_ai_workspace(action="world_film_play", withCamera=true)`, `bbs_morph(target="user")`, and targeting real player names in `mc_teleport_player` / `mc_player_hide`.
- **Shared world caveat**: `[BBS AI]` (`mc_ai_player`, `mc_ai_interact`) and `world_film_play` / `world_film_stop` operate in the live Minecraft world, so block/entity changes are visible to the human player, while the human player's camera and BBS editor UI stay untouched.
- **`McpWorkspace` fallback**: If you omit `id` when no film is open in `McpWorkspace`, client tools silently mirror the human's open `UIFilmPanel` film. Always open your film explicitly via `bbs_ai_workspace(action="open_film", id)` and pass `id` explicitly!

---

## 1. Isolated AI Workspace & Actor Recording (1 Tool)

### `bbs_ai_workspace` (write; `record_*` on server thread, all others on client thread)
- **Required**: `action`
- **Workspace actions (client)**:
  - `status`: Return active film, cursor, playing state, camera mode/pose.
  - `open_film`: `id*` — Load film into isolated `McpWorkspace` (mandatory right after `bbs_film_create`!).
  - `close_film`: Unload film from `McpWorkspace`.
  - `seek`: `tick*` (int), `id` (opt) — Move AI workspace cursor.
  - `play` / `pause`: `id` (opt for `play`).
  - `camera_get`: Return current AI workspace camera mode and pose.
  - `camera_set`: `mode` (`ai_eye\|free\|film_camera\|orbit`, default `free`), plus `x/y/z/yaw/pitch/roll/fov` (for `mode="free"`).
  - `frame_replay`: `replayIndex*` (int) — Aim workspace camera at replay.
- **World film actions (client)**:
  - `world_film_play`: `id*`, `withCamera` (bool, default `false`; `true` requires `mcpAllowUserControl=true`).
  - `world_film_stop`: `id*` — Stops active world film on client (affects human client too!).
  - `world_film_list`: List active world films.
- **AI actor recording actions (server)**:
  - `record_start`: `id*`, `tick` (int, default `0`), `replayIndex` (opt; creates new replay copying AI player's morph or `"steve"` if omitted). Starts sampling tick `tick` immediately.
  - `record_step`: `ticks` (`1..200`, default `1`) — Manually samples `ticks` frames into active recording without waiting for server ticks.
  - `record_stop`: Stops recording, writes action clips offset by `+startTick`, and saves film via `FilmBridge`.
  - `record_status`: Inspect active recording state.
- **Recording quirk**: While recording is active, `McpAgentManager.tick(server)` **automatically samples every real server tick** alongside `mc_ai_player(action="move")` multi-tick interpolation. Calling `record_step` immediately does NOT advance `move`'s server-tick queue — let real server ticks advance multi-step `move`, or use `move(steps=1)` between `record_step` calls. Despawning `[BBS AI]` auto-stops recording.

---

## 2. Autonomous `[BBS AI]` Player (3 Tools, Server Thread)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `mc_ai_player` | write | `action*` (`spawn\|despawn\|status\|set_visible\|move\|teleport\|look_at\|fly\|chat\|command\|chunk_ticket`), `x/y/z` (req `teleport`/`look_at`, opt `spawn`), `dx/dy/dz` (default `0`, `move`), `yaw`/`pitch` (`spawn`/`move`/`teleport`), `steps` (`>=1`, default `1`, interpolation ticks for `move`), `dimension` (`spawn`/`teleport`), `visible` (bool, `set_visible`/`spawn`; `false`=ghostMode), `flying` (bool, default `true`, `fly`), `message` (req `chat`), `command` (req `command`, no leading `/`), `radius` (`0..8`, default `2`, `chunk_ticket`) | `move`/`teleport`/`look_at`/`fly`/`chat`/`command`/`chunk_ticket` auto-spawn `[BBS AI]`; `status`/`despawn`/`set_visible` do not. `move` uses **relative deltas `dx/dy/dz`**, NOT target coordinates (`teleport` uses absolute `x/y/z`). |
| `mc_ai_interact` | write | `action*` (`use_block\|place_block\|break_block\|use_item\|interact_entity\|redstone_toggle\|container_get\|container_set\|sign_get\|sign_set`), `x/y/z` (int, req for all block/container/sign/redstone actions), `face` (`up\|down\|north\|south\|east\|west`, default `up`), `hand` (`main\|off`, default `main`), `sneak` (`use_block`), `uuid` (req `interact_entity`), `attack` (bool, `interact_entity`), `slot` (req `container_set`), `item` (MC 1.21 ItemStringReader syntax; empty/`air`/`count=0` clears), `count` (`0..64`, default `1`), `front` (bool, default `true`, `sign_set`), `lines` (up to 4 strings), `color` (dye name), `glowing` (bool) | Always auto-spawns `[BBS AI]`. To open a door during actor recording: move next to door (`mc_ai_player`), call `mc_ai_interact(action="use_block", x, y, z)`, then move through. |
| `mc_ai_inventory` | write | `action*` (`list\|give\|set_slot\|select_slot\|equip\|clear`), `slot` (req `set_slot` `0..inv-1`, `select_slot` `0..8`), `equipSlot` (req `equip`: `mainhand\|offhand\|head\|chest\|legs\|feet`), `item`, `count` (`0..64`, default `1`) | Always auto-spawns `[BBS AI]`. |

---

## 3. Offscreen Vision & Spatial Sight (2 Tools, Read-Only, Client Thread)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `mc_ai_vision` | read | `source` (`ai_eye` [default] \| `free` \| `film_camera` \| `orbit`), `x/y/z/yaw/pitch/roll` (`pitch` `-90..90`), `fov` (`10..150`, default `70`), `width` (`160..1920`, default `854`), `height` (`90..1080`, default `480`), `filmId`, `tick` (int, default `0`), `includeAiFilm` (bool, default `true`), `hideAiAvatar` (default `true` for `ai_eye`, else `false`), `savePath` (relative inside game folder) | Returns `[PNG image, JSON metadata]` (includes `chunksLoadedOnClient`, `irisFallback`, `warning`). **Critical quirks:** (1) For `source="film_camera"`, `tick=0` falls back to `ws.cursor` — seek workspace to `0` first or use `bbs_camera_preview(id, tick=0)`; (2) `x/y/z/yaw/pitch/roll/fov` overrides are **ignored** for `film_camera` and `orbit`; (3) `source="free"` without `x` copies the human player's current coords; (4) `source="ai_eye"` auto-spawns `[BBS AI]`. |
| `mc_ai_sight` | read | Same pose params as `mc_ai_vision`, plus `maxDistance` (`1..256`, default `64`) | CPU-only (no GPU/FBO readback). Returns `camera`, `blockHit`, `entityHit`, `visibleEntities` (up to 64 with normalized `u,v` bounds), and `visibleWorkspaceEntries` (at `ws.cursor`, ignoring `pose.tick`). **Important:** `visibleEntities` and `entityHit` do **NOT** check wall/block occlusion — confirm line-of-sight with `blockHit` or `mc_ai_vision`. |

---

## Transport & Read-Only / Pause Reference
- Default endpoint: `http://127.0.0.1:3847/mcp` (Streamable HTTP) or `/sse` + `/messages?sessionId=<uuid>`. Optional `Authorization: Bearer <token>`.
- When `mcpReadOnly=true`, ALL mutating tools fail with `-32003` (including `action="status"` on mutating tools).
- When user pauses AI (`/bbs mcp pause`), mutating tools fail with `-32003` EXCEPT: `mc_ai_player:status`, `mc_ai_inventory:list`, `mc_ai_interact:container_get|sign_get`, `bbs_ai_workspace:status|camera_get|world_film_list|record_status`, `bbs_film_playback:status`.
