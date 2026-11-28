# BBS MCP Reference: Film, Camera, VFX, Audio, Preview & Export (37 Tools)

Conventions across this file:
- Timeline rate: **20 ticks/sec** (`frames = round(durationTicks * fps / 20.0)`).
- All indices (`replayIndex`, `clipIndex`, `index`, `toIndex`, `$step[i]`) are **0-based**.
- Parameters marked `*` are required. Omitting `:` in BBS type/form IDs auto-prefixes `bbs:`.
- Default `target` on client tools is `"ai_workspace"` (offscreen, safe under default `mcpAllowUserControl=false`). Any `target="user_ui"`, `target="user_screen"`, or `bbs_ui_open_dashboard` throws unless `mcpAllowUserControl=true`.
- Structured mutators auto-save to disk AND sync `McpWorkspace` via `FilmBridge`. Only `bbs_film_create/delete/duplicate/rename` skip `FilmBridge` — call `bbs_ai_workspace(action="open_film", id)` right after `bbs_film_create`.

---

## 1. Film Lifecycle & Summary (9 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_film_list` | read | *(none)* | Lists saved film IDs on disk. |
| `bbs_film_summary` | read | `id*` | Compact AI-friendly overview: duration, `dualPreview`, camera clips, replays (`index`, `id`, form/model, physics, actions, non-empty `entityChannels` & `formTracks`). Prefer over `bbs_film_get`. |
| `bbs_film_get` | read | `id*` | Returns full serialized SNBT `data` plus `replays`/`clips` counts. Reads open `UIFilmPanel` first, then disk. |
| `bbs_film_create` | write | `id*` | Creates empty film on disk (overwrites if exists). Does **not** notify `FilmBridge`; follow with `bbs_ai_workspace(action="open_film", id)`. |
| `bbs_film_save` | write | `id*`, `data*` (SNBT/JSON MapType) | Raw SNBT overwrite only; syncs `FilmBridge`. Do NOT call without `data` just to "save" structured edits. |
| `bbs_film_delete` | write | `id*` | Deletes film on disk (no `FilmBridge` notification). |
| `bbs_film_duplicate` | write | `id*`, `newId*` | Copies source film to `newId` on disk. |
| `bbs_film_rename` | write | `id*`, `newId*` | Renames film on disk. |
| `bbs_film_playback` | write | `action*` (`play\|pause\|stop\|seek\|restart\|open\|status`), `tick` (req for `seek`), `id` (req for `open`, opt `play`/`seek`), `target` (`ai_workspace` [default] \| `user_ui`) | Unrecognized `action` silently returns current status instead of throwing. |

---

