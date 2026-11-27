# Panduan Awal Kontributor

> **Bahasa:** [Bahasa Indonesia](GETTING_STARTED.id.md) | [English](GETTING_STARTED.md)

Panduan ini disusun agar kontributor baru bisa langsung paham alur kerja, struktur proyek, aturan penting, dan cara mengetes perubahan di **BBS Orbit** tanpa harus menebak-nebak dari awal.

---

## 1. Kebutuhan Lingkungan

- **Java 21** (wajib; `build.gradle` menargetkan `options.release = 21`).
- **Git**.
- **Gradle Wrapper (`./gradlew`)** — sudah tersedia di repo (Gradle `9.4.0`, Fabric Loom `1.16-SNAPSHOT`). Jangan mengubah file `gradle/`, `gradlew*`, `gradle.properties`, atau `build.gradle` kecuali memang diminta khusus.
- **FFmpeg** *(opsional)* — dibutuhkan di `PATH` jika mengetes export video atau decode audio langsung di dalam game (`videoEncoderTest` memakai probe tiruan jadi tetap bisa jalan headless tanpa FFmpeg).

---

## 2. Setup Awal & Perintah Harian

```bash
# 1. Compile kode common/server, client, dan test
./gradlew classes clientClasses testClasses

# 2. Jalankan seluruh 14 test suite headless + pengecekan kontrak API Fabric (addonApiCheck)
./gradlew check

# 3. Pastikan API publik mchorse.bbs_mod.api masih sinkron dengan api/bbs-api.txt
./gradlew apiCheck

# 4. Build lengkap (compile + package jar + apiCheck + check)
./gradlew build

# 5. Jalankan Minecraft client atau dedicated server mode dev
./gradlew runClient
./gradlew runServer
```

### Menjalankan Test Tambahan di `src/test`
Folder `src/test/java/mchorse/bbs_mod/` tidak memakai JUnit, melainkan class dengan `public static void main` (`test.failOnNoDiscoveredTests = false`). Selain 14 suite yang sudah terhubung di `./gradlew check`, ada suite tambahan yang perlu dijalankan manual kalau kamu menyentuh subsistemnya—seperti `pov.PovTest`, `lezylight.LezyLightTest`, `mcp.McpToolRegistrationTest`, `editor.DualPreviewTest`, `physics.client.scene.PovHandPhysicsTest`, `camera.clips.ProceduralShakeClipTest`, `camera.clips.ScreenClipsTest`, `cubic.jem.CemTest`, `forms.MaterialVisibilityTest`, dan `utils.pose.PoseVisibilityTest`.

Cara menjalankannya: compile dulu dengan `./gradlew testClasses clientClasses`, lalu jalankan class target memakai `java -cp` (gabungan `runtimeClasspath` `test` + `client`) atau lewat Gradle `--init-script`.

---

## 3. Aturan Split Environment (`main` vs `client`)

BBS Orbit memakai konfigurasi `splitEnvironmentSourceSets()` dari Fabric Loom. Aturan paling krusial yang wajib dijaga: **kode di `src/main` tidak boleh pernah mengimpor kelas dari `src/client`, `net.minecraft.client.*`, atau OpenGL/LWJGL.** Jika dilanggar, dedicated server akan langsung crash saat startup.

| Direktori | Lingkungan | Isi & Batasan |
|-----------|------------|---------------|
| `src/main/java/mchorse/bbs_mod/` | Common & Dedicated Server | `BBSMod`, `actions/`, `api/`, `bobj/`, `camera/`, `cubic/`, `data/`, `entity/`, `film/`, `forms/`, `lezylight/`, `mcp/`, `network/`, `physics/`, `pov/`, `settings/`, `utils/`. Harus aman dimuat di dedicated server. |
| `src/client/java/mchorse/bbs_mod/` | Khusus Client | `BBSModClient`, `BBSRendering`, `BBSShaders`, UI framework & editor (`ui/`), `film/lod/`, `film/perf/`, renderer form & model, `lezylight/`, `physics/`, `pov/`, `mcp/`, `utils/sodium/`, `utils/iris/`, `video/`. |
| `src/main/resources/` | Resource Bersama | `fabric.mod.json`, `bbs.mixins.json` (15 common mixin), `bbs.accesswidener`, shader GLSL (`assets/bbs/shaders/`). |
| `src/client/resources/` | Resource Client | `bbs.client.mixins.json` (87 client mixin), file bahasa (`assets/bbs/assets/strings/*.json`). |
| `src/addonApiChecks/` | Pre-Launch Fabric | `AddonApiCheck` (`bbs_api_check`) mengetes kontrak API publik secara headless sebelum jendela game dibuka. |
| `api/bbs-api.txt` | Snapshot API Publik | Daftar signature `javap -protected` dari paket `mchorse.bbs_mod.api`. Dijaga oleh `./gradlew apiCheck`. |

---

## 4. Peta Subsistem (Mau Edit Fitur X, Cari di Mana?)

- **Film, Timeline, LOD & Dual Preview:**
  - Data film, replay & keyframe: `src/main/java/mchorse/bbs_mod/film/`.
  - Kontrol playback, LOD & budget evaluasi: `src/client/java/mchorse/bbs_mod/film/` (`BaseFilmController`, `WorldFilmController`, `LodEngine`, `PerfPolicy`).
  - UI editor & dual preview: `src/client/java/mchorse/bbs_mod/ui/film/` (`UIFilmPanel`, `UIClips`, `DualPreviewLayout`, `PreviewPaneState`, `UIReplaysEditor`, `UIReplayList`).
