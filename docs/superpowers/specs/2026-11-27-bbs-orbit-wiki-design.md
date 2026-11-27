# BBS Orbit GitHub Wiki Design Specification

**Date:** 2026-11-27
**Target Repository:** `NotLeji/Project-Orbit` (GitHub Wiki: `NotLeji/Project-Orbit.wiki.git`)
**Language:** English
**Execution Model:** Orchestrated directly in the main session across 3 delivery phases

---

## 1. Objective & Audience

Build a complete, authoritative GitHub Wiki documenting all capabilities, tools, editors, parameters, workflows, and extension points of **BBS Orbit** (Minecraft 1.21.1, Fabric).

The wiki serves two primary audiences without beginner hand-holding tutorials:
1. **Creators & Technical Users** who need an exhaustive reference for every dashboard panel, camera/VFX clip, form type, built-in editor, in-world tool, command, physics rig, lighting option, POV clip, and video export setting.
2. **Contributors, Tool Builders & Addon Developers** who need clear maps of the embedded MCP server (93 tools), split-environment architecture, public `mchorse.bbs_mod.api` v1/v2 contracts, coding standards, and verification suites.

---

## 2. Repository & Staging Architecture

- **Publishing Target:** Native GitHub Wiki (`https://github.com/NotLeji/Project-Orbit.wiki.git`).
  - GitHub initializes `.wiki.git` only after one seed page exists in the repository's Wiki tab. All work is authored and committed cleanly in a standalone local git staging directory outside the `Project-Orbit` working tree (for example, a sibling `Project-Orbit.wiki/` directory), keeping `Project-Orbit` `master` completely clean of wiki files and media binaries.
  - Once the GitHub Wiki seed page exists, the staging directory is linked to `NotLeji/Project-Orbit.wiki.git` and pushed.
- **Directory Layout inside the Wiki Repo:**
  - Root Markdown pages (`Home.md`, `_Sidebar.md`, `_Footer.md`, `<Page-Slug>.md`).
  - Visual assets under `media/<section>/<slug>.webp` referenced via relative paths (`![caption](media/<section>/<slug>.webp)`).
  - Brand headers on `Home.md` reuse the official dark/light lockups from `bbs-orbit-logo-kit/` converted/copied into `media/brand/`.
- **Single-Source-of-Truth Discipline:**
  - Deep developer documents already maintained in the main repository (`docs/ARCHITECTURE.md`, `ADDONS.md`, `CONTRIBUTING.md`, `docs/addon-template/`) are summarized and indexed cleanly on the wiki with direct links to `Project-Orbit` files rather than duplicating volatile code listings.

---

## 3. Information Architecture & 23-Page Map

### Navigation Chrome
- `Home.md` — Hero `<picture>` dark/light brand lockup, concise capability overview, version/compatibility matrix, and categorized navigation hub.
- `_Sidebar.md` — Persistent 5-track navigation covering all 23 pages.
- `_Footer.md` — Target platform (`Minecraft 1.21.1 · Fabric · Java 21`) and quick links to repository `README.md`, `CONTRIBUTING.md`, `ADDONS.md`, `docs/ARCHITECTURE.md`, and Issues.

### Track 1 — Overview & Setup (3 Pages)
1. **`Home.md`** — Mod overview, feature capability matrix, compatibility table, quick index.
2. **`Installation-and-Compatibility.md`** — Runtime requirements (MC `1.21.1`, Java `21`, Fabric Loader `>=0.16.14`, Fabric API `0.116.12+1.21.1`), optional companion mod pairing (Sodium `0.8.13`, Iris `1.8.14-beta.1`), Prism Launcher setup, FFmpeg prerequisite, and `config/bbs/` directory layout.
3. **`Dashboard-and-Controls.md`** — Dashboard entry points (`UIDashboard`), landing screen (`UILandingScreen`), all 7 top-bar panels, Orbit & Flight camera controls, Transform Gizmos, Chalkboard (`UIChalkboard`), Utility overlay (`UIUtilityOverlayPanel`), Settings (`bbs.json` and `bbs_physics.json`).

