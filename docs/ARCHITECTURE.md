# BBS Orbit - System Architecture Design Document

**Project:** BBS Orbit (`bbs`, repository `Project-Orbit`)
**Version:** `2.7-1.21.1` (Minecraft `1.21.1`, Fabric Loader `>=0.16.14` / dev `0.18.4`, Java `21`)
**License:** MIT
**Status:** Current As-Built Architecture (`dev-1.21.1`)

---

## 1. Executive Summary

BBS Orbit (`bbs`) is an in-engine cinematic animation, scene staging, physics simulation, dynamic lighting, and video production mod for Minecraft `1.21.1` built on Fabric Loader and Yarn mappings (`1.21.1+build.3`).

**Key Architectural Decisions:**
1. **Split-Environment Isolation:** Gradle Loom `splitEnvironmentSourceSets()` separates common/server simulation, serialization, and protocol logic (`src/main`) from OpenGL rendering, UI panels, Jolt client scenes, and shader integration (`src/client`).
2. **Contract-Checked Addon API:** Public extension contracts reside exclusively in `mchorse.bbs_mod.api` and its referenced types, enforced at build time against `api/bbs-api.txt` via `./gradlew apiCheck` and pre-launch via `src/addonApiChecks`.
3. **Dual-Path Lighting & Render Pipeline:** `BBSRendering` manages custom offscreen framebuffers, dual-camera preview alternation, and FFmpeg video capture, while `LezyLightRenderer` supports both standalone deferred/volumetric passes and runtime Iris (`1.8.14-beta.1`) / Sodium (`0.8.13`) shaderpack patching.
4. **Native Physics & World-Space POV:** Common physics bindings (`JoltEngine` via `jolt-jni` `6.0.0` / Linux ARM64 `6.0.2`) pair with client-side scene rigs (`FilmScenes`), while the POV subsystem records and replays world-space hands, camera motion, HUD overlays, and GUI interactions.
5. **Embedded Localhost MCP Server:** `McpManager` hosts an authenticated HTTP/SSE JSON-RPC 2.0 server (`McpServer`) exposing 93 tools across common/server and client registries via a bounded `5000ms` main-thread dispatcher (`McpDispatcher`).

---

## 2. System Context

### 2.1 Ecosystem & External Boundaries

```mermaid
flowchart TB
    Director["Director / Animator\nIn-game UI & Keybinds"]
    Player["Multiplayer Player / Admin\nCommands & Morphing"]
    AddonDev["Addon Developer\nFabric Entrypoints"]
    AIAgent["AI Agent / IDE Client\nMCP JSON-RPC 2.0"]

    subgraph BBS["BBS Orbit (Fabric 1.21.1)"]
        Core["Common & Client Runtime\nmchorse.bbs_mod"]
    end

    MC["Minecraft 1.21.1 + Fabric API\nWorld, Entities, RenderLoop"]
    IrisSodium["Iris 1.8.14-beta.1 & Sodium 0.8.13\nOptional Shader Pipeline"]
    Jolt["Jolt Physics Native (jolt-jni)\nRigid Bodies, Ragdolls, Cloth"]
    FFmpeg["Host FFmpeg Binary\nVideo Export & Audio Probe"]
    Storage["Local Filesystem\nconfig/bbs/ & world/bbs/films/"]
    RemoteAssets["HTTP/HTTPS & Mojang Skins\nURLSourcePack & PlayerSkinSourcePack"]

    Director -->|"Dashboard, Timeline, Gizmos"| Core
    Player -->|"Morphing, Actions, /bbs"| Core
    AddonDev -->|"bbs-addon / bbs-client-addon"| Core
    AIAgent -->|"HTTP POST /mcp or /sse"| Core

    Core -->|"87 Client + 14 Common Mixins"| MC
    Core -->|"GLSL Patching & SSBOs"| IrisSodium
    Core -->|"JNI Simulation Steps"| Jolt
    Core -->|"Frame & Audio Pipe"| FFmpeg
    Core -->|"Read/Write Settings, Assets, Films"| Storage
    Core -->|"Cached Fetch"| RemoteAssets

    classDef actor fill:#FFE66D,stroke:#B7791F,stroke-width:2px,color:#000000
    classDef system fill:#4ECDC4,stroke:#0B7285,stroke-width:2px,color:#000000
    classDef external fill:#A8DADC,stroke:#1864AB,stroke-width:2px,color:#000000

    class Director,Player,AddonDev,AIAgent actor
    class Core system
    class MC,IrisSodium,Jolt,FFmpeg,Storage,RemoteAssets external
```