## 2. Camera Clips, Paths, Envelopes & Curves (10 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_camera_clip_types` | read | `type` (opt) | Without `type`: lists all camera/screen clip types + all **40 exact interpolation keys**. With `type`: lists every property (`valueClass`, default SNBT). |
| `bbs_camera_get` | read | `id` (opt), `includeData` (bool, default `false`) | Camera pose always reflects `McpWorkspace`. `clips[].type` is Java class name (`IdleClip`, `PathClip`, etc.). |
| `bbs_camera_add_clip` | write | `id*`, `type*` (e.g. `bbs:idle`, `bbs:path`, `bbs:dolly`, `bbs:keyframe`, `bbs:look`, `bbs:orbit`, `bbs:shake`, `bbs:angle`, `bbs:pov`), `tick*` (int), `duration*` (int), `layer` (int), `data` (**string** SNBT/JSON MapType, e.g. `"{selector:0}"`) | Applies defaults. `data` MUST be a string (passing a JSON object throws). If `data` is passed, `tick`/`duration` are restored after `fromData`, but `data.layer` overrides the `layer` arg. Returns 0-based `clipIndex`. |
| `bbs_camera_set_clip` | write | `index*` (int), `id`, `tick`, `duration`, `layer` (int), `enabled` (bool), `data` (**string** SNBT), `properties` (object) | Uses `index` (not `clipIndex`). `data` MUST be a string. String values in `properties` are quoted before SNBT parsing; use `data` string for nested maps. |
| `bbs_camera_remove_clip` | write | `id*`, `index*` (int) | 0-based clip index. |
| `bbs_camera_path` | write | `id*`, `clipIndex*` (int), `action*` (`list\|add\|set\|remove\|reorder\|set_interp`), `index` (int, req `set`/`remove`/`reorder`, opt insert pos `add`), `toIndex` (int, req `reorder`), `x/y/z/yaw/pitch/roll/fov` (num), `pointInterp`, `angleInterp` (string) | Target MUST already be a `PathClip` (create with `bbs_camera_add_clip` first). No `lookAt` param — compute `yaw`/`pitch` or stack a `bbs:look` modifier clip. `pointInterp`/`angleInterp` silently fall back to `linear` on typos! |
| `bbs_clip_envelope` | write | `id*`, `clipIndex*`, `action*` (`get\|set`), `enabled` (bool), `mode` (`0`=both, `1`=fade_in, `2`=fade_out), `fadeIn`, `fadeOut` (num), `pre`, `post` (interp string), `keyframes` (bool), `points` (`[{tick*, value*, interp?}]`) | Passing `points` replaces all existing envelope keyframes. `pre`/`post`/`interp` silently fall back to `linear` on typos. |
| `bbs_keyframe_curve` | write | `id*`, `source*` (`replay_entity\|replay_property\|camera_clip`), `channel*`, `action*` (`set_interp\|simplify\|shift\|insert_space\|copy_range`), `replayIndex` (for replay sources), `clipIndex` (for `camera_clip`), `index` or `tick` + `interp`/`v1..v4`/`lx/ly/rx/ry`/`duration`/`motionShift`/`shape` (`SQUARE\|CIRCLE\|TRIANGLE\|DIAMOND\|TRI_STAR\|FOUR_STAR\|FIVE_STAR\|SIX_STAR`), `offset` (`shift`), `where`/`ticks` (`insert_space`), `destTick`/`rangeStart`/`rangeEnd` (`copy_range`) | `interp` silently falls back to `linear` on typos. `replay_property` parses `channel` as `TrackId` (e.g. `pose.bones.right_arm`, `transform`). |
| `bbs_camera_set_mode` | write | `mode*` (`camera\|free\|orbit\|first_person\|third_person_back\|third_person_front\|pov` or `0..6`), `slot` (`0\|1`, `user_ui` only), `target` (`ai_workspace` [default] \| `user_ui`) | In `ai_workspace`, `"camera"` maps to `"film_camera"`. |
| `bbs_viewport_camera` | write | `action*` (`get\|set_free\|frame_replay\|orbit_snap\|dual_preview`), `id`, `target` (`ai_workspace` [default] \| `user_ui`), `x/y/z/yaw/pitch/roll/fov` (`set_free`), `replayIndex` (`frame_replay`, default `0`), `axis` (`front\|back\|left\|right\|top\|bottom`) & `zoom` (`orbit_snap`), `enabled`/`vertical`/`split` (`0.15..0.85`)/`pane2Mode` (`dual_preview`) | Controls preview viewport only; does not modify film camera clips. |

### Exact 40 Interpolation Keys (All Lowercase)
- Basic: `linear`, `constant`, `step`, `step_tick`
- Easing (`_in`, `_out`, `_inout` — NO underscore between `in` and `out`): `sine_*`, `circle_*`, `quad_*`, `cubic_*`, `quart_*`, `quint_*`, `exp_*`, `back_*`, `elastic_*`, `bounce_*`
- Splines: `cubic`, `hermite`, `bezier`, `auto`, `auto_clamped`, `bspline`

---

## 3. Screen VFX & Audio (4 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_screen_fx` | write | `id*`, `action*` (`list\|add\|set\|remove`), `type` (req `add`: `color\|letterbox\|vignette\|atmosphere\|lens_optics\|chromatic_aberration\|radial_blur\|halftone\|retro\|motion\|subtitle\|image\|video\|curve`), `tick`/`duration` (int, req `add`), `clipIndex` (req `set`/`remove`), `layer`, `title`, `enabled`, `properties`, `envelope`, `data` | `list` returns 0-based `index` in `film.camera`. `set`/`remove` do NOT type-check `clipIndex` (verify index first). |
| `bbs_audio_list` | read | `id` (opt) | Lists sound assets under `assets:sounds` and film audio clips. `filmClips` omits clip index — use `bbs_camera_get` to find index for `bbs_audio_remove`. |
| `bbs_audio_add` | write | `id*`, `audio*` (full Link e.g. `assets:sounds/music.wav`), `tick*` (int), `duration*` (int), `layer` (int) | Returns 0-based `clipIndex`. |
| `bbs_audio_remove` | write | `id*`, `index*` (int) | Throws if clip at `index` is not an `AudioClip`. |

---

