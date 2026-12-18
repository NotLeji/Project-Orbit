# BBS MCP Reference: Actors, Keyframes, Forms, Poses, Rigging, Lip Sync & TACZ (5 Core Tools + Optional TACZ)

Conventions across this file:
- Always address replays by 0-based integer **`replayIndex`** (default `0` when omitted if a replay exists).
- Address nested body parts (`formPath`, `parentPath`) by `/`-joined **stable `partId`s** (from `bbs_form(action="parts_list")`), NOT list indices.
- Rotations in `bbs_form` and `bbs_pose` default to **degrees** (`radians=false`).
- Film entity & form keyframes use **film-absolute** ticks (20 TPS). Camera/action/POV clip keyframes via `bbs_clip` use **clip-relative** ticks.
- **Batch/bulk rule:** Prefer `bbs_actor(place|batch_set)`, `bbs_keyframe(set_bulk)`, `bbs_pose(set_bone` with `bones` map`)`, and `bbs_pose(keyframe_bone` with `entries)` inside `bbs_batch` over per-item loops.

---

## 1. Replays & Actor Operations (`bbs_actor`)

- `list`: Lists all replays in the film (`index`, `id`, `label`, `nameTag`, `enabled`, `actor`, `fp`, `povHandPhysics`, `povEnabled`, `formId`).
- `get`: Inspect detailed replay properties & channel counts at `replayIndex`.
- `add`: `formId` (default `"bbs:model"`), `model`, `label`, `x/y/z` (insert tick `0F` position keyframes if passed). Returns `replayIndex` + `replayId`.
- `place`: Headless brush formation placement at `(x, y, z)` (`yaw`, `pitch`, `tick`, `brushMode`: `single | circle | ring | arc | square | grid | line | spiral | scatter`, `radius`, `count`, `spacing`, `seed`). Uses `formId`/`model`/`label`/`category` or clones `replayIndex`. Returns `createdIndices` + `replayIds`.
- `set`: `replayIndex*`, `label`, `nameTag`, `enabled`, `actor`, `fp`, `povHandPhysics`, `povEnabled`, `povCameraShake`, `formId`, `model`.
- `batch_set`: Apply property updates (`{label?, nameTag?, enabled?, actor?, fp?, ...}`) to `indices` array (or all replays if omitted).
- `remove`: `replayIndex*`.
- `duplicate`: `replayIndex*` — Deep copies replay and `FormUtils.copy(form)`.
- `bake`: `replayIndex` (default `0`), `mode` (`ik` [default] | `look_at` | `physics`), `targetReplayIndex` (`look_at`), `start`, `end`, `step` (default `1`), `tips` (`ik`), `disable` (`ik`). Saves automatically via `FilmBridge`.

---

## 2. Unified Keyframes & Curve Operations (`bbs_keyframe`)

Edits entity channels (`source="replay_entity"`), form property tracks (`source="replay_property"`), or camera clip channels (`source="camera_clip"`):
- `list`: List keyframes on `channel` (or summary of populated channels if `channel` omitted).
- `tracks`: List all entity channels and populated `properties` tracks (`TrackId` keys such as `pose.bones.right_arm`, `transform`, `color`, `visible`) on `replayIndex`.
- `set`: Insert/overwrite a single keyframe at `tick` with `value` and optional lowercase `interp`.
- `set_bulk`: `entries*`: `[{channel?, property?, tick*, value*, interp?}]` — Bulk insert keyframes cleanly and save once. Always prefer over multiple `set` calls.
- `delete`: Remove keyframe by `index` (0-based) or `tick`.
- `curve`: `action` keyframe curve ops via `subAction*` (`set_interp`) — set `interp` and cubic/bezier/shape parameters (`v1..v4`, `lx/ly/rx/ry`, `duration`, `motionShift`, `shape`).
- `simplify`: Remove redundant collinear keyframes in channel.
- `shift`: Shift keyframes in channel by `offset` ticks.
- `insert_space`: Shift keyframes >= `where` by `ticks`.
- `copy_range`: Copy `[rangeStart..rangeEnd]` keyframes to `destTick`.

### Supported `ReplayKeyframes` Entity Channels
- Position / Velocity (`DOUBLE`): `x`, `y`, `z`, `vX`, `vY`, `vZ`
- Rotation (`DOUBLE`, degrees): `yaw`, `pitch`, `headYaw`, `bodyYaw` (North = `-Z` / `180`, South = `+Z` / `0`, East = `+X` / `-90`, West = `-X` / `90`)
- State flags (`DOUBLE`, `> 0` = on): `sneaking`, `sprinting`, `grounded`, `swimming`, `riding`, `flying`, `gliding`
- Dynamics (`DOUBLE`): `fall`, `damage`, `leaning`, `roll`
- LookTrack (`DOUBLE`): `bbs:look_yaw`, `bbs:look_pitch`
- Hotbar & POV (`INTEGER`/`BOOLEAN`/`STRING`): `selected_slot` (`0..8`), `hotbar_visible`, `pov_hand_visible`, `pov_hand_model`