### 2.2 Stakeholders

| Stakeholder | Role | Primary Architectural Concern |
|-------------|------|-------------------------------|
| Film Directors / Animators | Primary users | Timeline responsiveness, dual preview, camera/POV accuracy, video export fidelity |
| Server Operators / Actors | Multiplayer participants | Bounded packet chunking, permission enforcement, entity/actor sync |
| Addon Developers | Extension authors | Stable `mchorse.bbs_mod.api` contracts, deterministic event ordering, `apiCheck` |
| AI Coding / Director Agents | Automated tooling | Safe thread marshaling (`McpDispatcher`), deterministic scene/film mutation tools |

---

## 3. High-Level Split-Environment Architecture

### 3.1 Source Sets & Dependency Boundaries

Static graph analysis of the repository (`1,644` Java files across `1,791` indexed files) reflects strict environment layering: `client` makes `6,008` calls into `main`, whereas `main` has only `370` outbound edges toward `client` boundaries, keeping dedicated-server execution free of client rendering classes.

```mermaid
flowchart TB
    subgraph Main["src/main (Common & Dedicated Server)"]
        BBSMod["BBSMod\nEntrypoint & Registries"]
        FilmData["FilmManager / Film / Replay\nClips, Keyframes, Migration"]
        FormCore["FormArchitect / Form / IModel\nCubic, BOBJ, OBJ, VOX, Lights"]
        ActionCore["ActionManager / SuperFakePlayer\nServer Actor Playback"]
        PovData["PovClip / RecordedPovActions\nHand & HUD Data"]
        PhysicsCore["JoltEngine / FormBody\nPhysics State & Settings"]
        NetServer["ServerNetwork / PacketCrusher\nbbs:c1..c20 & bbs:s1..s16"]
        McpCommon["McpManager / McpServer\nMcpDispatcher & Common Tools"]
        ApiCore["mchorse.bbs_mod.api\nEventBus & BBSApi"]
    end

    subgraph Client["src/client (Client Runtime & OpenGL)"]
        BBSClient["BBSModClient\nClient Entrypoint & Events"]
        UI["UIDashboard / UIFilmPanel\nDualPreviewLayout & Gizmos"]
        FilmClient["Films / WorldFilmController\nLodEngine & PerfPolicy"]
        CameraClient["CameraController\nPlay, Orbit, CameraWork"]
        PovClient["PovCameraMode / HandPlayback\nGuiActionRenderer & Overlays"]
        RenderClient["BBSRendering / BBSShaders\nVideoRecorder & Framebuffers"]
        LezyClient["LezyLightRenderer\nShadowAtlas, Masks, PackPatcher"]
        PhysicsClient["FilmScenes / SceneBuilder\nBody, Ragdoll, Cloth, Hand Rigs"]
        McpClient["McpHarnessInstaller\nClient & Director MCP Tools"]
    end

    subgraph Verification["src/test & src/addonApiChecks"]
        TestSuites["14 Wired Suites + Unwired Mains\nHeadless Domain Checks"]
        ApiCheckSuite["AddonApiCheck (bbs_api_check)\nFabric Pre-Launch Contract Suite"]
    end

    Client -->|"Reads & Mutates Shared Models"| Main
    TestSuites -->|"Validates"| Main
    TestSuites -->|"Validates"| Client
    ApiCheckSuite -->|"Verifies Public Contracts"| ApiCore

    classDef mainLayer fill:#95E1D3,stroke:#087F5B,stroke-width:2px,color:#000000
    classDef clientLayer fill:#87CEEB,stroke:#1864AB,stroke-width:2px,color:#000000
    classDef verifyLayer fill:#E6E6FA,stroke:#4C51BF,stroke-width:2px,color:#000000

    class BBSMod,FilmData,FormCore,ActionCore,PovData,PhysicsCore,NetServer,McpCommon,ApiCore mainLayer
    class BBSClient,UI,FilmClient,CameraClient,PovClient,RenderClient,LezyClient,PhysicsClient,McpClient clientLayer
    class TestSuites,ApiCheckSuite verifyLayer
```

