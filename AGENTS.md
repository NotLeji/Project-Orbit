# Repository Guidelines

## Project Overview
BBS Orbit (`bbs`) is an in-engine cinematic animation and video production mod for Minecraft 1.21.1 using Fabric Loader and Yarn mappings. It provides keyframe timelines, camera tracks and screen post-processing clips, actor replays, model editing (Cubic/BOBJ/OBJ/VOX/JEM with IK/constraints), Jolt-powered physics simulation, dynamic deferred/volumetric lighting (`LezyLight`) with Iris shaderpack patching, custom particles, and an extensible addon API (`mchorse.bbs_mod.api`).

## Architecture & Data Flow
- **Split Environment (`src/main` vs `src/client`)**:
  - `src/main`: Common & server logic (`BBSMod`, actions, blocks, films, forms, models, network serialization, physics core/state, `LezyLight` core data/API).
  - `src/client`: Client UI framework, timeline/dope sheet editors, camera controllers, OpenGL shaders, physics scene simulation (`Jolt` via `jolt-jni`), collision markup, `LezyLight` shadow/composite/volumetric passes, and Iris/Sodium integration.
  - `src/addonApiChecks`: Headless Fabric pre-launch verification suite asserting `mchorse.bbs_mod.api` contracts (`AddonApiCheck`, mod id `bbs_api_check`) without opening a game window.
  - `api/`: Canonical public API bytecode snapshot (`api/bbs-api.txt`, `javap -protected` signatures) enforced by Gradle `apiCheck`.