- **Kamera & Efek Layar (Screen VFX):**
  - Data clip & matematika kamera: `src/main/java/mchorse/bbs_mod/camera/clips/` (`IdleClip`, `PathClip`, `DollyClip`, `KeyframeClip`, `ProceduralShakeClip`, `screen/*`).
  - Renderer efek layar & gizmo: `src/client/java/mchorse/bbs_mod/graphics/screen/ColorGradeRenderer.java`, `src/client/java/mchorse/bbs_mod/ui/film/UICircleGizmo.java`.
- **Form, Model & Animasi:**
  - Struktur data form & format model: `src/main/java/mchorse/bbs_mod/forms/forms/`, `cubic/`, `bobj/`, `obj/`, `vox/`.
  - Renderer & VAO: `src/client/java/mchorse/bbs_mod/forms/renderers/`, `cubic/render/`.
- **POV (Rekam & Putar Tangan/HUD/GUI Orang Pertama):**
  - Clip & data rekaman: `src/main/java/mchorse/bbs_mod/pov/` (`PovClip`, `PovCameraClips`, `RecordedPovActions`, `RecordedHandData`, `RecordedHudData`).
  - Playback & perekam client: `src/client/java/mchorse/bbs_mod/pov/` (`PovCameraMode`, `PovHandRenderer`, `PovHudRenderer`, `PovOverlayRenderer`, `GuiActionRenderer`, `PovRecordingSession`, `GuiRecorder`, `ChatRecorder`).
- **Jolt Physics (`jolt-jni`):**
  - Engine & data form fisika: `src/main/java/mchorse/bbs_mod/physics/`.
  - Simulasi scene & rig di client: `src/client/java/mchorse/bbs_mod/physics/` (`FilmScene`, `FilmScenes`, `BodyRig`, `RagdollRig`, `PovHandRig`, `PhysicsBake`).
- **LezyLight & Integrasi Sodium / Iris:**
  - Data lampu & registry: `src/main/java/mchorse/bbs_mod/lezylight/`.
  - Pipeline shadow atlas, mask, volumetrik & patcher shader Iris: `src/client/java/mchorse/bbs_mod/lezylight/`.
  - Jembatan Sodium `0.8.13` & Iris `1.8.14-beta.1`: `SodiumUtils`, `SodiumHooks`, `RecolorVertexSodiumConsumer`, `IrisCompat`, `IrisHooks`, `IrisUtils`, serta `mixin/client/iris/*`.
- **Server MCP Bawaan (93 Tools):**
  - Server HTTP/SSE JSON-RPC 2.0 & dispatcher thread: `src/main/java/mchorse/bbs_mod/mcp/`.
  - Kumpulan tool untuk AI agent: `src/main/.../mcp/tools/` dan `src/client/.../mcp/tools/`.

---

## 5. Catatan Penting Saat Mengembangkan Fitur

### Menambah Pengaturan atau Default Clip
- Pengaturan global ada di `BBSSettings` (`src/main`) dan `BBSPhysicsSettings`.
- Nilai default untuk kamera clip yang baru dibuat diatur di `ClipsPanelSettings` (`src/main/java/mchorse/bbs_mod/settings/ClipsPanelSettings.java`) dan otomatis muncul di menu Settings (`clips_panel`).

### Menambah Form atau Camera Clip Baru
1. Daftarkan tipe common di `BBSMod.java` (`registerBuiltInForms()` / `registerClipFactories()`).
2. Daftarkan renderer, panel editor, atau ikon client di `BBSModClient.java`.
3. Tambahkan key terjemahan di `src/client/resources/assets/bbs/assets/strings/en_us.json`.
4. Pastikan data bisa diserialisasi bolak-balik lewat `toData()` / `fromData()` tanpa error.

### Mengubah Kontrak di `mchorse.bbs_mod.api`
- Semua yang ada di paket `mchorse.bbs_mod.api` adalah kontrak publik untuk addon eksternal (baca juga [ADDONS.md](../ADDONS.md)).
- Kalau memang perlu mengubah signature API publik secara sengaja, jalankan `./gradlew apiDump` untuk memperbarui `api/bbs-api.txt`, sesuaikan tes di `src/addonApiChecks/`, dan ikutkan file `api/bbs-api.txt` di commit kamu.

### Kompatibilitas Sodium (`0.8.13`) & Iris (`1.8.14-beta.1`)
- Keduanya dipasang sebagai `modCompileOnly` di `build.gradle` supaya `./gradlew runClient` tidak bentrok dengan refmap Yarn saat development.
- **Jangan bikin crash kalau player tidak pakai Sodium/Iris:** setiap kode yang menyentuh kelas `net.caffeinemc.*` atau `net.irisshaders.*` wajib dibungkus di balik pengecekan `FabricLoader.getInstance().isModLoaded(...)` lewat kelas pemisah (`SodiumUtils` -> `SodiumHooks`, `IrisCompat` -> `IrisHooks`), sehingga class eksternal tidak ikut di-load saat mod tersebut tidak terpasang.

---

## 6. Checklist Sebelum Commit / Pull Request

1. Pastikan gaya penulisan kode mengikuti [Panduan Gaya Kode](CONTRIBUTING.id.md) (atau [CONTRIBUTING.md](../CONTRIBUTING.md)): kurung kurawal `{` di baris baru, pakai `this.` untuk semua akses field/method milik instance, maksimal 150 baris per method, tanpa `var`, komentar pakai `/* ... */` berbahasa Inggris.
2. Jalankan `./gradlew build` dan pastikan sukses tanpa error (`apiCheck` + `check` ikut lolos).
3. Jalankan test tambahan di `src/test/` kalau mengubah POV, LezyLight, MCP, Dual Preview, CEM, atau Screen/Shake clips.
4. Pastikan tidak ada file hasil run/build yang ikut ter-commit (`run/`, `build/`, `logs/`, `*.log`, `libjoltjni.so`, catatan lokal).
