# BBS MCP Reference: World, Entities, Commands, Lights, Physics & Scene (6 Tools)

Conventions across this file:
- Server actions (`mc_world`, `mc_entity`, `mc_command`, `bbs_scene` `model_block_*` / `structure_save` / `structure_clear`) require an active integrated/dedicated server.
- Default `dimension` is `"minecraft:overworld"`.
- Player targeting defaults to the `[BBS AI]` agent; targeting human players requires `mcpAllowUserControl=true`.

---

## 1. World Inspection, Blocks, Time, Weather & Bulk Build (`mc_world`)

- `status`: Server status (`players[]`, `ticks`, `aiPlayer`) in singleplayer, or client world summary if connected remotely.
- `get_block`: `x*`, `y*`, `z*`, `dimension` — Inspect block ID, properties, and BlockEntity NBT.
- `set_block`: `x*`, `y*`, `z*`, `block*` (supports blockstate + inline SNBT), `dimension`.
- `heightmap`: `x*`, `z*`, `radius` (`1..64`), `step` (`>=1`) — **Always check before placing actors/cameras.** Returns air surface `y` (`MOTION_BLOCKING`) + surface block at `y-1`.
- `find_blocks`: `x*`, `y*`, `z*`, `query*`, `radius` (`1..15`), `maxResults` (`<=500`).
- `slice`: `x1*..z2*` — Raw 3D block ID slice (capped at **4,096 blocks**).
- `biome`: `x*`, `y*`, `z*` — Inspect biome ID & temperature/precipitation.
- `set_time`: `time*` (**integer** ticks e.g. `12600` OR preset `"day"|"noon"|"night"|"midnight"` — numeric strings throw!), `dimension`.
- `set_weather`: `weather*` (`clear|rain|thunder`), `duration` (default `6000`), `dimension`.
- `logs`: `lines` (`1..500`, default `100`) — Tail `logs/latest.log`.
- `fill` / `hollow_box`: `x1*..z2*`, `block*` (capped at **65,536** blocks).
- `replace`: `x1*..z2*`, `block*`, `filterBlock*`.
- `clone`: `x1*..z2*`, `destX*..destZ*`, `skipAir`.
- `clear`: `x1*..z2*`.
- `sphere`: `x*`, `y*`, `z*`, `radius*` (effective max `19`), `block*`, `hollow`.

---

## 2. Entities & Players (`mc_entity`, `mc_command`)

- `mc_entity`:
  - `list`: `x/y/z`, `radius` (default `32`), `limit` (`1..200`, default `50`), `dimension`.
  - `spawn`: `type*`, `x*`, `y*`, `z*`, `dimension`, `nbt` (SNBT).
  - `modify`: `uuid*`, `x/y/z/yaw/pitch`, `nbt` (merge patch), `remove` (bool).
  - `teleport_player`: `x*`, `y*`, `z*`, `player` (default `[BBS AI]`), `yaw`, `pitch`, `dimension`.
  - `hide_player`: `hidden` (default `true`), `player` (default `[BBS AI]`).
- `mc_command`: `command*` — Execute server command at OP level 4 (`command` only).

---

## 3. LezyLight Scene & Global Config (`bbs_light`)

- `config_get` / `config_set`: Read/write global LezyLight settings (`enabled`, `qualityPreset` `0..3`, `exportQualityPreset` `0..4`, `actorPreset` `0..3`, `depth16`, `fastShadows` `0..2`).
- `list_active`: Inspect live `LightRegistry` emitters currently active on client.
- `list_film`: List all `LightForm` replays and nested `BodyPart` lights in a film (`id` optional if open).
- `add`: `lightType*` (`point_light|spot_light|area_light|ambient_light` or `point|spot|area|ambient`), optional `replayIndex`+`parentPath`+`bone` (attach as `BodyPart`) or `label`+`x/y/z` (new light replay), plus color/temperature/intensity/range/shadows/cone/area/ambient/air/barn/style/toon/properties.
- `set`: `replayIndex` (default `0`), `formPath`, plus any light properties.
- `remove`: `replayIndex` (default `0`), `partId` (removes `BodyPart` if provided, else removes replay).

---

## 4. Physics: Forms, World Settings & Live Scene (`bbs_physics`)

- **Form physics modifiers**:
  - `form_get` (`replayIndex` default `0`, `formPath`).
  - `form_set_body`: `enabled`, `passive`, `mass`, `friction`, `restitution`, `linearDamping`, `angularDamping`, `gravity`, `asleep`, `lockMove`, `lockSpin`.
  - `form_set_authority`: `authority*` (`0..1`).
  - `form_set_collision`: `mode*` (`NONE|AUTO|PIXELS|CUSTOM`), `slot`.
  - `form_set_ragdoll` (`ModelForm`): `enabled`, `excluded` (string[]), `mass`, `damping`, `friction`, `gravity`, `selfCollide`, `muscles`, `muscleDamping`.
  - `form_set_chain` (`ModelForm`): `enabled`, `bones` (string[]), `stiffness`, `damping`, `gravity`, `mass`, `selfCollision`, `falloff`, `bend`.
  - `form_set_destruction` (`StructureForm`): `strength*`.
  - `form_clear`: Reset body, ragdoll, chain, and destruction state.
- **Global & Jolt live scene**:
  - `world_status` / `world_toggle`: Inspect or change `enabled`, `debug`, `collisionPreview`, `gravity`, `speed`, `collisionSteps`, `worldRadius`, `worldBelow`, `worldAbove` (`JoltEngine.available()` reported).
  - `scene_status` / `scene_invalidate` / `scene_rebuild` / `scene_step` (`tick*`) / `scene_bake` (`replayIndex`, `formPath`).

---

## 5. Scene Assets, ModelBlocks & Structures (`bbs_scene`)

- `assets`: `type*` (`textures|skins|particles|audio|structures|models|fonts`), `query`, `limit` (`1..500`, default `100`), `offset` (default `0`).
- `model_block_list` (`x/y/z`, `radius` `1..128`), `model_block_get` (`x/y/z`), `model_block_place` (`x/y/z` + form/props), `model_block_set` (`x/y/z` + props), `model_block_remove` (`x/y/z`).
- `structure_list`, `structure_save` (`name*`, `x1*..z2*`), `structure_clear` (`x1*..z2*`).