- **Projects & Characters (`film/`, `ui/film/`)**: `ProjectManager` serializes `Project` data (`SaveVersion.CURRENT = 3`, with `ProjectCharacterRenameMigration` auto-converting legacy `bbs/films/*.dat` backups into `bbs/projects/`; `Project.dualPreview*` persists dual-preview settings; `Project.media` `ValueLinkList` stores per-project external `file:` links); `BaseProjectController` and `WorldProjectController` drive animation ticks and `Character` keyframes (`CharacterKeyframes`, `CharacterItemUse`); `Recorder` captures actor actions. On client, `LodEngine` (`film/lod/`) and `PerfPolicy` (`film/perf/`) schedule LOD and frame budgets, while `DualPreviewLayout` and `PreviewPaneState` drive split-pane dual camera preview in `UIProjectPreview`/`UIProjectController`; `UIProjectPanel.isEditingOnScreen()` (via `UIDashboardPanels.isPanelShown`) guards global `BBSRendering` preview/dual-preview mutations when the dashboard is closed. `UIClips.acceptMediaDrop` links dropped external audio/video files directly via `FileSourcePack` (zero copy into `bbs/assets/`), snapping to the playhead and visible middle/mouse layer; cross-project character and clip copy/paste are supported via `UICharactersEditor` and `UIClips`.
- **POV Subsystem & Actions (`pov/`, `actions/`)**: Common data and clip logic (`PovClip` with per-clip `cursorTexture`/`cursorCrop` falling back to `BBSSettings.povCursor*`, `PovCameraClips` including overwrite-clip cutaway precedence via `isOverwriteCameraClip`/`getActivePovClip`/`isHighestPovClip`, `RecordedPovActions`, `RecordedHandData`, `RecordedHudData`, `HandBoneUtils`, `PovActionClip` variants, `ActionRecorder.activeBreakClips` block-crack flicker prevention, `PlayerInventorySnapshot` pre-record full inventory snapshot/restore in `ActionRecorder`/`ActionManager`, `ContainerLid` syncing `ShulkerBoxBlockEntity` open/close lids and sounds, `BlockEntitySync` marking dirty + chunk updates for unchanged block-state NBT sync across `PlaceBlockActionClip` and `DamageControl`, `InteractBlockActionClip` `onUseWithItem` support, and `ServerPlayNetworkHandlerMixin.onSignUpdateHead` pre-edit sign capture) paired with client camera/hand/HUD/GUI/overlay playback and recording (`PovCameraMode`, `PovFirstPersonModel`, `PovPlaybackContext`, `PovSmoothSneak`, `PovHandRenderer` with world-layer depth compression and `putItemGizmoMatrix` item-pose 3D gizmo alignment, `PovHandMatrices`, `PovHudRenderer`, `PovOverlayRenderer`, `PovCursorRenderer`, `GuiActionRenderer`, `SignScreenRenderer` for `GUI_SIGN`, `PovRecordingSession`).
- **Camera System (`camera/`, `camera/clips/`)**: `CameraController` evaluates overwrite clips (`IdleClip`, `PathClip`, `DollyClip`, `KeyframeClip`), modifier clips (`AngleClip`, `LookClip`, `OrbitClip`, `ShakeClip`, `TrackerClip`, `DollyZoomClip`, etc.), media clips (`AudioClip`, `SubtitleClip` with transitions, per-character motion, shader styles/blur, scene depth occlusion, 3D tracking via `SubtitleEffectMath`/`UISubtitleRenderer`, and Whisper STT grouping via `SubtitleSpeechGrouper`/`UISpeechToSubtitleOverlayPanel`), and screen post-effect clips (`camera/clips/screen/`, `ColorGradeRenderer`).
- **Forms & Models (`forms/`, `cubic/`, `bobj/`)**: Polymorphic visual components (`ModelForm`, `BlockForm`, `ItemForm`, `StructureForm`, `BillboardForm`, `ParticleForm`, `CensorForm` with 3D mosaic/blur/bar/texture via `CensorFormRenderer`, `LightForm` variants, etc.) plus unified `IModel` / `RigBone` abstractions over Cubic `Model` (with `cubic/ik/` including `ModelIKRuntime.applyPoseDataAndSnap`/`snapControllersToPose` for FK pose presets, `cubic/constraints/`, `cubic/jem/`, `cubic/weld/`) and `BOBJModel` skeletons. Client form previews use `FormThumbnailCache` (`2048x2048` atlas + async persistent PNG disk cache in `config/bbs/settings/thumbnail_cache/`, cleared via `UIThumbnailCacheRow` or MCP `bbs_ui` `thumbnail_cache`), with `GameRendererMixin` advancing `RenderFrame.nextFrame()` even when world render is skipped; skin/texture painting in `UIPixelsEditor` uses dirty-rect `glTexSubImage2D` uploads and `LayerPropertyUndo`; viewport motion paths (`MotionPath`, `MotionPathBones`, `UIMotionPathContextMenu`, `ValueMotionPath`) support tracked bones. Classic 3D transform gizmo (`Gizmo`, `GizmoPalette`) uses anti-misclick stencil hitbox inflation (`1.35x` rings, `axisOffset * 0.4F` box pad), `gizmoHoverTolerance` default `8`, and optional colorblind presets (`gizmoColorblind` default `false`, 4 presets with live X/Y/Z swatch preview in `UIGizmoColorblindRow`).
- **Settings & Clip Defaults (`settings/`, `settings/ui/`)**: `BBSSettings` (`bbs.json`), `PhysicsSettings` (`bbs_physics.json`), and `ClipsPanelSettings` (`clips_panel.json` — default `enabled`, `duration`, and property defaults across `factoryCameraClips` and `factoryActionClips`), rendered in `UISettingsOverlayPanel` via `UIValueMap` (`ValuePoint`, `ValuePosition`, `ValueTransform`, `ValuePlacement`, `ValueLink`, `ValueVector4f`, numeric/mode/color editors) and `UIValueFactory` (which sets initial widget values immediately in addition to attaching `valueBinding`).
- **Physics Subsystem (`physics/`, `physics/client/`)**:
  - Common state & Jolt wrapper in `physics/engine/` (`JoltEngine`, `PhysicsWorld`, `PhysicsCache`, `BodyDrive`, `KinematicDrive`, `SwingWindow`) and form state/modifiers (`FormBody`, `FormCollision`, `FormRagdoll`, `FormChain`, `ClothForm`, `BalloonForm`, `DestructionState`).
  - Client scene orchestration (`FilmScene`, `FilmScenes`, `SceneBuilder`, `SceneMath`), rigs (`BodyRig`, `BoneRig`, `PovHandRig` driven by `PovHandPhysicsPose` & `Replay.povHandPhysics`, `RagdollRig`, `BoneChainRig`, `ChainRig`, `ClothRig`, `BalloonRig`, `StructureRig`), collision measurement (`CollisionShapes`, `FormBounds`), pose substitution (`RagdollPoseApplier`), and film baking (`PhysicsBake`).