### 3.2 Asset Resolution Chain

`BBSMod` initializes `AssetProvider` with an ordered pack stack, extended on the client during `CLIENT_STARTED` and `registerRegistriesAndManagers`:

1. `DynamicSourcePack` wrapping `ExternalAssetsSourcePack` (`config/bbs/assets`)
2. `InternalAssetsSourcePack` (mod jar built-in assets)
3. Addon packs via `RegisterSourcePacksEvent`
4. Client runtime packs: `URLSourcePack` (`http` / `https` via `URLRepository` in `url_cache`), `PlayerSkinSourcePack` (`skin_cache`), `MinecraftSourcePack`, and `CemSourcePack` (registered last so user/jar models override resource-pack CEM models).

---

## 4. Subsystem Component Design

### 4.1 Film, Replay, LOD, and Dual Preview Pipeline

```mermaid
flowchart LR
    FilmMgr["FilmManager\nworld/bbs/films"] -->|"Loads / Saves"| FilmObj["Film\nCamera + Replays + Markers"]
    FilmObj -->|"Client Playback"| FilmsMgr["Films Manager\nActive Controllers"]
    FilmsMgr -->|"Drives"| WorldCtrl["WorldFilmController /\nBaseFilmController"]
    WorldCtrl -->|"Evaluates"| ReplayList["Replays & Action Clips"]
    WorldCtrl -->|"Budgets & Culling"| PerfLod["LodEngine & PerfPolicy"]
    WorldCtrl -->|"Camera Output"| CamCtrl["CameraController\nPlayCameraController"]
    UIFilm["UIFilmPanel / UIFilmController"] -->|"Controls"| WorldCtrl
    UIFilm -->|"Split State"| DualLayout["DualPreviewLayout &\nPreviewPaneState"]
    DualLayout -->|"Alternates Slot 0/1"| BBSRender["BBSRendering\nCustom FBO & Secondary Texture"]

    classDef data fill:#FFE66D,stroke:#B7791F,stroke-width:2px,color:#000000
    classDef ctrl fill:#4ECDC4,stroke:#0B7285,stroke-width:2px,color:#000000
    classDef render fill:#87CEEB,stroke:#1864AB,stroke-width:2px,color:#000000

    class FilmMgr,FilmObj,ReplayList data
    class FilmsMgr,WorldCtrl,PerfLod,CamCtrl,UIFilm,DualLayout ctrl
    class BBSRender render
```

- **Sync Boundary:** In `Film`, `this.replays.synced()` marks the replay subtree for C2S/S2C synchronization so the server can drive `ActorEntity` and `SuperFakePlayer` actions, while `camera` clips and `dualPreview*` settings remain client-only.
- **Performance Governors:** `LodEngine` and `PerfPolicy` (registered in `BBSModClient.onInitializeClient`) rank actors and bound replay evaluation cost per frame.

### 4.2 Forms, Models, and Jolt Physics

