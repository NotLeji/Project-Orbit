# Arsitektur Sistem BBS Orbit

> **Bahasa:** [Bahasa Indonesia](ARCHITECTURE.id.md) | [English](ARCHITECTURE.md)

Dokumen ini menjelaskan gambaran besar arsitektur **BBS Orbit** (`bbs`, repositori `Project-Orbit`) versi `2.7-1.21.1` untuk **Minecraft 1.21.1 (Fabric)**—mulai dari pemisahan `main`/`client`, alur data film & kamera, sistem POV, simulasi fisika Jolt, pipeline pencahayaan `LezyLight` dengan Sodium/Iris, hingga server MCP dan Addon API.

---

## 1. Ringkasan Keputusan Arsitektur

1. **Isolasi Lingkungan (`src/main` vs `src/client`):**
   Loom `splitEnvironmentSourceSets()` memastikan seluruh data model, serialisasi, jaringan, dan simulasi server aman di `src/main`, sementara OpenGL, editor UI, shader, dan integrasi grafis hanya berada di `src/client`.
2. **Kontrak Addon API Terverifikasi:**
   Semua API publik yang dijanjikan ke pembuat addon berada di paket `mchorse.bbs_mod.api`. Seluruh signature bytecode-nya direkam di `api/bbs-api.txt` dan dicek otomatis lewat `./gradlew apiCheck` serta uji pre-launch `src/addonApiChecks`.
3. **Pipeline Render Ganda (`BBSRendering` & `LezyLight`):**
   `BBSRendering` mengatur framebuffer offscreen, pergantian kamera *dual preview*, dan perekaman frame untuk FFmpeg. `LezyLightRenderer` mendukung dua jalur: pass deferred/volumetrik bawaan (tanpa shaderpack) dan injeksi GLSL/SSBO langsung ke shaderpack Iris (`1.8.14-beta.1`) dengan kompatibilitas Sodium (`0.8.13`).
4. **Fisika Native (Jolt) & POV Ruang 3D:**
   Binding fisika di `src/main` (`JoltEngine` via `jolt-jni`) dipadukan dengan scene client (`FilmScenes`) untuk rigid body, ragdoll, kain, balon, rantai, kehancuran struktur, serta collider tangan POV (`PovHandRig`). Sementara subsistem POV merekam dan memutar ulang pose tangan 3D, kamera, HUD, overlay, dan layar GUI Minecraft.
5. **Server MCP Tersemat (`McpManager`):**
   Mod menyertakan server JSON-RPC 2.0 lokal (HTTP/SSE) dengan token autentikasi yang mengekspos **93 tool** terpadu bagi AI agent melalui `McpDispatcher` (batas waktu eksekusi thread utama `5000ms`).

---

## 2. Gambaran Alur & Pemisahan Lingkungan

```mermaid
flowchart TB
    subgraph Main["src/main (Common & Dedicated Server)"]
        BBSMod["BBSMod\nInisialisasi & Registry"]
        FilmData["FilmManager / Film / Replay\nClips, Keyframes, Migrasi"]
        FormCore["FormArchitect / Form / IModel\nCubic, BOBJ, OBJ, VOX, Lights"]
        ActionCore["ActionManager / SuperFakePlayer\nPlayback Aktor di Server"]
        PovData["PovClip / RecordedPovActions\nData Tangan & HUD"]
        PhysicsCore["JoltEngine / FormBody\nState & Pengaturan Fisika"]
        NetServer["ServerNetwork / PacketCrusher\nbbs:c1..c20 & bbs:s1..s16"]
        McpCommon["McpManager / McpServer\nMcpDispatcher & Common Tools"]
        ApiCore["mchorse.bbs_mod.api\nEventBus & BBSApi"]
    end

    subgraph Client["src/client (Client Runtime & OpenGL)"]
        BBSClient["BBSModClient\nInisialisasi Client & Event"]
        UI["UIDashboard / UIFilmPanel\nDualPreviewLayout & Gizmos"]
        FilmClient["Films / WorldFilmController\nLodEngine & PerfPolicy"]
        CameraClient["CameraController\nPlay, Orbit, CameraWork"]
        PovClient["PovCameraMode / PovHandRenderer\nGuiActionRenderer & Overlays"]
        RenderClient["BBSRendering / BBSShaders\nVideoRecorder & Framebuffers"]
        LezyClient["LezyLightRenderer\nShadowAtlas, Masks, PackPatcher"]
        PhysicsClient["FilmScenes / SceneBuilder\nBody, Ragdoll, Cloth, Hand Rigs"]
        McpClient["McpHarnessInstaller\nClient & Director MCP Tools"]
    end

    Client -->|"Membaca & mengubah model data"| Main
```