- **LezyLight Subsystem (`lezylight/`, `forms/forms/lights/`)**:
  - Common light model (`Light`, `LightRegistry`, `LezyLightAPI`), `LightForm` hierarchy (`PointLightForm`, `SpotLightForm`, `AreaLightForm`, `AmbientLightForm`), and keyframeable struct values (`LightAir`, `LightBarn`, `LightStyle`, `LightToon`, `LightFactories`).
  - Client pipeline (`LezyLightRenderer` hooked via `BBSModClient` & Fabric `WorldRenderEvents`): collectors (`FormLightCollector`, `FilmLightTracker`, `ModelBlockRenderTracker`, `GlassDispersion`, `BounceLight`, `WaterLight`), time-sliced shadow atlas & caches (`ShadowAtlas`, `ShadowTileAllocator`, `ShadowMapper`, `ShadowStateCache`, `ShadowCandidates`, `ShadowCasters`, `ShadowBudget`, `OccluderCache`, `ActorShadowTiles`), screen-space masks & deferred/air passes (`RenderPassHelper` including `blitDepth` for Sodium/Iris depth-format matching, `CharacterMask`, `CategoryMask`, `GroupMask`, `LightCompositor`, `VolumetricPass`, `PackLightSnapshot`, `DustPass`, `FlarePass`, `GizmoPass`), and Iris SSBO/patcher integration (`IrisCompat`, `PackPatcher`, `PackLightUploader` binding 5, `ClusterGridUploader` binding 8).