### Track 2 — Core Filmmaking & Clips (6 Pages)
4. **`Film-and-Timeline-Editor.md`** — `UIFilmPanel`, tracks & clips, Undo History (`UIUndoHistoryOverlay`), Dope Sheet vs Graph Editor, Keyframe & Anchor interpolation, Motion Paths (`MotionPath`, `MotionPathPin`), Stencil Picker, Dual Preview (`DualPreviewLayout`, `PreviewPaneState`), LOD (`LodEngine`) and performance budgeting (`PerfPolicy`).
5. **`Camera-Clips-and-Converters.md`** — Overwrite clips (`IdleClip`, `PathClip`, `DollyClip`, `KeyframeClip`) and all clip converters; all 13 modifier clips (`Angle`, `Look`, `Orbit`, `Shake`, `ProceduralShake` + `ShakePreset`, `Tracker`, `DollyZoom`, `Drag`, `Translate`, `Entity`, `Math`, `Remapper`, `Component`); media & utility clips (`Audio`, `Subtitle`, `Image`, `Video`, `Curve`, Iris `ShaderCurvePicker`).
6. **`Screen-VFX-and-Post-Processing.md`** — Complete reference for `camera/clips/screen/`: `ColorClip` (`ColorCurveData`, `LookPreset`), `CinematicClip`, `AtmosphereClip`, `LensOpticsClip` (`LensDistortionOverscan`, `LensRadiusSettings`), `ChromaticAberrationClip`, `MotionClip`, `RadialBlurClip`, `HalftoneClip`, `RetroClip`, `LetterboxClip` (`AspectRatioPreset`), `GrainEffect`, and stacking/layering behavior.
7. **`Actor-Replays-Recording-and-Actions.md`** — Live recording (`Recorder`, `UIRecordOverlayPanel`), `ReplayKeyframes`, `ReplayItemUse`, all Action clips (`Attack`, `Damage`, `Swipe`, `PlaceBlock`, `BreakBlock`, `InteractBlock`, `UseItem`, `UseBlockItem`, `ReleaseUseItem`, `ItemDrop`, `Chat`, `Command`), Onion Skinning, Look-At Helper, Replay Batch Processor (`UIProcessReplaysPanel`), Bake IK, Animation-to-Pose, and Keyframe Sheet Filters.
8. **`Forms-and-Body-Parts.md`** — All form types (`Model`, `Block`, `Item`, `Mob`, `Structure`, `Billboard`, `Extruded`, `Label`, `Particle`, `VanillaParticle`, `Trail`, `Video`, `Framebuffer`, `Anchor`, and `Light` forms), `BodyPartManager` hierarchy, material visibility, pose visibility, and form transforms.
9. **`Audio-and-Video-Export.md`** — Built-in Audio Editor (`UIAudioEditorPanel`), audio importers (`WAVImporter`, `ToWAVImporter`, `CopyAudioImporter`), timeline waveform sync, FFmpeg encoder/muxer export settings (`PanelVideoExportSession`), codec/container tips, and alpha/high-resolution rendering.

### Track 3 — Built-In Studio Editors, Items & Commands (5 Pages)
10. **`Model-Editor-Rigging-and-IK.md`** — `UIModelEditorPanel`, supported model pipelines (Cubic, BOBJ, OBJ, VOX, OptiFine JEM/CEM), unified `IModel` / `RigBone`, poses, animations, IK (`cubic/ik/`), bone constraints (`cubic/constraints/`), welding (`cubic/weld/`), and model asset structure.
11. **`Texture-Manager-and-Pixel-Editor.md`** — `UITextureManagerPanel`, layers (`UILayersPanel`), animated frames (`UIFramesPanel`), resizing, texture extraction (`UITextureExtractOverlayPanel`), `PixelMacro`, and built-in image/skin importers (`PNGImporter`, `ToPNGImporter`, `GIFImporter`, `OldSkinImporter`).
12. **`Particle-Editor.md`** — `UIParticleSchemePanel` (Snowstorm-compatible scheme editor): emitter rate/lifetime/shape, particle motion/acceleration, tint/UV/billboard modes, collision rules, and binding schemes to `ParticleForm`.
13. **`Morphing-Model-Blocks-and-Tools.md`** — Player Morphing (`UIMorphingPanel`), `ModelBlock` & `UIModelBlockPanel` (world display props, equipment, sound, properties), `GunItem` (`GunProperties`, `GunZoom`, projectiles, commands), `UISelectorsOverlayPanel` (vanilla entity form overrides), and `UIChalkboard`.
14. **`Commands-and-Multiplayer.md`** — Full `/bbs` command reference (`BBSCommands`), `bbsEditing` gamerule, client-server `PacketCrusher` sync behavior, multiplayer film playback, and shared asset distribution.

