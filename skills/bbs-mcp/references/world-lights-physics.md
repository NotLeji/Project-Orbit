# BBS MCP Reference: World, Lights, Physics, Structures, Assets & Settings (25 Tools)

Conventions across this file:
- Server tools (`mc_*`, `bbs_model_block`, `bbs_structure` `save`/`clear`) require an active integrated/dedicated server.
- Default `dimension` is `"minecraft:overworld"`.
- Player-targeting tools (`mc_teleport_player`, `mc_player_hide`) default to the `[BBS AI]` agent; targeting real players throws unless `mcpAllowUserControl=true`.

---

## 1. Minecraft Server, Entities, Time, Weather & Logs (12 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `mc_get_status` | read | *(none)* | Works in singleplayer (server info + `players[]`, `ticks`, `aiPlayer`) and multiplayer (client-only `{client: true, dimension, timeOfDay, raining, thundering, player}`). |
| `mc_run_command` | write | `command*` (leading `/` optional) | Runs at OP level 4 at overworld `(0,0,0)` with `entity=null` (`~` resolves to `(0,0,0)`!). |
| `mc_get_block` | read | `x*`, `y*`, `z*` (int), `dimension` | Returns `block`, `state`, and optional `nbt`. |
| `mc_set_block` | write | `x*`, `y*`, `z*` (int), `block*` (supports blockstate + inline SNBT), `dimension` | Applies BlockEntity NBT and notifies clients. |
| `mc_list_entities` | read | `x`, `y`, `z`, `radius` (default `32`), `limit` (`1..200`, default `50`), `dimension` | Axis-aligned **cubic** box (`center ± radius`). Falls back to first player or `(0,0,0)` if coords omitted. |
| `mc_spawn_entity` | write | `type*`, `x*`, `y*`, `z*`, `dimension`, `nbt` (SNBT) | Spawns entity + passengers. |
| `mc_modify_entity` | write | `uuid*`, `x/y/z/yaw/pitch`, `nbt` (SNBT patch), `remove` (bool) | Scans all loaded worlds. `remove: true` discards immediately. `nbt` merges and can overwrite pos/rot if included. |
| `mc_teleport_player` | write | `x*`, `y*`, `z*`, `player` (opt), `yaw`, `pitch`, `dimension` | Defaults to `[BBS AI]` agent (NOT real player). Real player target requires `mcpAllowUserControl=true`. |
| `mc_player_hide` | write | `hidden` (bool, default `true`), `player` (opt) | Defaults to `[BBS AI]` (`ghostMode`). Real player requires `mcpAllowUserControl=true`. |
| `mc_set_time` | write | `time*`, `dimension` | **Type trap:** Pass integer ticks (e.g. `12600`) OR preset string (`"day"`=1000, `"noon"`=6000, `"night"`=13000, `"midnight"`=18000). A numeric string like `"6000"` throws! |
| `mc_set_weather` | write | `weather*` (`clear\|rain\|thunder`), `duration` (int ticks, default `6000`), `dimension` | Case-insensitive `weather`. |
| `mc_get_logs` | read | `lines` (`1..500`, default `100`) | Reads `<gameDir>/logs/latest.log` directly on MCP thread (works even without server). |

---

## 2. World Scanning & Bulk Set-Building (2 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `mc_world_scan` | read | `action*` (`heightmap\|find_blocks\|slice\|biome`), `dimension`:<br>- `heightmap`: `x*`, `z*`, `radius` (`1..64`, default `8`), `step` (`>=1`, default `2`)<br>- `find_blocks`: `x*`, `y*`, `z*`, `query*`, `radius` (`1..15`, default `8`), `maxResults` (default `100`, max `500`)<br>- `slice`: `x1*..z2*`<br>- `biome`: `x*`, `y*`, `z*` | **Always run `heightmap` before placing actors/cameras.** `heightmap` returns `y` = air block above solid surface (`MOTION_BLOCKING`), `surface` = block at `y-1`. `slice` hard-capped at **4,096 blocks** (ordered Y->Z->X, IDs only). |
| `mc_world_build` | write | `action*` (`fill\|hollow_box\|replace\|clone\|clear\|sphere`), `dimension`:<br>- `fill`/`hollow_box`: `x1*..z2*`, `block*`<br>- `replace`: `x1*..z2*`, `block*`, `filterBlock*`<br>- `clone`: `x1*..z2*`, `destX*..destZ*`, `skipAir` (default `false`)<br>- `clear`: `x1*..z2*`<br>- `sphere`: `x*`, `y*`, `z*`, `radius*`, `block*`, `hollow` (default `false`) | Inclusive box volume capped at **65,536** blocks (`sphere` max effective `radius = 19`). `replace` matches block type only (ignores state). `clone` does NOT copy BlockEntity NBT. |

---