- **VFX Subsystem (`vfx/`, `graphics/screen/`)**: Native MC 1.21.1 VFX suite providing 7 forms (`FxForm`, `CurveForm`, `BeamForm`, `DomeForm`, `WindForm`, `DestructionBoxForm` with keyframeable preset/explosion/fracture/particle tracks, `ExplosionForm`) and 3 camera/screen clips (`ImpactClip`, `ShaderClip`, `FollowCurveClip`, plus hidden legacy `ImpactFrameClip`). Covers Jolt destruction physics (`DestructionPhysics`), underground/indoor cave collider filtering (`DestructionBoxFormRenderer.shouldIncludeWorldColliderCell`, `BAKE_LOGIC_VERSION = 12`), underground sky-light clamping and Iris vertex attribute indices (`Attributes.MID_TEXTURE_UV = 7`, `Attributes.TANGENTS = 8`) in `DestructionPhysVAO`/`DestructionStaticVAO`/`DestructionBallisticVAO`, procedural sub-block fracture geometry (`DestructionFractureMesh`: Octant, 3D Voronoi shards, Fractured Voxel rubble, 27-pebble Block Particles, plus `DestructionSectorDraw` particle-sprite fallback for non-full blocks), persistent GZIP world block recovery (`DestructionCapture` with thread-safe atomic writes and `DestructionBoxForm` undo/redo world block sync), `VfxQuality` presets (`Auto`/`High`/`Medium`/`Low`, forced `High` on export), `DeepGlowPass` Dual-Kawase bloom (shared `runDualKawase`), Blend Modes + `VfxOIT`, Smear Frames + Motion Lines, chained Follow Curve (`CurveForm.FOLLOW_*` constants + cycle-safe `resolvesToCurve()`), and chunk-section `WindFoliage`.
- **Network Pipeline (`network/`)**: `PacketCrusher` fragments payloads into 30,000-byte chunks (`BUFFER_SIZE = 30_000`) over per-packet Fabric `CustomPayload` channels registered in `ServerNetwork` (`bbs:c1`–`bbs:c20` S2C, `bbs:s1`–`bbs:s17` C2S, including `s17` `PreviewSnap` survival gravity lock owned by `PlayerSnapLock` with join auto-heal and disconnect/shutdown unlock) using BBS binary serialization (`BaseType`, `MapType`, `ListType`).
- **Embedded MCP Server (`mcp/`, `mcp/tools/`)**: Localhost HTTP/SSE JSON-RPC 2.0 server (`McpManager`, `McpServer`, `McpProtocol`, `McpGuide`, `McpToolRegistry`, `McpDispatcher` with 5000ms main/client/server thread dispatch, plus `McpHarnessInstaller` for client IDE setup). Emits built-in filmmaking `instructions` on `initialize` and serves 6 bundled markdown guides via `resources/list`+`resources/read` (`bbs://guide/*`, including `bbs://guide/model-editor`, mirrored with `skills/bbs-mcp/`) and `bbs_session(action="guide")`. Exposes 25 consolidated tools across common/server (`MinecraftServerTools`, `MinecraftWorldMcpTools`, `BbsCommonTools` including `bbs_film` `media_list`/`media_add` and live `FilmBridge` syncing `UIProjectPanel`/`UICharactersEditor` and `UIModelEditorPanel` MCP undo, `BbsProjectExtraTools` (including `bbs_actor` follow-curve flags `followCurveEnabled`, `followCurveTarget`, `followCurveAlign`), `BbsPovMcpTools`, `BbsAnimationMcpTools`, `BbsModelAuthoring`, `BbsCameraVfxMcpTools`, `BbsSceneMcpTools` including `bbs_physics` `form_set_destruction` for both `StructureForm` and `DestructionBoxForm`, `McpAiPlayerTools`, `BbsRigMorphMcpTools`) and client (`MinecraftClientTools`, `BbsClientTools`, `BbsClientExtraTools`, `BbsDirectorClientTools`, `BbsModelMcpTools` for direct Blockbench-style 3D model/UV/texture/animation authoring with live hot-reload, `McpAiVisionTools` + `McpStudioPreviewRenderer` + pure-CPU `McpTextVision` sharing `McpSightQuery.CameraBasis` for alternative `format=text|ascii|emoji|hybrid` world ray-grid and multi-tick studio/form previews alongside default PNG `format=image`, `McpAiWorkspaceTools`, `BbsLipSyncMcpTools`).
- **Lip-Sync Subsystem (`lipsync/`)**: Client-side audio and text-driven mouth animation (`LipSyncController`, `TextLipSync`, `WhisperRecognizer`, `ModelStore`, `AudioExtractor`, `KeyframeBaker`, `MouthRig`, `VisemeTimeline`, `UILipSyncFormPanel`) with embedded `bbs_lipsync` MCP tools (`BbsLipSyncMcpTools`).
- **Render & Shader Interop (`mixin/client/`, `BBSShaders`)**: 15 common mixins (`bbs.mixins.json`) and 94 client mixins (`bbs.client.mixins.json`, including `iris/*`). `IrisSourceMixin` and `IrisSamplersMixin` wire `PackPatcher` (`/lib/lezylight_lights.glsl` splicing `lezylight_model.glsl` + `.lezypatch` hooks) and dynamic shadow/mask samplers into Iris packs, while `BBSShaders` loads standalone `light_*`, `subtitles`, and `censor` programs for non-pack / volumetric / VFX rendering, and `ChromaSkyBillboard` renders the chroma sky backdrop in camera view space. Editor fullbright (`NightVision`) is scoped to `LightmapTextureManagerPovMixin` (vanilla lightmap) and `EyeBrightnessPovMixin` (Iris `CommonUniforms#getNightVision`) so `BackgroundRenderer` keeps sky and fog dark.