### Track 4 — BBS Orbit Signature Systems (3 Pages)
15. **`Physics-Engine.md`** — Jolt Physics (`jolt-jni`) architecture and controls: rigid bodies (`FormBody`), collision shapes (`FormCollision`, `CollisionShapes`, `FormBounds`), ragdolls (`FormRagdoll`, `RagdollPoseApplier`), chains & bone chains (`FormChain`, `BoneChainRig`, `ChainRig`), cloth (`ClothForm`, `ClothRig`), balloons (`BalloonForm`, `BalloonRig`), structure destruction (`DestructionState`, `StructureRig`), POV hand physics (`PovHandRig`), time scaling & velocity release (`SwingWindow`), caching (`CacheBar`, `PhysicsCache`), and film baking (`PhysicsBake`).
16. **`LezyLight-and-Shaders.md`** — `PointLightForm`, `SpotLightForm`, `AreaLightForm`, `AmbientLightForm`; keyframeable structs (`LightAir` volumetrics, `LightBarn`, `LightStyle`, `LightToon`); shadow atlas, tile allocator, budgets & actor shadow tiles; bounce/water/glass dispersion; dust, flare, and gizmo passes; Iris shaderpack auto-patching (`PackPatcher`, `.lezypatch`, `PackLightUploader` binding 5, `ClusterGridUploader` binding 8).
17. **`POV-System.md`** — `PovClip` and overwrite-clip cutaway precedence (`PovCameraClips`), `PovCameraMode`, world-space first-person model (`PovFirstPersonModel`), `PovSmoothSneak`, `PovHandRenderer` & `HandBoneUtils`, `PovHudRenderer`, `PovOverlayRenderer`, `GuiActionRenderer`, and all 10 `PovActionClip` variants (`BossBar`, `CameraShake`, `Chat`, `Gui`, `Menu`, `ParticleEffect`, `ScreenEffect`, `StatusEffects`, `Toast`, `ViewParticle`).

### Track 5 — Automation, Contributors & Reference (6 Pages)
18. **`Embedded-MCP-Server.md`** — Enabling localhost HTTP/SSE JSON-RPC 2.0 server (`McpManager`, `McpServer`), IDE setup via `McpHarnessInstaller`, thread dispatch model (5000 ms timeout), and complete categorized reference of all 93 registered MCP tools verified against `src/**/mcp/tools/*.java`.
19. **`Architecture-Overview.md`** — High-level `src/main` vs `src/client` boundary, data flow, `PacketCrusher` channels (`bbs:c1`–`c20`, `bbs:s1`–`s16`), mixin counts (14 common, 89 client), and Mermaid diagrams linking to `docs/ARCHITECTURE.md`.
20. **`Addon-Development.md`** — Public `mchorse.bbs_mod.api` v1/v2 contract overview, registration lifecycle, custom forms/clips/editor extensions, `apiCheck` & `addonApiCheck`, linking to `ADDONS.md` and `docs/addon-template/`.
21. **`Contributing-and-Testing.md`** — Gradle commands (`build`, `check`, `apiCheck`, `apiDump`, `runClient`, `runServer`), strict `CONTRIBUTING.md` style rules (Allman braces, `this.`, class layout, `<150` LOC methods), all 14 wired + unwired standalone test suites, and PR checklist.
22. **`Troubleshooting-and-FAQ.md`** — Diagnostic lookup for Sodium/Iris version pairing, FFmpeg path/codec errors, Jolt native library loading, physics cache invalidation, shader pack reloads, LOD/frame-budget tuning, and missing asset resolution.
23. **`Shortcuts-and-File-Reference.md`** — Complete categorized Keyboard Shortcuts table (verified against `Keys.java` and `en_us.json`), `config/bbs/` asset/data/movie directory schema, and compact terminology index.

---

## 4. Standard Page Format

Every feature/tool page follows a uniform technical layout:
1. **Overview & Entry Points** — Purpose, dashboard/UI path, keybinds, and relevant config/data locations.
2. **Annotated Visual Map** — Photocraft-annotated static `.webp` showing exact UI regions with numbered badges matching the breakdown table below.
3. **Complete Reference** — Structured tables covering every mode, clip, form, parameter, action, or command verified directly from source and `en_us.json`.
4. **Animated `.webp` Demonstrations** — Embedded loops showing motion, visual shaders, physics simulation, camera curves, or multi-step UI behavior.
5. **Constraints & Technical Notes** — Performance/LOD interactions, compatibility rules, and edge cases.