## 3. LezyLight Scene & Global Settings (3 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_light_scene` | write | `action*` (`list_active\|list_film\|add\|set\|remove`), `id` (req except `list_active`), `lightType` (req `add`: `point_light\|spot_light\|area_light\|ambient_light` or short `point\|spot\|area\|ambient`), `replayIndex` (opt `add` to attach as `BodyPart`; req `set`/`remove`), `parentPath`/`bone` (`add` onto replay), `formPath` (`set`), `partId` (`remove` direct child `BodyPart` only), `label`, `x/y/z` (`add` new replay), plus light params: `color` (`#RRGGBB`), `intensity` (`0..50`), `range` (`0.1..256`), `useTemperature` (bool), `temperature` (`1000..15000` K), `shadows` (bool), `shadowSoftness` (`0..2`), `groups` (string[]), `sourceRadius`, `angle` (`1..179`), `innerAngle` (`0..179`), `shape` (`0=RECT,1=DISC,2=TUBE,3=SPHERE`), `width`, `height`, `twoSided`, `barn` (`{top,bottom,left,right,softness}`), `mode` (`0=ZONE,1=HEMISPHERE`), `volume` (`0=SPHERE,1=BOX`), `sizeX/Y/Z`, `air` (`{beam,haze,dust,prism,bounce}`), `style` (`{rim,sheen,outline}`), `toon` (`{enabled,softness,shadowTint,shadowLevel}`), `properties` | No `"preset"` param! `add` without `replayIndex` creates a new light replay at `(x,y,z)` tick `0F`. `remove` without `partId` deletes the entire replay. Auto-saves via `FilmBridge`. |
| `bbs_lezylight_list` | read | *(none)* | Global LezyLight `enabled`, `qualityPreset`, `fastShadows`, `depth16`. |
| `bbs_lezylight_set` | write | `enabled` (bool), `quality_preset` (`0..3`), `fast_shadows` (`0..2`), `depth16` (bool) | Updates in-memory `BBSSettings` only (does not call `saveLater()`). |

---

## 4. Physics: Form Modifiers, Live Scene & Global Toggle (3 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_physics_form` | write | `id*`, `replayIndex*`, `action*` (`get\|set_body\|set_authority\|set_collision\|set_ragdoll\|set_chain\|set_destruction\|clear`), `formPath`:<br>- `set_body`: `enabled` (default `true`), `passive`, `mass`, `friction`, `restitution`, `linearDamping`, `angularDamping`, `gravity`, `asleep`, `lockMove`, `lockSpin`<br>- `set_authority`: `authority*` (`0..1`)<br>- `set_collision`: `mode*` (`NONE\|AUTO\|PIXELS\|CUSTOM`), `slot`<br>- `set_ragdoll` (`ModelForm`): `enabled`, `excluded` (bone[]), `mass`, `damping`, `friction`, `gravity`, `muscles`, `muscleDamping`, `selfCollide`<br>- `set_chain` (`ModelForm`): `enabled`, `bones` (bone[]), `stiffness`, `damping`, `gravity`, `mass`, `selfCollision`, `falloff`, `bend`<br>- `set_destruction` (`StructureForm`): `strength*` | `set_collision` clears custom primitives on that slot. `clear` resets body/ragdoll/chain/destruction, NOT collision or authority. |
| `bbs_physics_scene` | write | `action*` (`status\|invalidate\|rebuild\|step_to\|bake`), `id`, `tick` (req `step_to`), `replayIndex` (req `bake`), `formPath` (opt `bake`) | Always targets `McpWorkspace` controller. `bake` auto-ticks once if no scene exists yet, then saves via `FilmBridge`. |
| `bbs_physics_action` | write | `action` (`status` [default] \| `toggle`), `enabled` (bool, for `toggle`) | In-memory global physics toggle (does not call `saveLater()`). |

---

## 5. ModelBlocks, Structures, Assets & Settings (5 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_model_block` | write | `action*` (`list\|get\|place\|set\|remove`), `dimension`, `x/y/z` (req except `list`), `radius` (`1..128`, default `64` for `list`), `formType`, `formData` (SNBT), `properties`, `transform` (`{translate\|t, rotate\|r, scale\|s}`), `radians` (default `false`), `enabled`, `global`, `shadow`, `lookAt`, `lightLevel` (`0..15`), `sound` | `list` only checks loaded chunks. `remove` unconditionally sets `(x,y,z)` to air! `formType` overrides `formData`. |
| `bbs_structure` | write | `action*` (`list\|save\|clear`), `name` (req `save`, relative under `assets/structures/` without `.nbt`), `x1*..z2*` (req `save`/`clear`), `dimension` | `list` works on main thread; `save`/`clear` need server. `clear` capped at 65,536 blocks; `save` has no cap and blocks `..` traversal. |
| `bbs_assets_list` | read | `type*` (`textures\|skins\|particles\|audio\|structures\|models\|fonts`), `query`, `limit` (`1..500`, default `100`), `offset` (default `0`) | Preferred asset discovery tool for textures, skins, particles, audio, structures, models, fonts. |
| `bbs_settings_get` | read | `module` (default `"bbs"`), `path` (dot or `/` separated) | Redacts `bbs` `mcp.token` to `"[REDACTED]"`. |
| `bbs_settings_set` | write | `module` (default `"bbs"`), `path*`, `value*` | **Protected:** Cannot modify `bbs` `mcp` or any `mcp.*` setting. Calls `saveLater()`. |