## Key Directories
- `src/main/java/mchorse/bbs_mod/`: Core entry point (`BBSMod`), `actions/`, `api/`, `audio/`, `blocks/`, `bobj/`, `camera/`, `cubic/`, `data/`, `entity/`, `film/`, `forms/`, `items/`, `l10n/`, `lezylight/`, `math/`, `mcp/`, `mixin/`, `morphing/`, `network/`, `obj/`, `physics/`, `pov/`, `resources/`, `settings/`, `ui/`, `utils/`, `vfx/`, `vox/`.
- `src/client/java/mchorse/bbs_mod/`: Client entry point (`BBSModClient`), `api/`, `audio/`, `camera/`, `client/`, `cubic/`, `film/`, `fonts/`, `forms/`, `graphics/`, `importers/`, `l10n/`, `lezylight/` (`collect/`, `iris/`, `render/`, `shadow/`), `lipsync/`, `mcp/`, `mixin/client/` (`iris/`, `sodium/`), `network/`, `particles/`, `physics/`, `pov/`, `selectors/`, `settings/`, `ui/`, `utils/`, `vfx/`, `video/`.
- `src/main/resources/assets/bbs/shaders/`: Core shaders (`core/light_*.fsh`), shared includes (`include/lezylight_model.glsl`, `bbs_pixelart.glsl`), and Iris pack patches (`lezylight/patches/*.lezypatch`, `lezylight_lights.glsl`).
- `src/addonApiChecks/`: Fabric pre-launch API contract test suite (`AddonApiCheck`).
- `src/test/java/mchorse/bbs_mod/`: Headless verification `main` suites (`camera/`, `client/`, `cubic/`, `data/`, `discord/`, `editor/`, `film/`, `forms/`, `importers/`, `items/`, `lezylight/`, `lipsync/`, `mcp/`, `physics/`, `pov/`, `ui/`, `utils/`, `vfx/`, `video/`).
- `api/`: Canonical API dump (`bbs-api.txt`).
- `docs/`: Developer documentation (`ADDONS.md` at root, `docs/ARCHITECTURE.md`, `docs/addon-template/`, `docs/third-party/`, `docs/superpowers/`).

## Development Commands
```bash
./gradlew build                   # Compile all source sets, build jars, run apiCheck, run check
./gradlew check                   # Run all 14 headless verification suites + addonApiCheck
./gradlew apiCheck                # Verify public mchorse.bbs_mod.api against api/bbs-api.txt
./gradlew apiDump                 # Regenerate api/bbs-api.txt after intentional public API changes
./gradlew addonApiCheck           # Headless Fabric pre-launch public API contract tests
./gradlew migrationTest           # 2.5 save format migration checks
./gradlew anchorInterpolationTest # Keyframe & anchor interpolation checks
./gradlew lookTrackTest           # Look-channel & look-at baking checks
./gradlew previewSnapTest         # F6 camera snap lifecycle checks
./gradlew perfTest                # LOD ranking & replay evaluation budget checks
./gradlew editorToolsTest         # Editor clip/tool helper checks
./gradlew videoEncoderTest        # FFmpeg encoder/muxer argument checks
./gradlew audioImportTest         # Audio importer claim checks
./gradlew physicsCacheCheck       # Physics cache invalidation & wide-channel checks
./gradlew physicsSettingsCheck    # Physics settings serialization checks
./gradlew physicsPoseCheck        # PoseFrame world interpolation checks
./gradlew physicsSceneCheck       # Scene lifecycle, bend bounds, and ragdoll pose checks
./gradlew physicsSpeedCheck       # Physical time scaling & velocity release checks
./gradlew physicsDestructionCheck # Structure destruction & cached debris playback checks
./gradlew runClient               # Launch Fabric dev client
./gradlew runServer               # Launch Fabric dedicated server
./gradlew -I .github/ci/unwired-tests.init.gradle runUnwiredTests # Run all 34 unwired standalone suites
```