```mermaid
flowchart TB
    Arch["FormArchitect\n21+ Built-in Forms + Addons"] -->|"Instantiates"| Forms["Form Hierarchy\nModel, Block, Item, Structure,\nLight, Cloth, Balloon, Chain"]
    Forms -->|"Skin & Skeleton"| Models["ModelManager\nIModel / RigBone\nCubic, BOBJ, OBJ, VOX, JEM"]
    Forms -->|"Physics Config"| PhysData["FormBody, FormCollision,\nFormRagdoll, FormChain"]
    FilmEvents["FilmEvents\nCREATED / TICK_AFTER /\nRENDER_AFTER / SHUTDOWN"] -->|"Lifecycle Hooks"| FilmScenes["FilmScenes\nClient Physics Registry"]
    FilmScenes -->|"Builds"| SceneBuild["SceneBuilder &\nCollisionShapes"]
    SceneBuild -->|"Steps World"| JoltWrap["JoltEngine / PhysicsWorld\njolt-jni Native"]
    FilmScenes -->|"Poses Rigs"| Rigs["BodyRig, RagdollRig,\nBoneChainRig, PovHandRig,\nClothRig, BalloonRig"]
    Rigs -->|"Substitutes Poses"| PoseApply["RagdollPoseApplier &\nPhysicsBake"]

    classDef registry fill:#FFE66D,stroke:#B7791F,stroke-width:2px,color:#000000
    classDef model fill:#95E1D3,stroke:#087F5B,stroke-width:2px,color:#000000
    classDef physics fill:#FFB6C1,stroke:#C92A2A,stroke-width:2px,color:#000000

    class Arch,FilmEvents registry
    class Forms,Models,PhysData model
    class FilmScenes,SceneBuild,JoltWrap,Rigs,PoseApply physics
```

- **Native Coverage:** `build.gradle` packages `jolt-jni` `ReleaseSp` natives across `Windows64`, `Linux64`, `Linux_ARM64`, `MacOSX64`, and `MacOSX_ARM64`.
- **Pose Integration:** `FilmScenes` hooks directly into `FilmEvents.CREATED`, `TICK_AFTER`, `RENDER_AFTER`, and `SHUTDOWN`, rebuilding scenes automatically when `requiresRebuild()` detects form, POV clip, or replay physics changes.

### 4.3 POV Subsystem (World-Space Hands, Camera, HUD, and GUI)

```mermaid
flowchart LR
    PovClip["PovClip\nCamera Track"] -->|"Links Target Replay"| ReplayData["Replay\nRecordedPovActions (Lanes 0..20)\nRecordedHandData & HudData"]
    ReplayData -->|"Camera & Input"| PovCam["PovCameraMode &\nPovPlaybackContext /\nPovPlaybackInput"]
    ReplayData -->|"World-Space Rig"| HandPlay["HandPlaybackSession &\nHandSampler / HandBoneUtils"]
    ReplayData -->|"Physics Coupling"| HandPhys["PovHandRig &\npovHandPhysics"]
    ReplayData -->|"Screens & HUD"| GuiHud["GuiActionRenderer &\nPovOverlayRenderer"]
    PovCam -->|"Applies"| CameraOut["CameraShakeApplier &\nPovSmoothSneak"]

    classDef data fill:#FFE66D,stroke:#B7791F,stroke-width:2px,color:#000000
    classDef playback fill:#4ECDC4,stroke:#0B7285,stroke-width:2px,color:#000000
    classDef render fill:#87CEEB,stroke:#1864AB,stroke-width:2px,color:#000000

    class PovClip,ReplayData data
    class PovCam,HandPlay,HandPhys playback
    class GuiHud,CameraOut render
```

- **Seeded POV Action Lanes (`RecordedPovActions`):** `LAYER_GUI` (0), `LAYER_MENU` (1), `LAYER_CAMERA_SHAKE` (2), `LAYER_CHAT` (3), `LAYER_STATUS_EFFECTS` (4), `LAYER_SCREEN_EFFECT` (5), `LAYER_PARTICLE_EFFECT` (6), `Toast 1..5` (7..11), and `Boss Bar 1..9` (12..20), supporting range-sliced partial re-recording.
- **3D World-Space Hands:** Recent architecture unifies main camera and playback POV hands in 3D world space synchronized with replay keyframes (`HandPlaybackSession`, `HandSampler`, `HandBoneHierarchy`), replacing legacy screen-space hand paths.

