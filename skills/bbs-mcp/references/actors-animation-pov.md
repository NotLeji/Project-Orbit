# BBS MCP Reference: Actors, Replays, Animation, Rigging & POV (26 Tools)

Conventions across this file:
- Always address replays by 0-based integer **`replayIndex`** (never `replayId`, which is output-only).
- Address nested body parts (`formPath`, `parentPath`) by `/`-joined **stable `partId`s** (from `bbs_body_parts(action="list")`), NOT list indices.
- Rotations in `bbs_pose`, `bbs_body_parts`, and `bbs_ik_constraints` default to **degrees** (`radians=false`).
- Replay keyframes and form property tracks use **film-absolute** ticks (20 TPS). Camera clip keyframes (`bbs_camera_clip_keyframe`) use **clip-relative** ticks.

---

## 1. Replays & Entity Keyframes (9 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_replay_list` | read | `id*` | Returns 0-based `index`, `label`, `nameTag`, `enabled`, `actor`, `fp`, `povHandPhysics`, `povEnabled`, `formId`. |
| `bbs_replay_add` | write | `id*`, `formId` (default `"bbs:model"`), `model` (string), `label`, `x`, `y`, `z` (num) | Prefixless `formId` gets `bbs:`. `x/y/z` insert keyframes at tick `0F` only if provided. Returns `replayIndex` + `replayId`. |
| `bbs_replay_remove` | write | `id*`, `replayIndex*` | 0-based index; shifts later indices! |
| `bbs_replay_duplicate` | write | `id*`, `replayIndex*` | Deep copies data; appended at `size - 1`. |
| `bbs_replay_set` | write | `id*`, `replayIndex*`, `label`, `nameTag`, `enabled`, `actor`, `fp`, `povHandPhysics`, `povEnabled`, `povCameraShake` (bool), `formId`, `model` | Passing `model` without `formId` is **silently ignored** if current form is not a `ModelForm`. |
| `bbs_replay_add_keyframe` | write | `id*`, `replayIndex*`, `channel*`, `tick*` (num), `value*` (primitive), `interp` (opt, strict lowercase) | Accepts `DOUBLE/FLOAT/INTEGER/LONG/BOOLEAN/STRING` primitives only (rejects `ITEM_STACK`, `TRANSFORM`, `POSE`, `bbs:look_at`). Throws on unknown `interp`. |
| `bbs_keyframes_add_bulk` | write | `id*`, `replayIndex*`, `entries*`: `[{channel*, tick*, value*, interp?}]` | Use `entries` array (NOT `channels` map). Saves once after loop. Strict `interp` validation (throws on typos). |
| `bbs_keyframe_list` | read | `id*`, `replayIndex*`, `channel` (opt) | Omits empty channels when `channel` omitted. |
| `bbs_keyframe_delete` | write | `id*`, `replayIndex*`, `channel*`, `index` (int) OR `tick` (num) | `index` checked first. `tick` removes **first** match within `< 0.001F` (returns `removedIndex: -1` if none). |

### Supported `ReplayKeyframes` Channels
- Position / Velocity (`DOUBLE`): `x`, `y`, `z`, `vX`, `vY`, `vZ`
- Rotation (`DOUBLE`, degrees): `yaw`, `pitch`, `headYaw`, `bodyYaw` (North = `-Z`, yaw `180`; South = `+Z`, yaw `0`; East = `+X`, yaw `-90`; West = `-X`, yaw `90`)
- State flags (`DOUBLE`, `> 0` = on): `sneaking`, `sprinting`, `grounded`, `swimming`, `riding`, `flying`, `gliding`
- Dynamics (`DOUBLE`): `fall`, `damage`, `leaning`, `roll`
- LookTrack (`DOUBLE`): `bbs:look_yaw`, `bbs:look_pitch`
- Hotbar (`INTEGER`): `selected_slot` (`0..8`)
- POV booleans/strings: `hotbar_visible`, `pov_hand_visible` (`BOOLEAN`), `pov_hand_model` (`STRING`)
- **Not writable via `bbs_replay_add_keyframe`**: `item_slot_*`, `item_off_hand`, `item_head/chest/legs/feet`, `bbs:look_at`, `hotbar_layout`, `pov_hand_pose`.

---

