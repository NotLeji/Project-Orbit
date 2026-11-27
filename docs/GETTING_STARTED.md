# Getting Started for Contributors

> **Language:** [English](GETTING_STARTED.md) | [Bahasa Indonesia](GETTING_STARTED.id.md)

This guide helps new contributors set up their local environment, understand how the BBS Orbit codebase is organized, make safe changes, and verify them before committing.

---

## 1. Prerequisites

- **Java 21** (required; `build.gradle` compiles with `options.release = 21`).
- **Git**.
- **Gradle Wrapper (`./gradlew`)** — included in the repository (Gradle `9.4.0`, Fabric Loom `1.16-SNAPSHOT`). Do not install a separate Gradle version or edit `gradle/` / `build.gradle` unless explicitly asked.
- **FFmpeg** *(optional)* — needed in `PATH` if you test video export or audio decoding at runtime (`videoEncoderTest` uses a mockable probe and runs headless without FFmpeg).

---

## 2. First-Time Setup & Daily Commands

```bash
# 1. Compile main (common/server), client, and test source sets
./gradlew classes clientClasses testClasses

# 2. Run all wired headless verification suites + Fabric pre-launch addonApiCheck
./gradlew check

# 3. Verify public addon API bytecode signatures against api/bbs-api.txt
./gradlew apiCheck

# 4. Full build (compiles, packages jars, runs apiCheck + check)
./gradlew build

# 5. Launch dev client or dedicated server
./gradlew runClient
./gradlew runServer
```

### Running Additional Headless Test Suites
`src/test/java/mchorse/bbs_mod/` uses standalone `public static void main` runners rather than JUnit (`test.failOnNoDiscoveredTests = false`). In addition to the 14 suites wired into `./gradlew check`, there are unwired standalone suites covering POV, Dual Preview, LezyLight, MCP tools, CEM, and screen/shake clips (for example `mchorse.bbs_mod.pov.PovTest`, `mchorse.bbs_mod.lezylight.LezyLightTest`, `mchorse.bbs_mod.mcp.McpToolRegistrationTest`, `mchorse.bbs_mod.editor.DualPreviewTest`, `mchorse.bbs_mod.physics.client.scene.PovHandPhysicsTest`).

You can run any of them after `./gradlew testClasses clientClasses` using `java -cp` with the compiled `main` + `client` + `test` runtime classpaths or a temporary Gradle `--init-script`.

---

## 3. Repository Layout & Split Environment

BBS Orbit uses Fabric Loom's `splitEnvironmentSourceSets()`. **Never mix server/common and client dependencies:**

| Directory | Environment | Rules & Contents |
|-----------|-------------|------------------|
| `src/main/java/mchorse/bbs_mod/` | Common & Dedicated Server | `BBSMod`, `actions/`, `api/`, `bobj/`, `camera/`, `cubic/`, `data/`, `entity/`, `film/`, `forms/`, `lezylight/`, `mcp/`, `network/`, `physics/`, `pov/`, `settings/`, `utils/`. **Must never import `net.minecraft.client.*`, LWJGL/OpenGL, or `src/client` classes.** |
| `src/client/java/mchorse/bbs_mod/` | Client Only | `BBSModClient`, `BBSRendering`, `BBSShaders`, `ui/`, `film/lod/`, `film/perf/`, `forms/renderers/`, `lezylight/`, `physics/`, `pov/`, `mcp/`, `utils/sodium/`, `utils/iris/`, `video/`. |
| `src/main/resources/` | Shared Resources | `fabric.mod.json`, `bbs.mixins.json` (15 common mixins), `bbs.accesswidener`, GLSL shaders (`assets/bbs/shaders/`). |
| `src/client/resources/` | Client Resources | `bbs.client.mixins.json` (87 client mixins), localization strings (`assets/bbs/assets/strings/*.json`). |
| `src/addonApiChecks/` | Fabric Pre-Launch | `AddonApiCheck` (`bbs_api_check`) verifies public `mchorse.bbs_mod.api` contracts headless before a window opens. |
| `src/test/java/mchorse/bbs_mod/` | Verification | Standalone headless test mains across all subsystems. |
| `api/bbs-api.txt` | Public API Snapshot | `javap -protected` dump of `mchorse.bbs_mod.api`. Enforced by `./gradlew apiCheck`. |

---

## 4. Where Everything Lives (Subsystem Map)

- **Films, Timeline, LOD & Dual Preview:**
  - Data & serialization: `src/main/java/mchorse/bbs_mod/film/` (`Film`, `Replay`, `FilmManager`, `ReplayKeyframes`).
  - Playback, LOD & perf budget: `src/client/java/mchorse/bbs_mod/film/` (`BaseFilmController`, `WorldFilmController`, `LodEngine`, `PerfPolicy`).
  - Editor UI & dual preview: `src/client/java/mchorse/bbs_mod/ui/film/` (`UIFilmPanel`, `UIClips`, `DualPreviewLayout`, `PreviewPaneState`, `UIReplaysEditor`, `UIReplayList`).
- **Camera & Screen Post-Processing:**
  - Clips & math: `src/main/java/mchorse/bbs_mod/camera/clips/` (`IdleClip`, `PathClip`, `DollyClip`, `KeyframeClip`, `ProceduralShakeClip`, `screen/*`).
  - Client renderers: `src/client/java/mchorse/bbs_mod/graphics/screen/ColorGradeRenderer.java`, `src/client/java/mchorse/bbs_mod/ui/film/UICircleGizmo.java`.
