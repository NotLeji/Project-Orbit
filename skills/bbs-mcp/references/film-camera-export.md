# BBS MCP Reference: Film, Clips, Camera, Playback, Render, Export, UI & Batch

Conventions across this file:
- Timeline rate: **20 ticks/sec** (`frames = round(durationTicks * fps / 20.0)`).
- All indices (`replayIndex`, `clipIndex`, `index`, `toIndex`, `$step[i]`) are **0-based**.
- `id` is **optional** whenever a film is already open in `UIFilmPanel`, `McpWorkspace`, or an active world controller.
- Parameters marked `*` are required for that action. Prefixless type/form IDs auto-prefix `bbs:`.

---

## 1. Film Lifecycle, Markers & Categories (`bbs_film`)

- `list`: Lists saved film IDs on disk.
- `get`: Inspect full serialized film SNBT (`id`), preferring live open film over disk.
- `summary`: Compact AI-friendly film summary (duration, `dualPreview`, `markers`, `categories`, camera clips, replays, non-empty entity channels & form tracks). Prefer over `get`.
- `create`: `id*` — Create empty film on disk and open it in `McpWorkspace` / live sync.
- `save`: `data*` (SNBT/JSON MapType string) — Raw overwrite + live sync (`FilmBridge`). Do NOT pass without `data`.
- `duplicate`: `id*`, `newId*` — Copy film to `newId` on disk.
- `rename`: `id*`, `newId*` — Rename film on disk and update open UI/workspace references.
- `delete`: `id*` — Delete film on disk and close/stop live references.
- `open`: `id*`, `openUi` (bool, default `false`; `true` opens `UIFilmPanel` when `mcpAllowUserControl=true`) — Open film into live workspace.
- `close`: Unload active AI workspace film.
- `markers_list`: List timeline markers (`tick`, `color`, `title`).
- `marker_set`: `tick*` (int), `title`, `color` (`#RRGGBB` or hex int), `index` (opt update) — Create or update timeline marker.
- `marker_remove`: `index` OR `tick` — Remove a timeline marker.
- `categories_list`: List replay organization categories.
- `category_set`: `name*`, `color`, `collapsed` (bool), `remove` (bool) — Create, update, or remove a replay category.

---

## 2. Unified Clips Timeline (`bbs_clip`)

Controls Camera clips, Replay Action clips, and POV Action clips uniformly via `timeline`:
- `timeline`: `"camera"` (default) | `"actions"` (replay `replayIndex`) | `"pov_actions"` (replay `replayIndex`).

Actions:
- `types`: List available clip types (and all **40 exact interpolation keys**), or inspect `properties` defaults for `type`.
- `list`: List clips on the selected timeline (`index`, `type`, `tick`, `duration`, `layer`, `enabled`, `title`, optional `includeData`).
- `get`: Inspect a single clip at `clipIndex` (or `index`) with serialized SNBT `data`.
- `add`: `type*`, `tick*` (int), `duration` (int), `layer` (int), `title`, `enabled`, `data` (SNBT string), `properties` (object), `audio` (for audio clips, e.g. `assets:sounds/music.wav`). Blocks `bbs:chat` on `timeline="actions"` (use `pov_actions` `type="chat"` instead).
- `set`: `clipIndex*` (or `index`), plus `tick`, `duration`, `layer`, `enabled`, `title`, `properties`, `data`.
- `remove`: `clipIndex*` (or `index`).
- `duplicate`: `clipIndex*` (or `index`), `tickOffset` (opt shift) — Duplicate clip onto same timeline.
- `path`: Camera `PathClip` point management via `subAction*` (`list|add|set|remove|reorder|set_interp`), `clipIndex*`, `index`, `toIndex`, `x/y/z/yaw/pitch/roll/fov`, `pointInterp`, `angleInterp`.
- `envelope`: Fade envelope via `subAction*` (`get|set`), `clipIndex*`, `enabled`, `mode` (`0|1|2`), `fadeIn`, `fadeOut`, `pre`, `post`, `keyframes`, `points` (`[{tick*, value*, interp?}]`).
- `clip_keyframe`: Clip-relative keyframes (`list|add|delete` via `subAction*`), `clipIndex*`, `channel*`, `tick` (**clip-relative** `0..duration`), `value`, `keyframeIndex` (for `delete`). Used for `PovClip` 28 channels and `pov_actions` (e.g. `executed_text`).
- `audio_assets`: List audio assets under `assets:sounds` and `assets:audio`.

### Exact 40 Interpolation Keys (All Lowercase)
- Basic: `linear`, `constant`, `step`, `step_tick`
- Easing (`_in`, `_out`, `_inout`): `sine_*`, `circle_*`, `quad_*`, `cubic_*`, `quart_*`, `quint_*`, `exp_*`, `back_*`, `elastic_*`, `bounce_*`
- Splines: `cubic`, `hermite`, `bezier`, `auto`, `auto_clamped`, `bspline`

---

## 3. Director Camera & Viewport (`bbs_camera`)