## Code Conventions & Common Patterns
Always read `CONTRIBUTING.md` first before writing code, refactoring, or opening a PR; strict adherence is mandatory:
- **Braces**: Allman style (`{` always on a new line).
- **Instance Qualifiers**: Mandatory `this.` on all instance field accesses and method calls.
- **Class Organization**:
  1. Fields: constants, static, instance
  2. Static initializer block (`static {}`)
  3. Static methods
  4. Instance constructors
  5. Instance methods
  6. Nested classes, interfaces, enums, records
- **Formatting**: Two blank lines between method/constructor/variable blocks; one blank line between consecutive `if` statements; methods strictly under 150 LOC.
- **Types**: No `var`; use diamond operator (`<>`); uppercase literal suffixes (`1F`, `2D`, `3L`); avoid FQNs in code bodies unless disambiguating collisions.
- **Comments**: English only — immediately translate any non-English comments encountered to English; in-body comments use `/* ... */` (never `//`); Javadoc `/** ... */` placed immediately above classes/methods before annotations.
- **Build Configurations**: Never alter Gradle configuration files (`build.gradle`, `gradle.properties`, `gradlew*`, `gradle/`) unless explicitly requested.

## Important Files
- `src/main/resources/fabric.mod.json`: Mod metadata, entrypoints (`BBSMod`, `BBSModClient`), and Fabric Loader dependencies.
- `src/main/resources/bbs.mixins.json`: Common Mixin config (15 mixins in `mchorse.bbs_mod.mixin`).
- `src/client/resources/bbs.client.mixins.json`: Client Mixin config (94 mixins in `mchorse.bbs_mod.mixin.client`, including Iris & Sodium).
- `src/main/resources/bbs.accesswidener`: Access widener for Minecraft internals (`RenderSystem`, `GlStateManager`, `MinecraftClient.framebuffer`, `Mouse`, `LivingEntity`).
- `build.gradle` & `gradle.properties`: Split Loom source sets, Jolt native dependencies (`jolt-jni` 6.0.0 / Linux ARM64 6.0.2), `modCompileOnly` Sodium/Iris + `modImplementation` JCPP/glsl-transformer deps, `apiCheck`, and headless test tasks.
- `api/bbs-api.txt`: Public API bytecode snapshot (`javap -protected` across `mchorse.bbs_mod.api`).
- `src/addonApiChecks/java/mchorse/bbs_mod/api/AddonApiCheck.java`: Pre-launch contract entrypoint.
- `src/main/java/mchorse/bbs_mod/network/ServerNetwork.java`: Authoritative `CustomPayload` channel IDs and server packet handlers.
- `src/client/java/mchorse/bbs_mod/client/BBSShaders.java` & `src/client/java/mchorse/bbs_mod/lezylight/LezyLightRenderer.java`: Shader program loader and client LezyLight bootstrap/constant check.
- `src/main/resources/assets/bbs/shaders/include/lezylight_model.glsl`: Shared GLSL lighting/shadow/toon model (its `LEZY_TILE`/`LEZY_NEAR` defaults must stay synced with `ShadowAtlas`).
- `CONTRIBUTING.md`, `ADDONS.md` & `LICENSE.md`: Mandatory code style & PR screenshot rules, public addon API guide, and dual-scope licensing (`LGPL-3.0-or-later` core/PRs, `MITNC-1.0` (`MIT + NO CLAUDE`) for `mchorse.bbs_mod.api` Addon API, preserved upstream MIT notices).

## Runtime/Tooling Preferences
- **Java**: Java 21 (`options.release = 21`).
- **Gradle**: 9.4.0 (`./gradlew`).
- **Fabric Loom**: `1.16-SNAPSHOT`.
- **Minecraft**: `1.21.1` (Yarn `1.21.1+build.3`, Fabric Loader `0.18.4` in dev / `>=0.16.14` in `fabric.mod.json`, Fabric API `0.116.12+1.21.1`, Sodium `0.8.13` `modCompileOnly`, Iris `1.8.14-beta.1` `modCompileOnly`).
- **Dependency Version Policy**: Companion mods target Sodium `0.8.13` + Iris `1.8.14-beta.1` (Modrinth release channel for Sodium 0.8.x on MC 1.21.1, compile-only in dev `runClient` to avoid Yarn refmap/mixin conflicts); avoid speculative multi-version compatibility shims.

