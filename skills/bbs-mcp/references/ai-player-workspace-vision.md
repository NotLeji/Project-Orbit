# BBS MCP Reference: AI Player, Interaction, Inventory, Recording & Vision (4 Tools + Isolation)

## Isolation & Live Sync Architecture

Under default settings (`mcpAllowUserControl=false`):
- **Safe & isolated by default (`target="ai_workspace"` / `"ai"`)**: `bbs_playback`, `bbs_camera`, `bbs_render` (`frame`/`storyboard`/`vision`/`sight`), `bbs_export`, `bbs_physics`, `bbs_form`, `mc_entity` (targeting `[BBS AI]`).
- **Always blocked unless `mcpAllowUserControl=true`**: `bbs_ui(action="open_dashboard")`, any `target="user_ui"`, `bbs_render(action="screen")`, `bbs_playback(action="world_play", withCamera=true)`, `bbs_form(action="morph_*", target="user")`, and real player targets in `mc_entity`.
- **Unified FilmBridge sync**: Every film mutation automatically saves to disk AND updates `McpWorkspace`, an open `UIFilmPanel` (including camera, replay, action, POV editors, and dual preview), and active `BBSModClient.getFilms()` world controllers so clips and actors never go out of sync between AI and the human viewport.

---

## 1. Autonomous `[BBS AI]` Player (`mc_ai`)

- `action*`: `spawn | despawn | status | set_visible | move | teleport | look_at | fly | chat | command | chunk_ticket`
- `spawn`: optional `x/y/z/yaw/pitch`, `dimension`, `visible`.
- `move`: **relative** deltas `dx/dy/dz` (NOT absolute target coordinates!), optional `yaw/pitch`, `steps` (`>=1` interpolation ticks).
- `teleport` / `look_at`: absolute `x*/y*/z*`, optional `yaw/pitch`, `dimension`.
- `fly` (`flying` bool), `set_visible` (`visible` bool; `false`=ghostMode), `chat` (`message*`), `command` (`command*`, no leading `/`), `chunk_ticket` (`radius` `0..8`).

---

## 2. World & Entity Interaction (`mc_interact`)

- `use_block` / `place_block` / `break_block`: `x*/y*/z*`, `face` (`up|down|north|south|east|west`), `hand` (`main|off`), `sneak` (`use_block`).
- `use_item`: `hand`, `ticks` (`0..200`).
- `interact_entity`: `uuid*`, `hand`, `attack` (bool).
- `redstone_toggle`: `x*/y*/z*`, `powered`.
- `container_get` (`x*/y*/z*`) / `container_set` (`x*/y*/z*`, `slot*`, `item*` MC 1.21 ItemString syntax, `count` `0..64`).
- `sign_get` (`x*/y*/z*`) / `sign_set` (`x*/y*/z*`, `front` default `true`, `lines`, `color`, `glowing`).

---

## 3. Inventory & Equipment (`mc_inventory`)

- `list`: Read AI player inventory, held slots, and armor.
- `give`: `item*` (optional NBT/components), `count` (`1..64`).
- `set_slot`: `slot*` (`0..inv-1`), `item*`, `count` (`0..64`, `0` or `"air"` clears).
- `select_slot`: `slot*` (`0..8`).
- `equip`: `equipSlot*` (`mainhand|offhand|head|chest|legs|feet`), `item*`, `count`.
- `clear`: Empty all AI player slots.

---

## 4. AI Actor Recording (`mc_record`)

- `start`: `id` (optional if film open), `tick` (int, default `0`), `replayIndex` (optional; creates new replay with AI morph or `player/steve` if omitted).
- `step`: `ticks` (`1..200`, default `1`) — Advance and sample frames immediately.
- `stop`: Finalize keyframes + action clips (offset by `+startTick`), save film, and sync live via `FilmBridge`.
- `status`: Return current recording status (`recording`, `filmId`, `replayIndex`, `recordedTicks`).
- **Quirk**: While recording is active, server ticks also sample every tick alongside `mc_ai(action="move")` multi-tick interpolation.

---

## 5. Offscreen Vision & Spatial Sight (`bbs_render` highlights)

- `bbs_render(action="vision", source="ai_eye"|"free"|"film_camera"|"orbit")`: Renders offscreen PNG (`format="image"`, default) without touching the human screen. Passing explicit `tick=0` evaluates frame 0 cleanly (omitted defaults to active cursor `-1`).
- **Alternative CPU text/ASCII/Emoji vision (for non-native-vision AI models):** Pass `format="text"|"ascii"|"emoji"|"hybrid"` (optional `cols` `16..96` default `40`, `rows` `8..48` default `20`, `maxDistance` default `64`, `ticks` `1..16`) to `bbs_render` (`vision`, `frame`, `storyboard`, `form_preview`, `model_preview`), `bbs_model(preview)`, or `bbs_form(preview)`.
  - World views cast a camera frustum ray-grid with exact block IDs (e.g. `minecraft:obsidian`), `blockSummary` counts + nearest coordinates, depth-tested `occluded` flags on `visibleEntities` / `visibleWorkspaceEntries`, and unambiguous `asciiLegend` / `emojiLegend`.
  - Studio `form_preview` / `model_preview` projects posed bones (`@`/`📍`), parent-child bone links (`+`), and cube silhouettes directly in CPU across single or multi-tick `ticks` arrays for frame-by-frame animation inspection without GPU stalls.
- `bbs_render(action="sight")`: Pure CPU single-ray raycast (`blockHit`, `entityHit`) and normalized screen bounds (`visibleEntities`, `visibleWorkspaceEntries`). Remember `visibleEntities` ignores wall occlusion unless verified via `blockHit`, `vision`, or a ray-grid `format`.

---

## 6. Read-Only & Pause Rules

- When `mcpReadOnly=true`, ALL mutating tools reject calls with JSON-RPC error `-32003` (including `action="status"` on mutating tools). Non-mutating read tools (`bbs_session`, `bbs_render`, `mc_command` excluded) still execute.
- When user pauses AI (`/bbs mcp pause`), mutating tools fail with `-32003` EXCEPT non-mutating read sub-actions:
  - `mc_ai:status`, `mc_record:status`, `bbs_playback:status|world_list`
  - `mc_inventory:list`, `mc_entity:list`, `mc_interact:container_get|sign_get`
  - `mc_world:status|get_block|heightmap|find_blocks|slice|biome|logs`
  - `bbs_film:list|get|summary|markers_list|categories_list`
  - `bbs_clip:types|list|get|audio_assets|path:list|clip_keyframe:list`
  - `bbs_keyframe:list|tracks`, `bbs_actor:list|get`
  - `bbs_form:types|models|model_inspect|inspect|parts_list|morph_get|preview`
  - `bbs_model:list|inspect|uv_get|anim_list|config_get|preview`
  - `bbs_pose:get|list_tracks|ik_list|constraint_list`
  - `bbs_physics:form_get|world_status|scene_status`, `bbs_light:config_get|list_active|list_film`
  - `bbs_camera:get`, `bbs_export:status|settings_get`, `bbs_scene:assets|model_block_list|model_block_get|structure_list`, `bbs_ui:state|settings_get`.