### Urutan Resolusi Aset (`AssetProvider`)
Saat startup, `BBSMod` menyusun tumpukan *source pack* berurutan yang kemudian diperluas oleh `BBSModClient`:
1. `DynamicSourcePack` membungkus `ExternalAssetsSourcePack` (`config/bbs/assets`)
2. `InternalAssetsSourcePack` (aset bawaan di dalam jar mod)
3. Pack dari addon eksternal lewat `RegisterSourcePacksEvent`
4. Pack khusus client: `URLSourcePack` (`url_cache`), `PlayerSkinSourcePack` (`skin_cache`), `MinecraftSourcePack`, dan `CemSourcePack` (didaftarkan terakhir agar model lokal/jar tetap menang atas resource pack CEM bawaan).

---

## 3. Penjelasan Tiap Subsistem Utama

### 3.1 Film, Replay, LOD, dan Dual Preview
- **`Film` & `Replay`:** Menyimpan track kamera, marker, keyframe per aktor, serta pengaturan tampilan panel seperti `Film.dualPreview*`.
- **`BaseFilmController` & `WorldFilmController`:** Menggerakkan simulasi aktor tiap tick di dunia, memisahkan evaluasi logika dan rendering.
- **`LodEngine` & `PerfPolicy`:** Mengatur anggaran evaluasi keyframe dan culling aktor berbasis jarak dan sudut kamera. Actor yang sedang dikendalikan, direkam, dipilih di editor, atau di-scrub manual saat pause selalu terlindungi (`protectsFromEvaluationBudget`) agar pose tidak membeku di luar layar.
- **Dual Camera Preview:** `DualPreviewLayout` dan `PreviewPaneState` membagi viewport preview menjadi dua panel yang bisa dikonfigurasi independen (misalnya Camera 1 mengikuti track kamera sinematik sementara Camera 2 memakai sudut bebas untuk menggeser gizmo tangan POV di ruang 3D).

### 3.2 Subsistem POV (First-Person)
- **Precedence Cutaway (`PovCameraClips`):** Jika beberapa kamera clip dan `PovClip` bertumpuk di timeline, layer teratas menentukan kamera aktif sehingga transisi POV ke kamera sinematik (atau sebaliknya) berlangsung bersih tanpa bentrok.
- **Tangan & Overlay 3D/HUD:** `PovHandRenderer` dan `PovFirstPersonModel` merender tangan POV dalam ruang 3D nyata. `PovHudRenderer`, `PovOverlayRenderer`, `GuiActionRenderer`, serta `LiveGuiPreviewRenderer` menangani fake hotbar, status vitals, chat, boss bar, toast, hingga replika 29 layar GUI Minecraft saat export maupun preview.
- **Perekaman (`PovRecordingSession`):** Menggabungkan tangkapan layar GUI (`GuiRecorder`), chat (`ChatRecorder`), dan aksi item/blok agar rekaman pemain bisa diputar ulang identik di replay.

### 3.3 Jolt Physics (`physics/` & `physics/client/`)
- `JoltEngine` memuat library native `jolt-jni` (`6.0.0` / `6.0.2` ARM64) dan mengelola world simulasi `PhysicsWorld` serta cache (`PhysicsCache`).
- Di client, `FilmScenes` membangun dan menjaga siklus hidup `FilmScene` per film:
  - Jika ada edit pada form, POV, atau pengaturan fisika (`requiresRebuild()`), scene otomatis dibangun ulang dengan bersih.
  - Mendukung `BodyRig`, `BoneRig`, `RagdollRig`, `BoneChainRig`, `ChainRig`, `ClothRig`, `BalloonRig`, `StructureRig` (struktur pecah/debris), dan `PovHandRig` (tangan POV ikut berinteraksi fisik dengan dunia).
  - Hasil simulasi bisa di-bake permanen menjadi keyframe melalui `PhysicsBake`.

