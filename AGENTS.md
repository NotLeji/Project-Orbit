# Repository Guidelines

## Project Overview
BBS FS mod (`bbs`) is an in-engine cinematic animation and video production mod for Minecraft 1.21.1 using Fabric Loader and Yarn mappings. It provides keyframe timelines, camera tracks, actor replays, model editing (Cubic/BOBJ/OBJ/VOX), Jolt-powered physics simulation, custom particles, and an extensible addon API.

## Architecture & Data Flow
- **Split Environment (`src/main` vs `src/client`)**:
  - `src/main`: Common & server logic (`BBSMod`, actions, blocks, films, forms, models, network serialization, physics core/state).
  - `src/client`: Client UI framework, timeline/dope sheet editors, camera controllers, OpenGL shaders, physics scene simulation (`Jolt` via `jolt-jni`), collision markup, and Iris/Sodium integration.
  - `src/addonApiChecks`: Headless Fabric pre-launch verification suite asserting `mchorse.bbs_mod.api` contracts (`AddonApiCheck`) without opening a game window.
  - `api/`: Canonical public API bytecode snapshot (`api/bbs-api.txt`) enforced by Gradle `apiCheck`.
- **Film & Replays (`film/`, `ui/film/`)**: `FilmManager` serializes timeline data; `BaseFilmController` and `WorldFilmController` drive animation ticks and replay keyframes (`ReplayKeyframes`, `ReplayItemUse`). `Recorder` captures actor replay actions.
- **Camera System (`camera/`, `camera/clips/`)**: `CameraController` evaluates overwrite clips (`IdleClip`, `PathClip`, `DollyClip`, `KeyframeClip`), modifier clips (`AngleClip`, `LookClip`, `OrbitClip`, `ShakeClip`, `TrackerClip`, `DollyZoomClip`, etc.), and media clips (`AudioClip`, `SubtitleClip`).
- **Forms & Models (`forms/`, `cubic/`, `bobj/`)**: Polymorphic visual components (`ModelForm`, `BlockForm`, `ItemForm`, `StructureForm`, `BillboardForm`, `ParticleForm`, etc.) plus unified `IModel` / `RigBone` abstractions over Cubic `Model` and `BOBJModel` skeletons.
- **Physics Subsystem (`physics/`, `physics/client/`)**:
  - Common state & Jolt wrapper in `physics/engine/` (`JoltEngine`, `PhysicsWorld`, `PhysicsCache`, `BodyDrive`, `KinematicDrive`, `SwingWindow`) and form state/modifiers (`FormBody`, `FormCollision`, `FormRagdoll`, `FormChain`, `ClothForm`, `BalloonForm`, `DestructionState`).
  - Client scene orchestration (`FilmScene`, `FilmScenes`, `SceneBuilder`, `SceneMath`), rigs (`BodyRig`, `BoneRig`, `RagdollRig`, `BoneChainRig`, `ChainRig`, `ClothRig`, `BalloonRig`, `StructureRig`), collision measurement (`CollisionShapes`, `FormBounds`), pose substitution (`RagdollPoseApplier`), and film baking (`PhysicsBake`).
- **Network Pipeline (`network/`)**: `PacketCrusher` fragments large payloads (30,000-byte chunks) over `bbs:bbs` and `bbs:bbs_large` using BBS binary serialization (`BaseType`, `MapType`, `ListType`).
- **Render & Shader Interop**: Client mixins (`bbs.client.mixins.json`) interface with Iris and Sodium rendering pipelines.

## Key Directories
- `src/main/java/mchorse/bbs_mod/`: Core entry point (`BBSMod`), `actions/`, `api/`, `audio/`, `blocks/`, `bobj/`, `camera/`, `cubic/`, `data/`, `entity/`, `film/`, `forms/`, `items/`, `l10n/`, `math/`, `mixin/`, `morphing/`, `network/`, `obj/`, `physics/`, `resources/`, `settings/`, `ui/`, `utils/`, `vox/`.
- `src/client/java/mchorse/bbs_mod/`: Client entry point (`BBSModClient`), `api/`, `audio/`, `camera/`, `client/`, `cubic/`, `film/`, `fonts/`, `forms/`, `graphics/`, `importers/`, `l10n/`, `mixin/`, `network/`, `particles/`, `physics/`, `selectors/`, `settings/`, `ui/`, `utils/`, `video/`.
- `src/addonApiChecks/`: Fabric pre-launch API contract test suite.
- `src/test/java/mchorse/bbs_mod/`: Headless verification `main` suites (`camera/`, `client/`, `cubic/`, `data/`, `editor/`, `film/`, `forms/`, `importers/`, `physics/`, `utils/`, `video/`).
- `api/`: Canonical API dump (`bbs-api.txt`).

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
```

## Code Conventions & Common Patterns
Strict adherence to `CONTRIBUTING.md` is mandatory:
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
- **Comments**: English only; in-body comments use `/* ... */` (never `//`); Javadoc `/** ... */` placed immediately above classes/methods before annotations.
- **Build Configurations**: Never alter Gradle configuration files (`build.gradle`, `gradle.properties`, `gradlew*`, `gradle/`) unless explicitly requested.

## Important Files
- `src/main/resources/fabric.mod.json`: Mod metadata, entrypoints (`BBSMod`, `BBSModClient`), and Fabric Loader dependencies.
- `src/main/resources/bbs.mixins.json`: Common Mixin config.
- `src/client/resources/bbs.client.mixins.json`: Client Mixin config.
- `src/main/resources/bbs.accesswidener`: Access widener for Minecraft internals.
- `build.gradle` & `gradle.properties`: Split Loom source sets, Jolt native dependencies (`jolt-jni` 6.0.0 / Linux ARM64 6.0.2), `apiCheck`, and headless test tasks.
- `api/bbs-api.txt`: Public API bytecode snapshot.
- `src/addonApiChecks/java/mchorse/bbs_mod/api/AddonApiCheck.java`: Pre-launch contract entrypoint.

## Runtime/Tooling Preferences
- **Java**: Java 21 (`options.release = 21`).
- **Gradle**: 9.2.0 (`./gradlew`).
- **Fabric Loom**: `1.15-SNAPSHOT`.
- **Minecraft**: `1.21.1` (Yarn `1.21.1+build.3`, Fabric Loader `0.16.14`, Fabric API `0.116.12+1.21.1`).

## Testing & QA
- **Standalone Check Mains**: `src/test` does not use JUnit (`test.failOnNoDiscoveredTests = false`); verification suites run via dedicated `JavaExec` Gradle tasks listed under `./gradlew check`.
- **Full Runtime Verification**: Avoid interactive `./gradlew runClient` in automated loops; use `mc-runtime-test` (`https://github.com/headlesshq/mc-runtime-test`) for headless full client/server integration testing.

## Contribution & Privacy Rules
1. **Commit Cadence**: Create clean, focused commits after completing a task.
2. **Clarification**: Ask clarifying questions before modifying code when requirements or scope are ambiguous.
3. **No Private Information in Git**: Never commit files or code containing private or sensitive information (credentials, API keys, tokens, passwords, emails, local home/filesystem paths, personal workflow notes, or `private.md`).
4. **Clean Repository Hygiene**: Never commit local scratchpads, temporary logs, databases, or generated AI artifacts (`progress.db`, `libs/`, `Plan/`, `.superpowers/`). `AGENTS.md` (containing only public repository guidelines) is the only committed agent instruction file.