## Testing & QA
- **Standalone Check Mains**: `src/test` does not use JUnit (`test.failOnNoDiscoveredTests = false`); `./gradlew check` runs the 14 `JavaExec` tasks above plus `addonApiCheck`.
- **Unwired Standalone Suites**: Additional `main` test classes in `src/test/java/mchorse/bbs_mod/` are not yet wired into `build.gradle` `check` (`actions.PlaceBlockActionClipTest`, `utils.BBSLogTest`, `pov.PovTest`, `editor.DualPreviewTest`, `film.CullingBoundsTest`, `fonts.SystemFontTest`, `forms.MobNonLivingPoseTest`, `physics.client.scene.PovHandPhysicsTest`, `mcp.BbsModelAuthoringTest`, `mcp.McpActorRecorderTest`, `mcp.McpAiGuardTest`, `mcp.McpHarnessInstallerTest`, `mcp.McpProtocolTest`, `mcp.McpToolRegistrationTest`, `mcp.McpVisionMathTest`, `mcp.McpWorkspaceTest`, `lezylight.LezyLightTest`, `lipsync.LipSyncTest`, `items.GunItemActionTest`, `camera.clips.ProceduralShakeClipTest`, `camera.clips.ScreenClipsTest`, `camera.clips.SubtitleEffectsTest`, `client.ChromaSkyBillboardTest`, `client.FlawlessFramesTest`, `cubic.jem.CemTest`, `forms.MaterialVisibilityTest`, `obj.ObjTransparencyTest`, `utils.pose.PoseVisibilityTest`, `vfx.BeamMathTest`, `vfx.BlendModeTest`, `vfx.CurveSplineTest`, `vfx.DestructionPhysicsTest`, `vfx.ImpactClipTest`, `vfx.SmearPropertiesTest`, `vfx.VfxQualityTest`, `vfx.WindFieldTest`) — 34 of which are run via `./gradlew -I .github/ci/unwired-tests.init.gradle runUnwiredTests` (others via custom `JavaExec`/`java -cp`).
- **Full Runtime Verification**: Avoid interactive `./gradlew runClient` in automated loops; use `mc-runtime-test` (`https://github.com/headlesshq/mc-runtime-test`) for headless full client/server integration testing.

## Diagnostic Logging & AI Bug/Crash Triage
All runtime diagnostics use `mchorse.bbs_mod.utils.BBSLog` (SLF4J logger `bbs.diag` + bounded 512-entry in-memory ring buffer with `[BBS:ENV]` header). Pull or export the buffer in one MCP call via `bbs_session(action="diag_log", write_file=true)` (writes `config/bbs/diag-latest.log`).

- **Canonical Format**: `[BBS:<SUBSYSTEM>][<EVENT>] key=val key2=val2` (single line per event, uppercase tags; `BBSLog.error(..., Throwable)` emits `err=<Class> errMsg=<msg>`, while `BBSLog.warnOnce(..., "err", e)` / `warn(..., "err", e)` emits `err=<e.toString()>`).
- **Authoring Rules (mandatory for new features and bugfixes)**:
  - Log high-signal lifecycle/state transitions, fallback paths, unmapped types/screens, and caught exceptions through `BBSLog` (`info`, `warn`, `error`, `once`, `warnOnce`).
  - Never add raw `System.out.println`, `System.err.println`, or `printStackTrace()` calls; replace them with `BBSLog` when touching surrounding code.
  - Per-frame or per-tick paths (`render3D`, `onWorldRender*`, `GuiRecorder.capture`, `GuiActionRenderer.render`, `PovCameraMode.apply`, `MinecraftSoundCapture.captureFrame`, etc.) MUST gate logs behind `BBSLog.once` / `BBSLog.warnOnce` or a cached state-change edge so `latest.log` never spams.
  - Keep logs privacy-safe: `BBSLog` automatically redacts `user.home` to `~`, escapes `\r/\n/\t`, and caps values at 256 chars; never log tokens, credentials, private paths, or full user transcripts.