### 3.4 LezyLight & Integrasi Sodium `0.8.13` / Iris `1.8.14-beta.1`
- **Model Data (`src/main/.../lezylight/`):** `Light`, `LightRegistry`, `LezyLightAPI`, serta `LightForm` (`PointLightForm`, `SpotLightForm`, `AreaLightForm`, `AmbientLightForm`) dengan dukungan keyframe untuk air/volumetrik, barn door, style, dan toon shading.
- **Pipeline Tanpa Shaderpack:** `LezyLightRenderer` mengumpulkan lampu dari form & model block (`FormLightCollector`, `ModelBlockRenderTracker`, `BounceLight`, `GlassDispersion`, `WaterLight`), mengalokasikan ubin bayangan time-sliced di `ShadowAtlas`, lalu menggabungkan pencahayaan deferred (`LightCompositor`), kabut volumetrik (`VolumetricPass`), debu (`DustPass`), dan flare (`FlarePass`).
- **Pipeline Iris (`1.8.14-beta.1`):** `IrisSourceMixin` dan `IrisSamplersMixin` menyuntikkan `/lib/lezylight_lights.glsl` dan patch `.lezypatch` lewat `PackPatcher` langsung ke memori saat shaderpack dimuat, sementara `PackLightUploader` (SSBO binding 5) dan `ClusterGridUploader` (SSBO binding 8) mengirim data lampu & culling tile 32x18 ke GPU.
- **Kompatibilitas Sodium (`0.8.13`):**
  - `SodiumUtils` & `SodiumHooks` menonaktifkan heuristic *block-face culling* dan *fog occlusion* hanya selama frame proyeksi ortografis (`setOrthoDistance`), lalu mengembalikannya lagi setiap frame, serta menandai sprite struktur yang di-bake (`SodiumUtils.markSpritesActive`) melalui `SpriteUtil.INSTANCE`.
  - `RecolorVertexSodiumConsumer` mengimplementasikan `VertexBufferWriter` milik Sodium 0.8 untuk melakukan tint warna packed ABGR langsung di buffer stack (menangani baik `BakedModelEncoder` maupun `EntityRenderer.renderCuboid` tanpa perlu mixin global `ColorAttribute`).

### 3.5 Jaringan (`network/`)
`ServerNetwork` mendaftarkan channel `CustomPayload` terpisah (`bbs:c1`–`bbs:c20` S2C dan `bbs:s1`–`bbs:s16` C2S). Payload besar otomatis dipecah oleh `PacketCrusher` menjadi potongan `30.000` byte (`BUFFER_SIZE = 30_000`) menggunakan format biner BBS (`BaseType`, `MapType`, `ListType`).

### 3.6 Embedded MCP Server (`mcp/`)
`McpManager` menjalankan server HTTP/SSE JSON-RPC 2.0 di localhost (`McpServer`) dengan autentikasi bearer/query token dan opsi mode read-only. Seluruh **93 tool** (terbagi ke `src/main/.../mcp/tools/` untuk server/common dan `src/client/.../mcp/tools/` untuk kontrol editor, kamera viewport, offscreen AI vision, storyboard, fisika, dan workspace AI) dieksekusi di main/server/client thread melalui `McpDispatcher` dengan batas timeout `5000ms`.

---

## 4. Permukaan Mixin & Verifikasi

- **Common Mixins (`src/main/resources/bbs.mixins.json`):** 15 mixin (`PlayerEntity`, `ServerPlayerEntity`, `ServerWorld`, `LivingEntity`, `ItemStack`, `BlockItem`, `WorldChunk`, `ServerPlayNetworkHandler`, dll.).
- **Client Mixins (`src/client/resources/bbs.client.mixins.json`):** 87 mixin (`Camera`, `GameRenderer`, `WorldRenderer`, `MinecraftClient`, `Mouse`, `Keyboard`, `LivingEntityRenderer`, `HeldItemRenderer` untuk POV, perekam HUD/Screen/Toast/BossBar, serta 15 mixin `iris.*`).

Semua perubahan bisa diverifikasi tanpa membuka jendela Minecraft lewat:
- `./gradlew apiCheck` — memvalidasi signature bytecode `mchorse.bbs_mod.api` terhadap `api/bbs-api.txt`.
- `./gradlew check` — menjalankan `addonApiCheck` (Fabric pre-launch) + 14 suite headless (`migrationTest`, `anchorInterpolationTest`, `lookTrackTest`, `previewSnapTest`, `perfTest`, `editorToolsTest`, `videoEncoderTest`, `audioImportTest`, `physicsCacheCheck`, `physicsSettingsCheck`, `physicsPoseCheck`, `physicsSceneCheck`, `physicsSpeedCheck`, `physicsDestructionCheck`).
- Suite headless tambahan di `src/test/java/mchorse/bbs_mod/` (`PovTest`, `LezyLightTest`, `McpToolRegistrationTest`, `DualPreviewTest`, `PovHandPhysicsTest`, dll.) dapat dijalankan langsung dengan classpath `test` + `client`.