## 4. Visual Preview, Session & UI State (6 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_storyboard_preview` | read | `id`, `ticks` (int array, **1..16**), `start` (default `0`), `end` (default `60`), `step` (default `15`), `cameraPov` (bool, default `true`), `cellWidth` (`120..640`, default `320`) | Best pre-export check! Renders up to 16 offscreen frames stitched into one PNG + saves PNGs under `config/bbs/settings/screenshots/mcp_storyboard_<ts>/`. Mutates `ws.cursor` while stepping. Throws if frame count > 16. |
| `bbs_camera_preview` | write | `tick*` (int), `id` | Seeks AI workspace to `tick` in `film_camera` mode and returns offscreen PNG + metadata. Safe way to preview `tick=0`. |
| `bbs_screenshot` | read | `target` (`ai_workspace` [default] \| `user_screen`) | `ai_workspace` captures offscreen via `McpVisionRenderer`; `user_screen` requires `mcpAllowUserControl=true`. |
| `bbs_session_status` | read | *(none)* | Combined snapshot: game status, AI workspace (`openFilmId`, `cursor`, `playing`), AI player, user panel, export status, playerPos. Always call first. |
| `bbs_ui_state` | read | *(none)* | Current screen, dashboard panel, dual preview, POV editor, and `aiWorkspace`. |
| `bbs_ui_open_dashboard` | write | `panel` (`film\|model\|morphing`) | **Always** requires `mcpAllowUserControl=true`. Do not call under default settings. |

---

## 5. Offscreen Video Export & Settings (5 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_video_settings` | write | `action*` (`get\|set`), `width`/`height` (`2..8096`), `fps` (`10..1000`), `codec` (`h264\|avc\|hevc\|h265\|av1\|vp9` or `0..3`), `cqp` (`0..51`), `motionBlur` (`0..6`), `heldFrames`, `delay`, `exportAudio`, `exportMinecraftSounds`, `separateAudioTracks`, `muteAudioWhileRender`, `exportPath`, `filenameFormat`, `hardwareAcceleration`, `gpuVendor` (`0=Auto,1=NVIDIA,2=AMD,3=Intel`) | Persists asynchronously via `saveLater()`. Check before exporting if specific resolution/FPS/codec is needed. |
| `bbs_film_export` | write | `id`, `target` (`ai_workspace` [default] \| `user_ui`), `width`, `height` (`160..1920` x `90..1080`, forced even), `fps` (`10..240`), `startTick` (default `0`), `endTick` (default `film.camera.calculateDuration()`), `filename` (no `.mp4` extension) | Runs async offscreen via `McpOffscreenVideoExporter` (1 frame per client render frame). Requires `endTick > startTick` (must have camera clips or explicit `endTick`!). Single export at a time. `mc_ai_vision` pauses export stepping on frames it captures. |
| `bbs_film_export_status` | read | *(none)* | Poll until `exporting=false`. Returns `progress`, `currentFrame`/`totalFrames`, `videoFolder`, `movieName`, `width`/`height`/`fps`, `offscreen`, `userRecording`/`userExporting`, and `lastError`. |
| `bbs_export_cancel` | write | *(none)* | Cancels active offscreen export (and `user_ui` export if `mcpAllowUserControl=true`). |
| `bbs_film_export_queue` | write | `id`, `target` (`ai_workspace` [default] \| `user_ui`) | In `ai_workspace`, exports only the single resolved film `0..duration`. |

---

## 6. Scripting, Batching & Built-In Guide (3 Tools)

| Tool | Mode | Parameters (`*` required) | Gotchas |
|---|---|---|---|
| `bbs_guide` | read | `topic` (opt: `overview` [default] \| `film-camera-export` \| `actors-animation-pov` \| `world-lights-physics` \| `ai-player-workspace-vision`, or short aliases `film`, `actors`, `world`, `ai`) | Runs directly on MCP thread (works in read-only/paused mode and before joining a world). Same guides are also exposed as MCP resources `bbs://guide/*`. |
| `bbs_batch` | write | `steps*`: `[{tool*, arguments?: object}]` | Identical handler to `bbs_script` (`$prev.<key>` and `$step[i].<key>` work in both). Blocks nested `bbs_batch`/`bbs_script`. No rollback on mid-batch error. Blocked in read-only/paused mode even if steps are reads. |
| `bbs_script` | write | `steps*`: `[{tool*, arguments?: object}]` | Substitution matches **exact full string values only** (not substrings inside a larger string) and reads top-level JSON keys from prior `content[0].text`, preserving original JSON type. |

*(Camera clip keyframe editing via `bbs_camera_clip_keyframe` is documented in `actors-animation-pov.md`.)*