### 4.4 LezyLight Dynamic Lighting & Iris Interop Pipeline

```mermaid
flowchart TD
    Collectors["Light Collectors\nFormLightCollector, FilmLightTracker,\nModelBlockRenderTracker"] -->|"Registers Frame Lights"| LightReg["LightRegistry\nCommon Light State"]
    LightReg -->|"WorldRenderEvents.START"| ShadowStage["ShadowMapper & ShadowAtlas\nTime-Sliced Tiles + OccluderCache"]
    LightReg -->|"Iris Pack Active"| MaskStage["CategoryMask & CharacterMask"]
    ShadowStage -->|"Uploads SSBO / Uniforms"| IrisUpload["PackLightUploader (Binding 5) &\nClusterGridUploader (Binding 8)"]
    MaskStage --> IrisUpload
    PackPatch["PackPatcher\n/lib/lezylight_lights.glsl + .lezypatch"] -->|"Splices Pack Shaders"| IrisMixins["IrisSourceMixin &\nIrisSamplersMixin"]
    LightReg -->|"WorldRenderEvents.LAST"| Effects["GlassDispersion, BounceLight,\nWaterLight, GroupMask"]
    Effects -->|"Deferred / Standalone"| Compositor["LightCompositor &\nVolumetricPass + DustPass"]

    classDef collect fill:#FFE66D,stroke:#B7791F,stroke-width:2px,color:#000000
    classDef iris fill:#95E1D3,stroke:#087F5B,stroke-width:2px,color:#000000
    classDef render fill:#87CEEB,stroke:#1864AB,stroke-width:2px,color:#000000

    class Collectors,LightReg collect
    class IrisUpload,PackPatch,IrisMixins iris
    class ShadowStage,MaskStage,Effects,Compositor render
```

- **Shader Constant Sync:** `LezyLightRenderer.verifyModelConstants()` asserts at startup that `ShadowAtlas` constants (`LEZY_TILE`, `LEZY_NEAR`, etc.) match `assets/bbs/shaders/include/lezylight_model.glsl`.
- **Export Readiness Gate:** `LezyLightAPI.setExportCheck` and `setExportReadyCheck(ShadowMapper::isReadyForExport)` ensure video export waits until time-sliced shadow tiles converge.

---

## 5. Data Architecture

### 5.1 Core Domain Entity Relationships

```mermaid
erDiagram
    FILM ||--|| CLIPS : "camera track"
    FILM ||--|| REPLAYS : "contains"
    FILM ||--o{ FILM_MARKER : "pins to ticks"
    FILM ||--o{ CATEGORY : "organizes folders"
    CLIPS ||--o{ CLIP : "camera / screen / pov clips"
    REPLAYS ||--o{ REPLAY : "actor tracks"
    REPLAY ||--|| FORM : "visual & physics root"
    REPLAY ||--|| REPLAY_KEYFRAMES : "transform & pose channels"
    REPLAY ||--|| FORM_PROPERTIES : "animated property channels"
    REPLAY ||--|| CLIPS : "action clips"
    REPLAY ||--|| RECORDED_POV_ACTIONS : "lanes 0..20"
    FORM ||--o{ BODY_PART : "nested sub-forms"

    FILM {
        string id
        float hp
        float hunger
        float mob_recording_radius
        bool dual_preview
        float dual_preview_split
    }
    REPLAY {
        string id
        string category
        bool actor
        bool fp
        bool pov_hand_physics
        bool bbs_pov_enabled
    }
    FORM {
        string formId
        long poseVersion
    }
    CLIP {
        string type
        int tick
        int duration
        int layer
    }
```

### 5.2 Key Extension & Serialization Class Hierarchy