## 2. Models, Forms, Poses, Body Parts & Property Tracks (11 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_form_list_models` | read | *(none)* | Lists all available client model keys. |
| `bbs_model_search` | read | `query` (opt substring) | Case-insensitive substring search over model keys. |
| `bbs_model_inspect` | read | `model*` | **Always call before `bbs_pose` / `bbs_body_parts` / `bbs_ik_constraints`.** Returns exact skeleton bone names, rest translations, animations, shape keys, anchor, materials, and default/sneaking pose bones. |
| `bbs_form_types` | read | `type` (opt) | Lists all form types, or inspects property schema (`valueClass` + default SNBT) of one form type. |
| `bbs_form_inspect` | read | `id`, `replayIndex` (default `0`) | Full serialized SNBT of replay's form. |
| `bbs_form_set` | write | `replayIndex*`, `id`, `model`, `color` (hex), `scale` (uniform), `name`, `hp`, `pose` (SNBT), `properties` (object) | `model`/`pose` silently ignored if not `ModelForm`; unknown keys in `properties` silently skipped. |
| `bbs_form_set_property` | write | `replayIndex*`, `property*`, `value*` (string), `id` | Top-level property on replay form only; parses non-strings via SNBT `DataToString`. |
| `bbs_form_duplicate` | write | `replayIndex*`, `id` | Duplicates replay with explicit `FormUtils.copy`. |
| `bbs_pose` | write | `id*`, `replayIndex*`, `action*` (`get\|set_bone\|reset\|keyframe_bone\|keyframe_pose\|list_tracks\|actions_set`), `formPath`, `overlay` (bool), `radians` (bool, default `false`), `bone`, `bones` (map `bone -> {translate\|t, rotate\|r, scale\|s, fix, visible, color, lighting}`, or array of bone names for `reset`), `translate`/`rotate`/`scale`, `tick`, `interp`, `entries` (`[{bone, tick, translate\|t?, rotate\|r?, scale\|s?, fix?, visible?, color?, lighting?, interp?}]`), `fromCurrent` (bool, default `true`), `slot`/`name`/`loop`/`speed`/`fade`/`remove` (`actions_set`) | **Gotchas:** (1) `keyframe_bone` writes `pose.bones.<bone>`, **ignores `overlay`**, and initializes from a blank `PoseTransform`; (2) `keyframe_pose` writes whole `pose` / `pose_overlay`; (3) `actions_set` requires `ModelForm` (fails on `MobForm`); (4) `interp` is **case-sensitive with silent fallback to `linear`** (`cubic_inout`, not `cubic_in_out`!). |
| `bbs_form_property_keyframe` | write | `id*`, `replayIndex*`, `action*` (`list\|set\|bulk\|delete`), `property*`, `formPath`, `tick` (float), `value` (primitive/object/array/SNBT), `interp`, `entries` (`[{tick, value, interp?}]`), `index` (int, for `delete`) | Targets `[<formPath>/]<property>` only (cannot target `pose.bones.*` — use `bbs_pose`). `interp` silently falls back to `linear`. `delete` uses `index` or `tick` (removes first match). |
| `bbs_body_parts` | write | `id*`, `replayIndex*`, `action*` (`list\|add\|set\|remove\|reorder`), `parentPath`, `partId` (req `set`/`remove`/`reorder`), `formType` (req `add`), `bone`, `transform` (`{translate\|t, rotate\|r, scale\|s}`), `radians` (default `false`), `useTarget`, `inheritPosition`/`inheritRotation`/`inheritScale` (default `true`), `properties` (object, throws on unknown key), `index` (req `reorder`) | Use returned `partId` for nested `parentPath` / `formPath`. |

---