---

## 5. Visual Capture, Photocraft Annotation & Animated WebP Pipeline

### 5.1 Demo Asset Staging
- Cherry-pick clean demo worlds, models, textures, and structures from the user's PrismLauncher `BBS L` instance into the untracked local development `run/` directory.
- Exclude personal files, unrelated meme images, or sensitive assets. Raw Prism assets are never committed to `Project-Orbit` or the wiki repo; only curated rendered screenshots and WebP clips are committed to the wiki repo.

### 5.2 Live Capture (`glovebox` + Embedded BBS MCP)
- Launch `./gradlew runClient` inside a dedicated `glovebox` X11 instance at a fixed `1280x720` resolution for consistent 16:9 framing and legible UI typography.
- **Dual-Control Strategy:**
  - Use **BBS Orbit's embedded localhost MCP server** to deterministically set up demo worlds, films, camera paths, replays, forms, physics rigs, LezyLight rigs, POV clips, and trigger clean direct video renders into `run/config/bbs/movies/`.
  - Use **`glovebox` MCP** (`screenshot`, `click`, `press_keys`, `move_mouse`, `drag`) to open live UI panels, context menus, gizmos, and capture raw PNG frames to a local temporary scratch directory outside git.
- **Iris Shaderpack Constraint:** Because Sodium (`0.8.13`) and Iris (`1.8.14-beta.1`) are `modCompileOnly` in dev `runClient`, dev `runClient` captures cover native BBS Orbit and native LezyLight deferred/volumetric rendering. Any Iris `.lezypatch` shaderpack visuals are captured from a runtime with Iris installed (such as the `BBS L` instance) and explicitly labeled as Iris-patched shaderpack output.

### 5.3 Photocraft Annotation Standard (`photocraft` MCP)
All static screenshots are processed through Photocraft (`doc_open`, `image.crop`, vector/shape/type layers, `doc_save` to `.webp`):
- **Cropping:** Crop tightly to the target panel/inspector for detail callouts; retain full `1280x720` for full workspace tours.
- **Official BBS Orbit Brand Callout Palette (`bbs-orbit-logo-kit/BRAND_GUIDELINES.md`):**
  - **Primary Arrows, Circles & Highlight Frames:** DaVinci Yellow (`#F5C443`), 3–4 px stroke, backed by a subtle Studio Charcoal (`#14171F`) outline/stroke for visibility over both dark BBS panels and bright Minecraft daylight.
  - **Numbered Step Badges:** Studio Blue (`#1E4799`) filled circle with bold Pure White (`#FFFFFF`) numerals (`1`, `2`, `3`...) corresponding to the numbered legend immediately below the image.
  - **Secondary Callouts / Comparisons:** Pure White (`#FFFFFF`) or Warm Gold (`#B87D0A`).
- **Static Export Spec:** `doc_save` directly to `media/<section>/<slug>.webp` (`quality: 90` or lossless where small UI text benefits; max width `1280px`; target `<= 350 KB`, hard cap `600 KB`).

### 5.4 Direct Render to Animated `.webp` Pipeline
- Source footage comes from direct BBS Orbit video renders (`run/config/bbs/movies/*.mp4`) for clean cinematic demos (camera paths, VFX, physics, LezyLight, POV) or sequential `glovebox` screenshots for interactive UI demos (timeline scrubbing, gizmo posing, Dual Preview toggle).
- Encode with `ffmpeg` (`libwebp_anim`):
  ```bash
  ffmpeg -y -i input.mp4 \
    -vf "fps=18,scale=854:-1:flags=lanczos" \
    -vcodec libwebp_anim -lossless 0 -compression_level 5 -q:v 72 -loop 0 -an \
    output.webp
  ```
- **Animated Export Budget:** Duration 2–5 seconds, target `<= 2.5 MB`, hard cap `4 MB` per file (adjust `fps` to 12–15 or `scale` to `720:-1` / `q:v 65` if a complex physics or volumetric clip exceeds budget).

---

## 6. Phased Delivery Plan & Visual Asset Matrix