---

## 3. Forms, Models, Body Parts & Morphs (`bbs_form`)

- `types`: List registered form types (`type` optional to inspect property schema & defaults).
- `models`: List/search installed model keys (`query`, `limit`).
- `model_inspect`: `model*` — **Always call before `bbs_pose` / IK.** Returns exact bone hierarchy, rest translations, animations, shape keys, anchor, and materials.
- `inspect`: Inspect replay or BodyPart form properties and child `parts` (`includeRawData` for SNBT).
- `set`: Replace or edit a replay/BodyPart form (`type`, `model`, `texture`, `visible`, `name`, `color`, `scale`, `transform`, `properties` map, `replace`, or `formData` SNBT string). Includes `bbs:censor` (`CensorForm`: `mode` `0=pixelate|1=blur|2=bar|3=texture`, `shape` `0=rect|1=circle`, `billboard`, `alwaysOnTop`, `cameraOffset`, `strength`, `width`, `height`, `color`, `texture`).
- `copy_to`: Copy a tuned Form from `sourceReplayIndex` onto `targetIndices` without altering target keyframes.
- `preview`: Render isolated studio preview for a replay/BodyPart/`formData`/`model` (`angle`, `focusBone`, `tick`, `ticks`, `showPivots`, `showWireframe`, `showBounds`, `format`: `image|text|ascii|emoji|hybrid`, `cols`, `rows`, `width`, `height`, `savePath`).
- `parts_list`: List child BodyParts (`parentPath` optional).
- `part_add`: `formType*` (or `type`), `bone`, `transform` (`{translate|t, rotate|r, scale|s}`), `useTarget`, `inheritPosition`/`inheritRotation`/`inheritScale`, `properties`.
- `part_set`: `partId*`, plus any `part_add` parameters.
- `part_remove`: `partId*`.
- `part_reorder`: `partId*`, `index*`.
- `morph_get` / `morph_set` (`model` or SNBT `form`) / `morph_clear`: Control morph on `[BBS AI]` player (`target="ai"` default, or `target="user"` if `mcpAllowUserControl=true`).

---

## 4. Poses, Actions, IK & Constraints (`bbs_pose`)

- `get`: Inspect current `pose`, `poseOverlay`, and `actions` slots (`formPath` optional).
- `set_bone`: Edit one `bone` (`translate`/`rotate`/`scale`, `fix`, `visible`, `lighting`, `color`) or `bones` map (`bone -> {...}`) on `pose` (`overlay=true` for `pose_overlay`). Prefer `bones` map when posing multiple limbs.
- `reset`: Reset specific `bone`, `bones` array, or all pose bones.
- `keyframe_bone`: Keyframe bone(s) at `tick` (`entries`: `[{bone, tick, translate?, rotate?, scale?, interp?}]` supported) into `pose.bones.<bone>`. Prefer `entries` for multi-bone/multi-tick keys.
- `keyframe_pose`: Snapshot/keyframe full `pose` (or `pose_overlay` when `overlay=true`) at `tick`.
- `list_tracks`: List all `replay.properties` keyframe tracks.
- `actions_set`: Configure `ModelForm` action slot (`slot*`, `name`, `loop`, `speed`, `fade`, `tick`, `remove`).
- `ik_list` / `ik_set` (`bone*`, `target*`, `poleTarget`, `chainLength`, `tipRotation`, `stretch`, `squash`, `classic`, `enabled`, `pole`, `poleAngle`, `softness`, `weight`) / `ik_remove` (`bone*`).
- `constraint_list` / `constraint_set` (`bone*`, `limits` `[x,y,z]`, `min` `[x,y,z]`, `max` `[x,y,z]`) / `constraint_remove` (`bone*`).

### `PovClip` Precedence & 28 Channels (Edited via `bbs_clip`)
- Add POV clips with `bbs_clip(action="add", timeline="camera", type="bbs:pov", layer=1, data="{selector:0}")`.
- Overwrite clips (`IdleClip`, `PathClip`, `KeyframeClip`) on `layer >= PovClip.layer` override `PovClip`.
- Exact `PovClip` channels (`bbs_clip(action="clip_keyframe")`): `fov_keyframes`, `perspective_keyframes`, `head_look_keyframes`, `first_person_model_keyframes`, `block_outline_keyframes`, `hands_keyframes`, `hud_keyframes`, `hud_game_mode_keyframes`, `hud_hearts_keyframes`, `hud_food_keyframes`, `hud_armor_keyframes`, `hud_air_keyframes`, `hud_experience_keyframes`, `hud_scale_keyframes`, `hud_x_keyframes`, `hud_y_keyframes`, `gui_keyframes`, `gui_scale_keyframes`, `gui_x_keyframes`, `gui_y_keyframes`, `death_message_keyframes`, `crosshair_keyframes`, `actions_keyframes`, `screen_effects_keyframes`, `cursor_keyframes`, `cursor_scale_keyframes`, `cursor_x_keyframes`, `cursor_y_keyframes`.