- `get`: Return workspace camera mode/pose plus active film camera clip list (`includeData`).
- `set_mode`: `mode*` (`camera|free|orbit|first_person|third_person_back|third_person_front|pov` or `0..6`), `target` (`ai_workspace` [default] | `user_ui`), `slot` (`0|1`, dual preview).
- `set_free`: `x/y/z/yaw/pitch/roll/fov`, `target` (`ai_workspace` | `user_ui`).
- `set_orbit`: `x/y/z/yaw/pitch/distance` (or `zoom`), `axis`, `replayIndex` (`user_ui`), `target`.
- `frame_replay`: `replayIndex` (default `0`), `target` — Aim orbit camera at actor.
- `orbit_snap`: `axis` (`front|back|left|right|top|bottom`), `zoom`, `toggleOrtho`, `reset`, `target`.
- `dual_preview`: `enabled`, `vertical`, `split` (`0.15..0.85`), `pane1Mode`, `pane2Mode` (`auto` or mode), `focusedPane` (`0|1`).
- `ai_eye`: Switch workspace camera to AI player eye (`ai_eye`), optionally moving `[BBS AI]` via `x/y/z/yaw/pitch`.

---

## 4. Playback & World Films (`bbs_playback`)

- `action*`: `status | play | pause | stop | seek | restart | world_play | world_stop | world_list`
- `target`: `auto` (default: drives workspace + syncs open UI panel if `mcpAllowUserControl=true`) | `ai_workspace` | `user_ui`
- `tick` (req `seek`), `id`, `withCamera` (bool on `world_play`; `true` requires `mcpAllowUserControl=true`).

---

## 5. Offscreen Rendering, Storyboards & Vision (`bbs_render`)

Read-only capture tool (`isMutating=false`; `screen` checks `mcpAllowUserControl=true`):
- `frame`: `tick` (default active cursor), `id` — Seek offscreen `film_camera` to exact `tick` and return PNG + metadata.
- `storyboard`: `id`, `ticks` (1..16 int array) OR `start` (0), `end` (60), `step` (15), `cameraPov` (bool, default `true`), `cellWidth` (`120..640`) — Stitch up to 16 offscreen frames into contact sheet PNG.
- `vision`: `source` (`ai_eye` [default] | `free` | `film_camera` | `orbit`), `x/y/z/yaw/pitch/roll/fov`, `width`/`height`, `filmId`/`id`, `tick` (defaults to `-1` = cursor when omitted; explicit `0` renders tick 0!), `includeAiFilm`, `hideAiAvatar`, `savePath`.
- `screen`: Capture user game framebuffer PNG (requires `mcpAllowUserControl=true`).
- `sight`: Spatial block/entity raycast + 2D screen bounds (`maxDistance`, default `64`) without GPU readback.

---

## 6. Video Export & Settings (`bbs_export`)

- `start`: `id`, `target` (`ai_workspace` [default] | `user_ui`), `startTick`, `endTick`, `width`, `height`, `fps`, `filename` (no `.mp4`).
- `queue`: `id`, `target` (`ai_workspace` [default] | `user_ui`).
- `status`: Return export progress (`exporting`, `progress`, `currentFrame`/`totalFrames`, `videoFolder`, `movieName`, `lastError`, `userExporting`).
- `cancel`: Cancel active offscreen export (or UI export if `mcpAllowUserControl=true`).
- `settings_get` / `settings_set`: Read or update `width`, `height`, `fps`, `codec` (`h264|hevc|av1|vp9`), `cqp`, `motionBlur`, `heldFrames`, `delay`, `exportAudio`, `exportMinecraftSounds`, `separateAudioTracks`, `muteAudioWhileRender`, `exportPath`, `filenameFormat`, `hardwareAcceleration`, `gpuVendor`.

---

## 7. UI, Settings, Session & Batch (`bbs_ui`, `bbs_session`, `bbs_batch`)

- `bbs_ui`: `action*` (`state | open_dashboard | sync | placement | settings_get | settings_set`). `open_dashboard` accepts `panel`: `film | morphing | model_blocks | particles | model_editor | textures | audio`. `sync` pushes disk/live film updates across `UIFilmPanel`, `McpWorkspace`, and active world controllers. `placement` controls the Film Placement tab (`enabled`, `brushMode`, `radius`, `count`, `spacing`, `snapToSurface`, `reseed`, `yaw`, `pitch`, `rotationStep`, `rotate`, `faceCamera`, `resetOrientation`, `placeAtCurrentTick`, `sourceMode`, `cloneReplayIndex`, `formId`/`model`, `x/y/z`, `stamp`; requires `mcpAllowUserControl`), and `state` includes active `placement` telemetry. `settings_get` / `settings_set` manage non-`mcp` BBS settings (token redacted).
- `bbs_session`: `action` (`status` [default] | `guide` | `task_begin` | `task_end`), `topic` (`overview | film-camera-export | actors-animation-pov | world-lights-physics | ai-player-workspace-vision`), `label` (optional undo task label for `task_begin`).
- `bbs_batch`: `steps*`: `[{tool*, arguments?: object}]` with `$prev.<key>` and `$step[i].<key>` substitution. Main-thread steps run in a single pass and coalesce film disk writes + UI syncs until the batch finishes. Blocks nested `bbs_batch`.