### Phase 1 — Core Reference & Filmmaking (10 Pages + Chrome)
- **Pages:** `Home`, `_Sidebar`, `_Footer`, `Installation-and-Compatibility`, `Dashboard-and-Controls`, `Film-and-Timeline-Editor`, `Camera-Clips-and-Converters`, `Screen-VFX-and-Post-Processing`, `Actor-Replays-Recording-and-Actions`, `Forms-and-Body-Parts`, `Audio-and-Video-Export`, `Shortcuts-and-File-Reference`.
- **Static Annotated `.webp` (~16):** Dashboard landing & 7-panel top bar, transform gizmo & orbit camera HUD, Film Editor numbered zone map, Dope Sheet vs Graph Editor + anchor controls, Motion Path & Stencil Picker, Camera overwrite/modifier clip inspector, Screen VFX stack (`Color`, `LensOptics`, `Letterbox`), Replay list + action clips + onion skin overlay, Form picker & `BodyPart` hierarchy, Audio editor waveform view, Video Export settings dialog.
- **Animated `.webp` (4):**
  1. Timeline keyframe/curve scrubbing & Motion Path update.
  2. Camera Dolly/Path + Screen ColorGrade/VFX render.
  3. Actor Replay playback with onion skinning and action triggers.
  4. Form switching & multi-level `BodyPart` animation.

### Phase 2 — Studio Editors, In-World Tools & Orbit Signature Systems (8 Pages)
- **Pages:** `Model-Editor-Rigging-and-IK`, `Texture-Manager-and-Pixel-Editor`, `Particle-Editor`, `Morphing-Model-Blocks-and-Tools`, `Commands-and-Multiplayer`, `Physics-Engine`, `LezyLight-and-Shaders`, `POV-System` (plus Dual Preview visual additions to `Film-and-Timeline-Editor`).
- **Static Annotated `.webp` (~16):** Model Editor bone/IK/constraint workspace, Texture Manager layers/frames/macro UI, Particle Scheme Editor emitter/motion panels, Morphing panel + Model Block UI + Gun Item properties + Entity Selectors overlay, Dual Preview split pane, Jolt Physics panel + collision shapes + `CacheBar` / `PhysicsBake`, Ragdoll/Cloth/Destruction controls, LezyLight `Point`/`Spot`/`Area`/`Ambient` + `LightAir`/`LightBarn`/`LightToon` inspector, POV clip cutaway stack + HUD/GUI action timeline.
- **Animated `.webp` (6):**
  1. Dual Preview split-pane live camera switching.
  2. Model Editor IK bone posing & constraint deformation.
  3. Jolt Physics rigid-body collapse + ragdoll/destruction render.
  4. Jolt Physics cloth / balloon / bone-chain simulation render.
  5. LezyLight sweeping `SpotLightForm` + volumetric `LightAir` beam & barn doors.
  6. POV cutaway precedence + world-space hands + HUD/GUI action clips.

### Phase 3 — MCP Server, Contributors, Audit & Publish (5 Pages)
- **Pages:** `Embedded-MCP-Server`, `Architecture-Overview`, `Addon-Development`, `Contributing-and-Testing`, `Troubleshooting-and-FAQ`.
- **Visuals (~4 static `.webp` + Mermaid diagrams):** Embedded MCP settings & `McpHarnessInstaller` UI annotated screenshots; GitHub-native Mermaid diagrams for split-environment architecture, render/dual-preview pipeline, physics lifecycle, and MCP dispatch sequence.
- **Full Audit & Publish:** Automated link & media verification, WebP budget check, privacy/local-path scan, final staging commit, and push to `NotLeji/Project-Orbit.wiki.git`.

---

## 7. Verification & Quality Gates

1. **Codebase Ground Truth:** Every panel name, keybind, clip class, form type, command, gamerule, setting key, and MCP tool name is verified directly against `codebase-memory`, Java source files, and `src/client/resources/assets/bbs/assets/strings/en_us.json`.
2. **Visual & WebP Budget Gate:** Every static `.webp` is verified `<= 600 KB` (target `<= 350 KB`), every animated `.webp` is verified `<= 4 MB` (target `<= 2.5 MB`), and every Photocraft callout is visually confirmed aligned with its UI target.
3. **Link & Asset Integrity Gate:** A verification script validates that every internal wiki link resolves to an existing `.md` page, every `media/...` link resolves to an existing `.webp` file, and every page appears in `_Sidebar.md`.
4. **Privacy & Hygiene Gate:** Scan all wiki Markdown and filenames to confirm zero personal paths, credentials, tokens, emails, or unrelated personal assets from `BBS L` leak into the wiki repository.
5. **Publishing Gate:** Commit cleanly per phase in the standalone local wiki staging repo; push to `NotLeji/Project-Orbit.wiki.git` once the GitHub Wiki seed page is initialized.