## 3. IK, Constraints, Baking & Morphs (3 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_ik_constraints` | write | `action*` (`ik_list\|ik_set\|ik_remove\|constraint_list\|constraint_set\|constraint_remove`), `id*`, `replayIndex` (default `0`), `formPath`, `bone` (req for set/remove), IK: `target*`, `poleTarget`, `chainLength`, `tipRotation`, `stretch`, `squash`, `classic`, `enabled` (default `true`), `pole`, `poleAngle` (deg), `softness` (`0..1`), `weight` (`0..1`); Constraints: `limits` (`[bool,bool,bool]`, **all `true` if omitted!**), `min`/`max` (`[x,y,z]` deg, default `-180`/`180`) | `ModelForm` only. Edits static `mf.bones` config (not keyframe tracks). |
| `bbs_replay_bake` | write | `replayIndex*`, `id`, `target` (`ai_workspace` [default] \| `user_ui`), `mode` (`ik` [default] \| `look_at`), `targetReplayIndex` (default `0`, for `look_at`), `start` (default `0`), `end` (default camera duration), `step` (default `1`), `tips` (string array, `ik`), `disable` (bool, default `true`, `ik`) | Bakes IK or look-at channels into replay keyframes and saves. |
| `bbs_morph` | write | `action*` (`get\|set\|clear`), `target` (`ai` [default] \| `user`), `form` (SNBT MapType, priority over `model`), `model` (model key shorthand) | Runs on server thread. Morphs `[BBS AI]` player (or human user if `mcpAllowUserControl=true`). |

---

## 4. Replay Actions, POV Actions & Camera Clip Keyframes (3 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_replay_actions` | write | `id*`, `replayIndex*`, `action*` (`list\|add\|set\|remove`), `clipIndex` (req `set`/`remove`), `type` (req `add`: `command\|place_block\|interact_block\|break_block\|use_item\|use_block_item\|release_use_item\|drop_item\|attack\|damage\|swipe\|bbs_physics:impulse\|bbs_physics:tear`), `tick` (int, req `add`), `duration` (int, default `1`), `layer`, `enabled`, `data` (**string** SNBT), `properties` (object) | **Blocks `bbs:chat`!** Use `bbs_pov_actions(type="chat")` instead. `data` MUST be a string (not a JSON object). No `add_keyframe`. Unknown keys in `properties` are silently ignored; strings in `properties` are quoted as `StringType`. |
| `bbs_pov_actions` | write | Same as `bbs_replay_actions`, plus `action="add_keyframe"` (`clipIndex*`, `channel*`, `tick*` float, `value*`). `type` values: `gui\|chat\|boss_bar\|toast\|status_effects\|screen_effect\|view_particle\|particle_effect\|menu\|camera_shake` | `data` MUST be a string. For `type="chat"`, set text via `action="add_keyframe"` on `executed_text` (sent HUD/history message) or `chat_text` + `chat_bar_visible` (typing bar) — there is no `message` property. `add_keyframe` has **no `interp`** and **no delete** (inspect full SNBT via `list`). Pass JSON objects/numbers (not quoted SNBT strings) for structured `value`s like `gui_layout`. |
| `bbs_camera_clip_keyframe` | write | `id*`, `clipIndex*`, `action*` (`list\|add\|delete`), `channel*`, `tick` (**clip-relative** float, req `add`, opt `delete`), `value` (req `add`), `keyframeIndex` (int, opt `delete`) | **Critical traps:** (1) `tick` is **relative to clip start** (`0..duration`), NOT film-absolute; (2) `delete` uses **`keyframeIndex`** (NOT `index`), and `tick` delete removes **all** matching ticks; (3) no `interp` param. |

### `PovClip` Precedence & Channels
- **Layer precedence**: Overwrite clips (`IdleClip`, non-empty `PathClip`, non-additive `KeyframeClip` with `x/y/z/yaw/pitch` keys) on a **higher or equal** layer override `PovClip`. Put `PovClip` on a **higher `layer`** (e.g. `layer: 1` above `layer: 0` `IdleClip`) to cut away, and set `selector` (int, 0-based `replayIndex`, `-1`=auto) via `data` or `properties`.
- **Exact `PovClip` 28 channels** (clip-relative ticks): `fov_keyframes`, `perspective_keyframes`, `head_look_keyframes`, `first_person_model_keyframes`, `block_outline_keyframes`, `hands_keyframes`, `hud_keyframes`, `hud_game_mode_keyframes`, `hud_hearts_keyframes`, `hud_food_keyframes`, `hud_armor_keyframes`, `hud_air_keyframes`, `hud_experience_keyframes`, `hud_scale_keyframes`, `hud_x_keyframes`, `hud_y_keyframes`, `gui_keyframes`, `gui_scale_keyframes`, `gui_x_keyframes`, `gui_y_keyframes`, `death_message_keyframes`, `crosshair_keyframes`, `actions_keyframes`, `screen_effects_keyframes`, `cursor_keyframes`, `cursor_scale_keyframes`, `cursor_x_keyframes`, `cursor_y_keyframes`.