---

## 5. Multilingual Lip Sync (`bbs_lipsync`)

- `status`: Check Python + `faster-whisper` availability, `venvReady`/`runtimeInstallState`, `modelDownloaded`/`modelDownloadState`, current `LipSyncJob` stage/progress, active `language`, `modelSize`, and `modelsFolder`.
- `languages`: List supported language codes/names (`auto` plus 25 entries) and Whisper model sizes (`tiny`, `base`, `small`, `medium`, `large-v3-turbo`) with HuggingFace repo and download status.
- `download_model`: Start background direct download of a `faster-whisper` CTranslate2 model into `config/bbs/lipsync/models/<model>/` (optional `modelSize`).
- `install_runtime`: Start background installation of `faster-whisper` into the isolated managed venv (`config/bbs/lipsync/venv`, preferring `uv` with Python 3.12 and falling back to `python -m venv` + `pip`).
- `generate_audio`: Run background `faster-whisper` transcription and bake viseme ID keyframes (`idle`, `a`, `o`, `u`, `ee`, `b`, `f`, `d`, `l`) onto the dedicated `lipsync` string track (`id`, `replayId`/`replayIndex`, optional `bone`/sub-model, optional `audioClip`, optional `language`, optional `modelSize`).
- `generate_text`: Run offline text-to-lip-sync onto the dedicated `lipsync` string track (`id`, `replayId`/`replayIndex`, `text*`, optional `bone`, optional `startTick`, optional `speed` `0.5..2.0`, optional `language`). Individual viseme keyframes on `lipsync` (or `<part>/lipsync`) can also be edited directly via `bbs_keyframe`.
- `cancel`: Cancel an active `LipSyncJob`, model download, or runtime install.

---

## 6. Optional TACZ Addon Tools (`tacz_*`, when `tacz_bbs` is installed)

Only available when the `tacz_bbs` addon is loaded (check `tools/list` first). All replay tools accept optional `id` when a film is open:
- `tacz_catalog`: Browse `kind` (`guns` [default] | `attachments` | `ammo` | `gun_detail`), `gunId`, `query`, `attachmentType` (`scope|muzzle|stock|grip|laser|extended_mag`), `limit`.
- `tacz_replay_equip_gun`: `replayIndex*`, `op` (`equip` [default] | `inspect`), `tick` (default `0`), `hand` (`main|off`), `slot` (`0..8`), `gunId`, `fireMode` (`auto|semi|burst`), `ammoCount`, `ammoInBarrel`, `attachments` map.
- `tacz_replay_actions`: `replayIndex*`, `op` (`list` [default] | `add` | `set` | `remove`), `clipIndex`, `tick`, `duration`, `action` (`fire|shoot|reload|draw|melee|fire_select|aim|inspect|bolt`), `gunId`, `spreadData`, `layer`, `enabled`, `title`.
- `tacz_replay_config`: Inspect/update global `tacz_bbs` settings (`recordGunActions`, `fpDriveGunActions`, `minIntervalTicks`, `physicsImpulses`, `physicsImpulseMultiplier`, `recordPhysicsImpulses`) and per-replay flags (`replayIndex`, `taczReplay`, `actor`, `fp`, `enabled`, `povEnabled`).
- `tacz_physics_impulses`: `op` (`list` [default] | `add` | `set` | `remove` | `compute_spec`), `replayIndex`, `clipIndex`, `tick`, `duration`, `enabled`, `onlyThisReplay`, world impact `x/y/z`, auto-scale (`velX/Y/Z`, `damage`, `explosion`, `explosionDamage`, `explosionRadius`, `multiplier`) or manual (`radial`, `strength`, `radius`, `dirX/Y/Z`).
- `tacz_ai_gun`: Operate TACZ guns on `[BBS AI]` for live capture (`op`: `inspect|equip|shoot|reload|aim|draw|melee|fire_select|bolt`, `gunId`, `hand`, `slot`, `fireMode`, `ammoCount`, `ammoInBarrel`, `draw`, `aiming`, `attachments`).
- `tacz_pov_status`: Inspect live TACZ client POV session, gun driver, First-Person Model suppression, aim interpolation, and camera viewpoint state.
