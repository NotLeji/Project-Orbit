# Repository Guidelines

## Project Overview
BBS FS mod (`bbs`) is an in-engine cinematic animation and video production mod for Minecraft 1.21.1 using Fabric Loader. It equips creators with keyframe timelines, camera tracks, replays, model editing (Cubic/OBJ/VOX), custom particles, actor entities, and an extensible addon API.

## Architecture & Data Flow
- **Split Environment (`src/main` vs `src/client`)**:
  - `src/main`: Common & server logic (films, actions, blocks, forms, network serialization, fake player handling).
  - `src/client`: Client UI framework, keyframe graph/dope sheet editors, camera controllers, shaders, and Iris/Sodium compatibility hooks.
  - `src/addonApiChecks`: Headless Fabric pre-launch verification suite asserting public contracts without opening a game window.
  - `api/`: Canonical public API bytecode snapshot (`api/bbs-api.txt`) verified during builds.
- **Film & Replays (`film/`, `ui/film/`)**: `FilmManager` serializes timeline data; `BaseFilmController` and `WorldFilmController` drive animation ticks and replay keyframes (`ReplayKeyframes`, `ReplayItemUse`). `Recorder` captures actor replay actions.
- **Camera System (`camera/`, `camera/clips/`)**: `CameraController` applies camera clip hierarchies: overwrite clips (`IdleClip`, `PathClip`, `DollyClip`, `KeyframeClip`), modifier clips (`AngleClip`, `LookClip`, `OrbitClip`, `ShakeClip`, `TrackerClip`, `DollyZoomClip`, etc.), and media clips (`AudioClip`, `SubtitleClip`).
- **Forms Hierarchy (`forms/`, `forms/renderers/`)**: Polymorphic visual components (`BillboardForm`, `ModelForm`, `BlockForm`, `ParticleForm`, `StructureForm`, `VideoForm`, etc.) orchestrated by `FormArchitect` and rendered through custom vertex consumers (`TransformingVertexConsumer`, `RecolorVertexConsumer`).
- **Network Pipeline (`network/`)**: `PacketCrusher` handles large payload fragmentation (30,000-byte chunks) over Fabric network channels (`bbs:bbs` and `bbs:bbs_large`) using BBS binary serialization (`BaseType`, `MapType`, `ListType`).
- **Render & Shader Interop**: Client mixins interface with Iris (`CustomUniformsAccessor`, `ShadowMatricesMixin`) and Sodium (`SodiumBufferBuilderAccessor`).

## Key Directories
- `src/main/java/mchorse/bbs_mod/`: Core mod entry point (`BBSMod`), settings, commands.
- `src/main/java/mchorse/bbs_mod/actions/`: Actor replay actions and fake player network execution.
- `src/main/java/mchorse/bbs_mod/camera/`: Camera clips, modifiers, and interpolation logic.
- `src/main/java/mchorse/bbs_mod/cubic/`: Blockbench Cubic model loader, animation, and arm poses.
- `src/main/java/mchorse/bbs_mod/data/`: BBS binary serialization and data storage utils.
- `src/main/java/mchorse/bbs_mod/film/`: Film structures, keyframe channels, and recording engine.
- `src/main/java/mchorse/bbs_mod/forms/`: Form entities and render definitions.
- `src/main/java/mchorse/bbs_mod/network/`: Packet fragmentation and client-server synchronization.
- `src/client/java/mchorse/bbs_mod/client/`: Client entry point (`BBSModClient`), render dispatchers, and tick handlers.
- `src/client/java/mchorse/bbs_mod/ui/`: Custom immediate/retained hybrid UI widgets, timeline editors, and gizmos.
- `src/client/java/mchorse/bbs_mod/graphics/`: Raw OpenGL buffers, line renderers, and framebuffer management.
- `src/addonApiChecks/`: Fabric pre-launch API contract assertion suite.
- `src/test/java/mchorse/bbs_mod/`: Lightweight headless verification harnesses.
- `api/`: Canonical API dump (`bbs-api.txt`).

## Development Commands
```bash
./gradlew build                   # Compile all source sets, package jars, and run apiCheck
./gradlew check                   # Run full verification (migrationTest, anchorInterpolationTest, lookTrackTest, previewSnapTest, perfTest, editorToolsTest, addonApiCheck)
./gradlew runClient               # Launch Fabric development client (Loom)
./gradlew runServer               # Launch Fabric dedicated server (Loom)
./gradlew apiCheck                # Verify public mchorse.bbs_mod.api against api/bbs-api.txt
./gradlew apiDump                 # Regenerate api/bbs-api.txt when public API changes intentionally
./gradlew migrationTest           # Run headless 2.5 save format migration checks
./gradlew anchorInterpolationTest # Run headless keyframe and anchor interpolation test
./gradlew addonApiCheck           # Run headless Fabric pre-launch entry point contract tests
./gradlew lookTrackTest           # Run headless look-channel and look-at baking checks
./gradlew previewSnapTest         # Run headless F6 camera snap lifecycle checks
./gradlew perfTest                # Run headless LOD and replay evaluation budget checks
./gradlew editorToolsTest         # Run headless editor tool checks
```