```mermaid
classDiagram
    class ValueGroup {
        +fromData(BaseType)
        +toData() BaseType
        +postNotify()
    }
    class Film {
        +Clips camera
        +Replays replays
        +Categories replayCategories
        +FilmMarkers markers
        +ValueBoolean dualPreview
    }
    class Replay {
        +ValueForm form
        +ReplayKeyframes keyframes
        +FormProperties properties
        +Clips actions
        +RecordedPovActions povActions
    }
    class Form {
        +ValueTransform transform
        +getFormId() String
        +copy() Form
        +update(IEntity)
    }
    class LightForm {
        +LightStyle style
        +LightToon toon
        +LightAir air
    }
    class BBSAddonMod {
        <<interface>>
    }
    class EventBus {
        +register(Object)
        +post(Object)
    }

    ValueGroup <|-- Film
    ValueGroup <|-- Replay
    ValueGroup <|-- Form
    Form <|-- LightForm
    EventBus ..> BBSAddonMod : dispatches Subscribe events
```

---

## 6. Runtime Flows & Integration Sequences

### 6.1 Render Frame, Dual Preview, and Video Export Sequence

```mermaid
sequenceDiagram
    participant MC as MinecraftClient
    participant Render as BBSRendering
    participant Lezy as LezyLightRenderer
    participant Scenes as FilmScenes
    participant Rec as VideoRecorder

    MC->>Render: onWorldRenderBegin()
    Render->>Render: DualPreviewLayout.nextSlot()
    Render->>Render: ModelSetupQueue.drain()
    Render->>Render: toggleFramebuffer(true) if customSize

    MC->>Lezy: WorldRenderEvents.START
    Lezy->>Lezy: ShadowMapper.renderAll() & PackLightUploader.upload()

    MC->>MC: World & Entity Render Passes
    MC->>Scenes: FilmEvents.RENDER_AFTER

    MC->>Lezy: WorldRenderEvents.LAST
    Lezy->>Lezy: Effects, GroupMask, LightCompositor, VolumetricPass

    MC->>Render: onWorldRenderEnd()
    Render->>Render: PovOverlayRenderer & FrameOverlays.render()
    Render->>Render: VolumetricPass.renderPost()

    alt customSize / Export Active
        MC->>Render: onRenderBeforeScreen()
        Render->>Render: glBlitFramebuffer(LINEAR) to export texture
        Render->>Render: toggleFramebuffer(false)
    end

    MC->>Rec: WorldRenderEvents.LAST -> recordFrame()
```

### 6.2 Client-Server Network Chunking & Sync Sequence

BBS registers `20` S2C channels (`bbs:c1` through `bbs:c20`) and `16` C2S channels (`bbs:s1` through `bbs:s16`) in `ServerNetwork`, wrapping Fabric `CustomPayload` (`BufPayload`) around `PacketCrusher` (`BUFFER_SIZE = 30_000` bytes per chunk).

```mermaid
sequenceDiagram
    participant Client as Client UI / Film
    participant Crusher as PacketCrusher (30KB chunks)
    participant Net as ServerNetwork
    participant Server as ServerWorld / FilmManager

    Client->>Crusher: send(channel, BaseType / PacketByteBuf)
    loop For each 30,000-byte chunk
        Crusher->>Net: C2S BufPayload(id, index, total, size, bytes)
    end
    Net->>Net: Reassemble chunks until index == total - 1
    Net->>Server: Dispatch handler (e.g. handleSyncData / handleToggleFilm)
    Server-->>Net: Broadcast S2C state (e.g. CLIENT_PLAY_FILM_PACKET / CLIENT_ACTORS)
    Net-->>Client: ClientNetwork receives & updates film / morph state
```

### 6.3 Embedded MCP Server Dispatch Sequence

`McpServer` binds localhost HTTP transport with constant-time token verification (`MessageDigest.isEqual` via `isAuthorized`), serving Streamable HTTP (`POST /mcp`) and legacy SSE (`GET /sse` + `POST /messages?sessionId=...`).

