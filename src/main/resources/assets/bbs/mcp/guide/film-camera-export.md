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
- `open`: `id*` (or `ids`: `string[]`), `openUi` (bool, default `false` for single `id`, `true` for `ids`; requires `mcpAllowUserControl=true`), `newTab` (bool, default `false`), `activeId` (string, defaults to first ID with `ids`), `replaceTabs` (bool, default `false`) — Open film(s) into live workspace and/or `UIProjectPanel` tabs. All IDs are validated upfront and deduplicated.
- `close`: Unload active AI workspace film.
- `markers_list`: List timeline markers (`tick`, `color`, `title`).
- `marker_set`: `tick*` (int), `title`, `color` (`#RRGGBB` or hex int), `index` (opt update) — Create or update timeline marker.
- `marker_remove`: `tick*` (int) — Remove timeline marker at `tick`.
- `categories_list`: List replay organization categories.
- `category_set`: `category*` (string), `color`, `expanded` (bool), `remove` (bool) — Create, update, or remove a replay category.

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
- `mask`: `ColorClip` multi-mask & Pen/Bezier path mask management via `subAction*` (`list|add|set|remove|reorder|smooth_path|clear`), `clipIndex*`, optional `tick` (clip-relative; keys `masksChannel` when set), `index`, `toIndex`, `title`, `shape` (`ELLIPSE|RECTANGLE|LINEAR|PATH`), `blendMode` (`ADD|SUBTRACT|INTERSECT`), `invert`, `centerX/centerY` (`0..1`), `sizeX/sizeY` (`0..4`), `rotation` (deg), `feather` (`0..4`), `opacity` (`0..1`), `closed`, `nodeIndex`, `smoothness` (`0..2`).
- `clip_keyframe`: Clip-relative keyframes (`list|add|delete` via `subAction*`), `clipIndex*`, `channel*`, `tick` (**clip-relative** `0..duration`), `value`, `keyframeIndex` (for `delete`). Used for `PovClip` 28 channels, `ColorClip` (`masks`, `liftIntensity`, etc.), and `pov_actions` (e.g. `executed_text`).
- `audio_assets`: List audio assets under `assets:sounds` and `assets:audio`.
- **`bbs:subtitle` effects (`properties`):** Supports transitions (`transitionIn`, `transitionOut`, `transitionInDuration`, `transitionOutDuration`, `transitionDistance`), per-character motion (`motionType`, `motionAmplitude`, `motionSpeed`, `motionFrequency`), shader styles/blur (`styleType`, `styleIntensity`, `styleSpeed`, `styleColor`, `blurAmount`), scene depth occlusion (`behindObject`, `behindDepth`, `behindUseTrackDepth`, `behindDepthBias`, `behindSoftness`), and 3D tracking (`trackEnabled`, `trackMode`, `trackTarget`, `trackGroup`, `trackOffset`, `trackScaleByDistance`, `trackReferenceDistance`).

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

Read-only capture tool (`isMutating=false`; `screen` checks `mcpAllowUserControl=true`).
All preview/capture actions below (`frame`, `storyboard`, `vision`, `form_preview`, `model_preview`) default to `format="image"` (PNG) and also support **pure-CPU alternative vision** via `format="text"|"ascii"|"emoji"|"hybrid"` + optional `cols` (`16..96`, default `40`), `rows` (`8..48`, default `20`), and `maxDistance` (default `64`) for AI models without native image vision:
- `frame`: `tick` (default active cursor), `id`, optional `format`/`cols`/`rows` — Seek offscreen `film_camera` to exact `tick` and return PNG or pure-CPU text/ASCII/Emoji world view.
- `storyboard`: `id`, `ticks` (1..16 int array) OR `start` (0), `end` (60), `step` (15), `cameraPov` (bool, default `true`), `cellWidth` (`120..640`), optional `format`/`cols`/`rows` — Stitch up to 16 offscreen frames into a contact sheet PNG, or return per-tick CPU text/ASCII/Emoji frames. Prefer over multiple `frame` calls.
- `vision`: `source` (`ai_eye` [default] | `free` | `film_camera` | `orbit`), `x/y/z/yaw/pitch/roll/fov`, `width`/`height`, `filmId`/`id`, `tick` (defaults to `-1` = cursor when omitted; explicit `0` renders tick 0!), `includeAiFilm`, `hideAiAvatar`, `savePath`, optional `format`/`cols`/`rows`/`maxDistance`.
- `form_preview` / `model_preview`: Isolated studio preview (`model`, `replayIndex`, `formPath`, `formData`, `animation`, `angle`: `three_quarter|front|back|left|right|top|bottom|sheet`, `focusBone`, `highlightBone`, `highlightCube`, `showPivots`, `showWireframe`, `showBounds`, `tick`, `ticks` [1..16 for frame-by-frame text/ASCII/Emoji animation], `format`, `cols`, `rows`, `width`, `height`, `savePath`).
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

- `bbs_ui`: `action*` (`state | open_dashboard | sync | placement | settings_get | settings_set | thumbnail_cache | tabs_list | tab_switch | tab_close`).
  - `state` includes active `placement` telemetry, Replay Editor multi-selection (`replayEditorSelected`, `selectedReplayIndices`), and open tab state (`openTabs`, `activeTabIndex`, `activeTabId`).
  - `open_dashboard` accepts `panel`: `film | morphing | model_blocks | particles | model_editor | textures | audio`, plus `id`, `ids`, `activeId`, `replaceTabs`, `newTab` for `film`.
  - `tabs_list` returns `{openTabs, activeTabIndex, activeTabId}` (read-only). `tab_switch` and `tab_close` accept `id` or `index` (requires `mcpAllowUserControl`).
  - `sync` pushes disk/live film updates across `UIFilmPanel`, `McpWorkspace`, and active world controllers.
  - `placement` controls the Film Placement tab (`enabled`, `brushMode`, `radius`, `count`, `spacing`, `snapToSurface`, `reseed`, `yaw`, `pitch`, `rotationStep`, `rotate`, `faceCamera`, `resetOrientation`, `placeAtCurrentTick`, `sourceMode`, `cloneReplayIndex`, `formId`/`model`, `x/y/z`, `stamp`; requires `mcpAllowUserControl`).
  - `thumbnail_cache`: `subAction*` (`stats | clear`) — Inspect or clear the texture/model thumbnail cache.
  - `settings_get` / `settings_set` manage non-`mcp` BBS settings (token redacted).
- `bbs_session`: `action` (`status` [default] | `guide` | `task_begin` | `task_end`), `topic` (`overview | film-camera-export | actors-animation-pov | world-lights-physics | ai-player-workspace-vision | model-editor`), `label` (optional undo task label for `task_begin`).
- `bbs_batch`: `steps*`: `[{tool*, arguments?: object}]`.
  - **Variable chaining:** Any string value `$prev.<key>` or `$step[i].<key>` (0-based) inside `arguments` (including nested objects/arrays) is substituted with that top-level key's exact JSON value from the referenced step's output.
  - **Coalesced fast-path:** Pure film/client batches run inline in a single main-thread pass and coalesce disk saves + UI syncs until completion (automatically flushing before any `bbs_render` or `bbs_export` step). Server/async tools (`mc_*`, `bbs_form:morph_*`, `bbs_scene` non-`assets`, `bbs_actor:bake`) still run inside `bbs_batch` in one round-trip, off the inline fast-path.
  - **Limits:** Nested `bbs_batch` throws. Under `mcpReadOnly=true`, any mutating step inside a batch is blocked. Never mix `bbs_export` into a build/preview batch.