## Code Conventions & Common Patterns
Strict adherence to `CONTRIBUTING.md` is mandatory:
- **Braces**: Allman style (`{` must always be on a new line).
- **Instance Qualifiers**: Mandatory `this.` on all instance field accesses and method calls.
- **Class Organization**:
  1. Fields: constants, static, instance
  2. Static initializer block (`static {}`)
  3. Static methods
  4. Instance constructors
  5. Instance methods
  6. Nested classes, interfaces, enums, records
- **Formatting**:
  - Two blank lines between method definitions, constructors, and variable definition blocks.
  - One blank line separating consecutive `if` statements.
  - Methods strictly under 150 LOC.
- **Types**:
  - No `var`.
  - Diamond operator everywhere possible (`new ArrayList<>()`).
  - Capitalized literal suffixes: float `1F`, double `2D`, long `3L` (no trailing period if integer value).
  - No fully-qualified class names in code bodies unless resolving naming collisions.
- **Comments**:
  - English only.
  - In-body comments must use block format `/* ... */` (never `//`).
  - Javadoc `/** ... */` placed immediately above the method/class, before any annotations.
- **Build Configurations**: Never alter Gradle configurations (`build.gradle`, `gradle.properties`, `gradlew*`, `gradle/`).

## Important Files
- `src/main/resources/fabric.mod.json`: Mod metadata and common/client entrypoints (`BBSMod`, `BBSModClient`).
- `src/main/resources/bbs.mixins.json`: Common Mixin definitions.
- `src/client/resources/bbs.client.mixins.json`: Client Mixin definitions.
- `src/main/resources/bbs.accesswidener`: Access widener for Minecraft internals (framebuffers, item predicates).
- `build.gradle`: Build script with split Loom source sets, `apiCheck`, and custom verification tasks.
- `api/bbs-api.txt`: Public API bytecode snapshot enforced by Gradle.
- `src/addonApiChecks/java/mchorse/bbs_mod/api/AddonApiCheck.java`: Headless Fabric contract test entrypoint.

## Runtime/Tooling Preferences
- **Java**: Java 21 (`sourceCompatibility = targetCompatibility = 21`, `release = 21`).
- **Gradle**: 9.2.0 (via `gradlew`).
- **Fabric Loom**: `1.15-SNAPSHOT` (1.15.5 in use).
- **Minecraft**: `1.21.1` (Yarn mappings `1.21.1+build.3`).
- **Fabric Loader**: `0.16.14` (minimum `>=0.15.0`).
- **Fabric API**: `0.116.12+1.21.1`.

## Testing & QA
- **No Standard JUnit**: Gradle test task disables discovery failure (`failOnNoDiscoveredTests = false`). Tests are standalone `main` methods in `src/test` using explicit assertion checks (`check()` throwing `AssertionError`).
- **Gradletest**: For code verification, run `./gradlew check` (or target a specific headless suite: `migrationTest`, `anchorInterpolationTest`, `lookTrackTest`, `previewSnapTest`, `perfTest`, `editorToolsTest`).
- **Full Test Runtime via mc-runtime-test**: For full runtime testing, do **not** run `runClient` interactively. Use `mc-runtime-test` from [https://github.com/headlesshq/mc-runtime-test](https://github.com/headlesshq/mc-runtime-test) to execute headless client/server integration validation in containerized or headless display environments.

---

## Mandatory Project Rules

1. **Language Requirement**: Regardless of whether the user speaks Indonesian or English, always answer with English.
2. **Commit Cadence**: Do a git commit after solving 1 task.
3. **Decision Model**: Use MCP Jev for decision modeling (`jev_classify`, `jev_check`, `jev_score`, `jev_rank`, `jev_ask`).
4. **Clarification**: If user prompt is ambiguous or overly complex, provide specific clarifying questions.
5. **Sudo Policy**: If sudo access is needed, do not write a script and ask the user to execute it; instead, ask the user directly for the sudo password. Never store or memorize passwords in memory or OMP training data.
6. **Testing Policy**: Use `gradletest` (e.g., `./gradlew check`) to test code. For full testing, do not use `runClient`; use `mc-runtime-test` from `https://github.com/headlesshq/mc-runtime-test` (see Testing & QA section).
7. **No Chinese Language Output**: NEVER respond using Chinese or any language other than English and Indonesian. Keep responses in English as the user is more familiar with English than Chinese.
8. **Looping / User Frustration**: If a bug persists, enters a loop, or the user shows frustration, ask the user directly for diagnosis and clarification.
9. **Codebase Memory MCP**: Codebase-memory-mcp server is mandatory. If the MCP server is not present in the harness, ask the user to install it.
10. **Clean AI Commit Policy**: Never commit files associated with AI development, vibe coding, or agent scratchpads (e.g., `progress.db`, `libs/`, local tool dumps, agent databases, etc.) so the GitHub repository remains slim and clean. `AGENTS.md` is the only permitted AI guideline document to commit.
11. **Use Important skill**: before you start the task every early session or after compacted or handoff, you must use "get-fable" skill except you are Claude Fable or Opus model. and for every AI model you must "use using-superpowers" skill
12. **Environment & Harness Discovery**: At the beginning of each session, after compaction, or upon handoff, first explore and understand the active working environment and harness capabilities (e.g., discover available tools, features, and platform setup such as Kybern's computer use/notes, or Orca's orchestration features).