```mermaid
sequenceDiagram
    participant Agent as AI Agent / MCP Client
    participant HTTP as McpServer (localhost)
    participant Proto as McpProtocol & Registry (93 tools)
    participant Disp as McpDispatcher (5000ms)
    participant Game as Client / Server Thread

    Agent->>HTTP: POST /mcp (JSON-RPC 2.0 + Bearer/Query Token)
    HTTP->>HTTP: isAuthorized(exchange) & readOnly check
    HTTP->>Proto: McpProtocol.handleJson(body, registry, readOnly)
    Proto->>Disp: McpDispatcher.runOnMain(task)
    Disp->>Game: Submit CompletableFuture to clientExecutor or serverExecutor
    Game-->>Disp: Result within 5000ms timeout
    Disp-->>Proto: Tool response payload
    Proto-->>HTTP: JSON-RPC response object
    HTTP-->>Agent: HTTP 200 application/json (or SSE event: message)
```

**Tool Modules (93 consolidated tools):**
- **Common / Server (`src/main/.../mcp/tools/`):** `MinecraftServerTools`, `MinecraftWorldMcpTools` (`mc_world_build`, `mc_world_scan`), `BbsCommonTools` (live `FilmBridge`), `BbsFilmExtraTools`, `BbsPovMcpTools`, `BbsAnimationMcpTools`, `BbsCameraVfxMcpTools`, `BbsSceneMcpTools`, `McpAiPlayerTools`, `BbsRigMorphMcpTools`.
- **Client (`src/client/.../mcp/tools/`):** `MinecraftClientTools`, `BbsClientTools`, `BbsClientExtraTools`, `BbsDirectorClientTools` (viewport camera, model inspect, 16-frame storyboard contact sheet, physics scene), `McpAiVisionTools`, `McpAiWorkspaceTools`.

### 6.4 Initialization & Addon Event Sequence

```mermaid
sequenceDiagram
    participant Loader as FabricLoader
    participant Common as BBSMod (main)
    participant Addon as BBSAddonMod Subscribers
    participant Client as BBSModClient (client)

    Loader->>Common: onInitialize()
    Common->>Addon: Collect "bbs-addon" entrypoints
    Common->>Addon: RegisterSourcePacksEvent
    Common->>Addon: RegisterKeyframeFactoriesEvent
    Common->>Addon: RegisterFormsEvent & RegisterFormModifiersEvent
    Common->>Addon: RegisterCameraClipsEvent & RegisterActionClipsEvent
    Common->>Addon: RegisterSettingsEvent
    Common->>Common: ServerNetwork.setup(), Blocks/Items, Common MCP tools
    Common->>Addon: BBSReadyEvent

    Loader->>Client: onInitializeClient()
    Client->>Addon: Collect "bbs-client-addon" entrypoints
    Client->>Addon: RegisterL10nEvent (before l10n.reload)
    Client->>Addon: RegisterModelLoadersEvent & RegisterFormSectionsEvent
    Client->>Addon: RegisterKeybindsEvent & RegisterClientSettingsEvent
    Client->>Addon: RegisterFormRenderers/Editors, ClipPanels/Renderers, Importers
    Client->>Client: LodEngine, PerfPolicy, EncoderProbe, JoltEngine, FilmEvents
    Client->>Addon: BBSClientReadyEvent
```

---

## 7. State Lifecycles

### 7.1 Physics Scene Lifecycle (`FilmScenes`)

```mermaid
stateDiagram-v2
    [*] --> Absent
    Absent --> Active : FilmEvents.CREATED / create()
    Active --> Active : FilmEvents.TICK_AFTER (step Jolt & sync rigs)
    Active --> Rebuilding : requiresRebuild() true (form/POV/physics edit)
    Rebuilding --> Active : drop() + create()
    Active --> Failed : Jolt exception -> fail()
    Active --> Absent : FilmEvents.SHUTDOWN / DISCONNECT -> clear()
    Failed --> Absent : FilmEvents.SHUTDOWN / manual reset
```