- **Forms, Models & Animations:**
  - Definitions & properties: `src/main/java/mchorse/bbs_mod/forms/forms/`, `cubic/`, `bobj/`, `obj/`, `vox/`.
  - Renderers & VAOs: `src/client/java/mchorse/bbs_mod/forms/renderers/`, `cubic/render/`.
- **POV (First-Person Recording & Playback):**
  - Data & clips: `src/main/java/mchorse/bbs_mod/pov/` (`PovClip`, `PovCameraClips`, `RecordedPovActions`, `RecordedHandData`, `RecordedHudData`).
  - Client playback & capture: `src/client/java/mchorse/bbs_mod/pov/` (`PovCameraMode`, `PovHandRenderer`, `PovHudRenderer`, `PovOverlayRenderer`, `GuiActionRenderer`, `PovRecordingSession`, `GuiRecorder`, `ChatRecorder`).
- **Jolt Physics (`jolt-jni`):**
  - Core & form data: `src/main/java/mchorse/bbs_mod/physics/` (`JoltEngine`, `PhysicsWorld`, `PhysicsCache`, `BBSPhysicsSettings`, `FormBody`, `FormRagdoll`, `FormChain`, `ClothForm`, `BalloonForm`).
  - Client scene & rigs: `src/client/java/mchorse/bbs_mod/physics/` (`FilmScene`, `FilmScenes`, `BodyRig`, `RagdollRig`, `PovHandRig`, `PhysicsBake`).
- **LezyLight & Sodium/Iris Interop:**
  - Light model & registry: `src/main/java/mchorse/bbs_mod/lezylight/` (`Light`, `LightRegistry`, `LezyLightAPI`).
  - Client pipeline: `src/client/java/mchorse/bbs_mod/lezylight/` (`LezyLightRenderer`, `ShadowAtlas`, `ShadowMapper`, `LightCompositor`, `VolumetricPass`, `DustPass`, `FlarePass`, `PackPatcher`, `PackLightUploader`, `ClusterGridUploader`).
  - Sodium `0.8.13` & Iris `1.8.14-beta.1` gates: `SodiumUtils` / `SodiumHooks` / `RecolorVertexSodiumConsumer` and `IrisCompat` / `IrisHooks` / `IrisUtils` / `mixin/client/iris/*`.
- **Embedded MCP Server (93 tools):**
  - Transport & dispatch: `src/main/java/mchorse/bbs_mod/mcp/` (`McpManager`, `McpServer`, `McpProtocol`, `McpDispatcher`, `McpToolRegistry`).
  - Tool modules: `src/main/.../mcp/tools/` and `src/client/.../mcp/tools/`.

---

## 5. Common Contributor Tasks

### Adding a Setting or Clip Default
- Global mod settings live in `BBSSettings` (`src/main`) and `BBSPhysicsSettings`.
- Default camera-clip values live in `ClipsPanelSettings` (`src/main/java/mchorse/bbs_mod/settings/ClipsPanelSettings.java`), auto-populated from registered camera clip templates and exposed under `clips_panel`.

### Adding or Modifying a Form / Camera Clip
1. Register common data classes in `BBSMod.java` (`registerBuiltInForms()` / `registerClipFactories()`).
2. Register client renderers, UI forms, and clip panels in `BBSModClient.java`.
3. Add localization keys in `src/client/resources/assets/bbs/assets/strings/en_us.json`.
4. Ensure any `Replay` or `Form` data serialization survives `toData()` / `fromData()` round-trips.

### Touching `mchorse.bbs_mod.api`
- Everything under `mchorse.bbs_mod.api` is a public contract for addons (see [ADDONS.md](../ADDONS.md)).
- Never break binary compatibility unintentionally. If an intentional public API signature changes, run `./gradlew apiDump` to regenerate `api/bbs-api.txt`, update `src/addonApiChecks/`, and commit `api/bbs-api.txt` alongside your change.

### Working with Sodium (`0.8.13`) & Iris (`1.8.14-beta.1`)
- Both are `modCompileOnly` in `build.gradle` so dev `runClient` does not crash on Yarn remapping conflicts against intermediary production jars.
- **Classloading safety:** Always gate Sodium or Iris references behind `FabricLoader.getInstance().isModLoaded("sodium")` / `isModLoaded("iris")` (via `SodiumUtils`/`SodiumHooks` or `IrisCompat`/`IrisHooks`) so BBS still works cleanly without either mod installed.
- **Mixin descriptors:** Mixins targeting Iris/Sodium classes with `remap = false` must match the exact intermediary/obfuscated parameter descriptors in the target jar.

---

## 6. Before Opening a PR / Pushing

1. **Follow [CONTRIBUTING.md](../CONTRIBUTING.md) strictly:** Allman braces (`{` on a new line), `this.` on every instance field/method access, 2 blank lines between methods/blocks, 1 blank line between consecutive `if`s, methods under 150 LOC, no `var`, `/* ... */` comments only (English).
2. Run `./gradlew build` (runs compilation, packaging, `apiCheck`, `addonApiCheck`, and all 14 wired test suites).
3. Run relevant unwired standalone suites in `src/test/java/` if you touched POV, LezyLight, MCP, Dual Preview, CEM, or Screen/Shake clips.
4. Keep git clean: never commit `run/`, `build/`, `logs/`, `*.log`, `libjoltjni.so`, IDE metadata, or local notes.