- **AI Bug/Crash Triage Checklist** (for `latest.log` or `config/bbs/diag-latest.log`):
  1. Check environment first: `grep -F "[BBS:ENV][STARTUP]" latest.log` for mod version, MC version, Java, OS, `iris`, `sodium`, `gpu`, `glVendor`, and framebuffer size.
  2. Filter the affected subsystem tag:
     - `[BBS:ACTION]` — block place/interact, sign NBT sync, DamageControl restore, record/play lifecycle
     - `[BBS:POV]` — POV recording start/stop/merge, GUI screen open/close/unmapped, sign wood fallback
     - `[BBS:DESTRUCTION]` / `[BBS:EXPLOSION]` — Jolt bake load/save/corrupt, `RENDER_PATH`/`TIER_A_PATH`/`TIER_C_PATH`, `SKY_CLAMP`, VAO vs CPU fallback, recovery failures, caps
     - `[BBS:LEZYLIGHT]` — `RENDER_MODE` (Iris active, pack name, fallback), `PACK_PATCH`, shadow atlas/mask failures
     - `[BBS:SCREEN_SHADER]` / `[BBS:VFX_SHADER]` — shader compile/link/null, DeepGlow init, FBO incomplete
     - `[BBS:AUDIO]` / `[BBS:UI]` — picker refresh/import/delete, sound load/mix/capture errors, file dialog fallback/busy, UI input crashes
     - `[BBS:PHYSICS]` — Jolt native load, scene create/fail, bake status, disabled/full cache skips
     - `[BBS:LIPSYNC]` — Whisper install failures, job result counts/lang, job errors
     - `[BBS:MCP]` — server start/stop/fail, dispatch timeouts, tool/parse errors, vision fallback
  3. Narrow failures quickly: `grep -E "\[BBS:.*\] .*(err=|FAIL|FALLBACK|SKIP|UNMAPPED|CORRUPT|TIMEOUT)" latest.log`.
  4. Never guess a rendering/shader/physics root cause before verifying `iris`, `sodium`, `gpu`, and the matching `[BBS:*]` fallback/path edge in the log.

## Contribution & Privacy Rules
1. **Session Branch & PR Workflow**: Every work session that modifies repository files must create a new dedicated branch from the target Minecraft version branch being worked on (for example, branch from and PR into `1.20.1` when working on 1.20.1), defaulting to `master` (1.21.1) when no version is specified. Never push directly to protected `master` or legacy version branches (`1.12.2`, `1.20.1`, `1.20.4`, `1.21.11`); merge changes via Pull Request once checks pass, and delete any unused merged feature branches afterward (local and remote), never deleting `master` or Minecraft version branches.
2. **Commit Cadence**: Create clean, focused commits after completing a task.
3. **Clarification**: Ask clarifying questions before modifying code when requirements or scope are ambiguous.
4. **No Private Information in Git**: Never commit files or code containing private or sensitive information (credentials, API keys, tokens, passwords, emails, local home/filesystem paths, personal workflow notes, or `private.md`).
5. **Clean Repository Hygiene**: Never commit local scratchpads, temporary logs, databases, or generated AI artifacts (`progress.db`, `libs/`, `Plan/`, `.superpowers/`). `AGENTS.md` (containing only public repository guidelines) is the only committed agent instruction file.
6. **MCP Server Sync After Safe Refactor**: Whenever the user requests a `safe refactor` (or `/safe-refactor`), after completing and verifying the refactor, audit `mchorse.bbs_mod.mcp.tools.*` and update the BBS MCP server tools so AI agents gain/retain full control over any newly refactored, consolidated, or added features.
7. **Always Consult `CONTRIBUTING.md`**: Always read `CONTRIBUTING.md` at the repository root before writing code, refactoring, or opening a pull request, and enforce all of its code style rules (including immediately translating any non-English code comments to English), PR checklist, screenshot/usage instructions, and Gradle rules strictly.