### 7.2 Preview & Export Framebuffer State (`BBSRendering`)

```mermaid
stateDiagram-v2
    [*] --> NativeDisplay
    NativeDisplay --> CustomExportFBO : setCustomSize / setExportSizeActive
    CustomExportFBO --> Slot0Primary : DualPreview off or even frame
    CustomExportFBO --> Slot1Secondary : isDualPreviewActive() odd frame
    Slot0Primary --> BlitToTexture : onRenderBeforeScreen()
    Slot1Secondary --> BlitToTexture : onRenderBeforeScreen()
    BlitToTexture --> NativeDisplay : toggleFramebuffer(false)
```

---

## 8. Mixin Surface, Build, and Verification

### 8.1 Mixin Injection Surface

| Config File | Environment | Count | Primary Targets |
|-------------|-------------|-------|-----------------|
| `src/main/resources/bbs.mixins.json` | Common / Server | 14 | `PlayerEntity`, `ServerPlayerEntity` (morph & POV), `ServerWorld`, `LivingEntity`, `ItemStack`, `BlockItem`, `WorldChunk`, `ServerPlayNetworkHandler` |
| `src/client/resources/bbs.client.mixins.json` | Client | 87 | `Camera`, `GameRenderer`, `WorldRenderer`, `MinecraftClient`, `Mouse`, `Keyboard`, `LivingEntityRenderer`, `HeldItemRenderer` (POV), `InGameHud`/Screen/Toast/BossBar POV recorders, `iris.*` pipeline/source/sampler hooks |

### 8.2 Verification Architecture

`src/test` hosts standalone `main` verification runners (`test.failOnNoDiscoveredTests = false`) executed via Gradle `JavaExec` tasks alongside Fabric's pre-launch `addonApiCheck`:

| Gradle Task / Suite | Scope Verified |
|---------------------|----------------|
| `./gradlew build` | Full compilation (`main`, `client`, `test`, `addonApiChecks`), jar packaging, `apiCheck`, `check` |
| `./gradlew apiCheck` | Compares `mchorse.bbs_mod.api` bytecode signatures against `api/bbs-api.txt` |
| `./gradlew addonApiCheck` | Runs `AddonApiCheck` (`bbs_api_check`) headless Fabric pre-launch API contract assertions |
| `./gradlew check` | Runs `addonApiCheck` plus 14 `JavaExec` suites: `migrationTest`, `anchorInterpolationTest`, `lookTrackTest`, `previewSnapTest`, `perfTest`, `editorToolsTest`, `videoEncoderTest`, `audioImportTest`, `physicsCacheCheck`, `physicsSettingsCheck`, `physicsPoseCheck`, `physicsSceneCheck`, `physicsSpeedCheck`, `physicsDestructionCheck` |
| Unwired `src/test` mains | `pov.PovTest`, `editor.DualPreviewTest`, `physics.client.scene.PovHandPhysicsTest`, `mcp.McpToolRegistrationTest`, `mcp.McpProtocolTest`, `mcp.McpHarnessInstallerTest`, `lezylight.LezyLightTest`, `camera.clips.ProceduralShakeClipTest`, `camera.clips.ScreenClipsTest`, `cubic.jem.CemTest`, `forms.MaterialVisibilityTest`, `utils.pose.PoseVisibilityTest` |

---

## 9. References

- [AGENTS.md](../AGENTS.md) - Repository guidelines, subsystems, and Gradle task reference
- [ADDONS.md](../ADDONS.md) - Public addon API contracts and event lifecycle guide
- [CONTRIBUTING.md](../CONTRIBUTING.md) - Code formatting, Allman braces, and `this.` conventions
- [api/bbs-api.txt](../api/bbs-api.txt) - Canonical `javap -protected` API signature snapshot
- [fabric.mod.json](../src/main/resources/fabric.mod.json) - Mod metadata and entrypoint definitions
