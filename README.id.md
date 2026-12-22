<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/bbs-orbit-lockup-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/bbs-orbit-lockup-light.png">
    <img alt="BBS Orbit" src="docs/assets/bbs-orbit-lockup-dark.png" width="420">
  </picture>
</p>

# BBS Orbit — Project Orbit (`1.21.1`)

> **Bahasa / Languages:** [Bahasa Indonesia](README.id.md) | [English](README.md)

**BBS Orbit** (repositori **Project-Orbit**) adalah mod produksi video, animasi sinematik, penataan adegan (*staging*), simulasi fisika, dan pencahayaan dinamis langsung di dalam **Minecraft 1.21.1 (Fabric)**. Proyek ini mengembangkan basis BBS dengan simulasi fisika Jolt (rigid body, ragdoll, kain, balon, rantai, kehancuran struktur), sistem pencahayaan dinamis & volumetrik `LezyLight` (termasuk patching shaderpack Iris), perekaman/pemutaran POV (*first-person* berbasis ruang 3D), *dual camera preview*, sistem LOD & *performance budget*, Addon API, serta server MCP bawaan.

---

## Spesifikasi & Kompatibilitas

| Komponen | Versi / Target |
|----------|----------------|
| **Minecraft** | `1.21.1` |
| **Java** | `21` |
| **Gradle / Fabric Loom** | Gradle `9.4.0` / Loom `1.16-SNAPSHOT` |
| **Fabric Loader** | `>=0.16.14` (lingkungan dev: `0.18.4`) |
| **Mappings** | Yarn `1.21.1+build.3` |
| **Fabric API** | `0.116.12+1.21.1` |
| **Sodium (Opsional)** | `mc1.21.1-0.8.13-fabric` (`modCompileOnly`, `productionRuntimeMods`) |
| **Iris Shaders (Opsional)** | `1.8.14-beta.1+1.21.1-fabric` (`modCompileOnly`, `productionRuntimeMods`) |
| **Physics Engine** | `jolt-jni` `6.0.0` (`6.0.2` untuk Linux ARM64) |

---

## Daftar Dokumentasi

### Dokumentasi Online (User Manual & Developer Docs)
- **[Dokumentasi BBS Orbit](https://bbs-orbit-docs.telaviv.workers.dev/)** — **User Manual** lengkap (Filmmaking, Camera Clips, Screen VFX, Studio Editors, Jolt Physics, LezyLight, POV System) serta **[Developer Docs](https://bbs-orbit-docs.telaviv.workers.dev/developer/)** (Embedded MCP 93 tools, Arsitektur, Addon SDK, Kontribusi).

### Bahasa Indonesia (Di Repositori)
- **[Panduan Awal Kontributor](docs/GETTING_STARTED.id.md)** — Mulai dari nol: persiapan JDK, struktur folder `main` vs `client`, perintah Gradle, cara menambah fitur baru, sampai tips menghindari error yang sering muncul.
- **[Arsitektur Sistem](docs/ARCHITECTURE.id.md)** — Penjelasan cara kerja tiap bagian besar proyek: Film/LOD, POV, Jolt Physics, LezyLight, integrasi Sodium/Iris, MCP Server, dan Addon API.
- **[Panduan Gaya Kode & Kontribusi](docs/CONTRIBUTING.id.md)** — Penjelasan aturan format Java proyek ini (Allman brace, wajib `this.`, batas panjang method, komentar, dll.) beserta contohnya.

### English
- **[English README](README.md)** — Project overview and documentation links.
- **[Getting Started & Contributor Onboarding](docs/GETTING_STARTED.md)** — Detailed setup, subsystem guide, and contributor workflow.
- **[System Architecture](docs/ARCHITECTURE.md)** — Architecture diagrams, lifecycles, mixin inventory, and test suites.
- **[Code Style & Contribution Guide](CONTRIBUTING.md)** — Official PR and Java formatting rules.
- **[Addon Development Guide](ADDONS.md)** — Public addon API guide (`mchorse.bbs_mod.api`).

---

## Perintah Cepat

```bash
# Compile seluruh source set, bikin jar, cek API publik, dan jalankan tes
./gradlew build

# Jalankan 14 test suite headless + addonApiCheck
./gradlew check

# Cek apakah API publik (mchorse.bbs_mod.api) masih cocok dengan api/bbs-api.txt
./gradlew apiCheck

# Jalankan Minecraft client mode dev (Yarn, Fabric API + BBS) atau dedicated server
./gradlew runClient
./gradlew runServer

# Jalankan client mode produksi Intermediary (remapJar + Fabric API + Sodium + Iris)
./gradlew runProdClient
```

### Perbedaan `runClient` vs `runProdClient`

| | `./gradlew runClient` | `./gradlew runProdClient` |
| --- | --- | --- |
| **Mappings** | Nama dev Yarn (remapper mixin dev Fabric) | Intermediary (sama seperti launcher asli, tanpa remapper dev) |
| **Build BBS** | Class hasil compile langsung | `remapJar` (jar rilis, refmap, dan Jolt bawaan) |
| **Mod pendamping** | Fabric API + BBS saja (Iris `1.8.14-beta.1` crash di remapper dev Yarn) | `productionRuntimeMods` (Fabric API + Sodium `0.8.13` + Iris `1.8.14-beta.1`) |
| **Alur kerja** | Startup lebih cepat, lebih mudah untuk IDE hotswap Yarn | Menjalankan `remapJar` dulu; pakai untuk uji Sodium/Iris shader dan build rilis |
| **Folder game** | `run/` | `run/` (berbagi world, `config/bbs`, dan `shaderpacks/`) |

---

## Roadmap

1. [x] Safe refactor dan inisialisasi proyek
2. [x] Penyederhanaan port addon sebelum membuat fitur Flashback
3. [x] Port Physics Engine (Jolt)
4. [x] Port `LezyLight` (`VFXLIGHT`) dan optimasi (termasuk pengujian dimensi lain)
5. [x] Recreate fitur BBS POV (perbaikan bug record menimpa clip)
6. [x] Port integrasi TACZ BBS ke 1.21.1
7. [x] Membuat embedded MCP server untuk akses AI
8. [x] Migrasi ke Sodium 0.8.x
9. [x] Fitur mask untuk Color Grade serta slider intensitas untuk Color Wheels
10. [ ] Port fitur lip-sync
11. [ ] Membuat fitur Flashback (khusus pengerjaan `NotLeji`)
12. [ ] Membuat node system untuk fitur masa depan
13. [ ] Membuat NPR shader ala Blender (tingkat kesulitan sangat tinggi)
14. [ ] Overhaul UI
15. [ ] Fast draft export untuk loop MCP (render resolusi rendah tanpa menunggu real-time)
16. [ ] Camera preview akurat untuk MCP (exact tick, frame kamera film, tanpa UI)
17. [ ] Membuat Discord Rich Presence (RPC)
18. [ ] Memperluas fungsi POV (seperti cakupan menu pause, dll.)

### Fitur Mendatang (Future Features)
1. [ ] Mode invert color untuk teks, gambar, dan video (teks meng-invert warna world di belakangnya, bukan warna teks itu sendiri)
2. [ ] Mengubah label `"Record"` menjadi `"Export"`
3. [ ] Menambahkan Mark In / Mark Out untuk memasukkan rentang render ke Render Queue ala DaVinci Resolve
4. [ ] Menambahkan dukungan format FBX dan format lain (seperti addon S&B)
5. [ ] Integrasi physics dengan TACZ serta perbaikan bullet spread pada Dual Preview dan rendering item
6. [ ] Memperluas kontrol MCP dan membuat AI mengakses MCP sebagai player tersendiri (dengan vision sendiri) agar tidak mengganggu kontrol player utama

### Untuk Sistem Addon (Addon System)
1. Membuka akses Addon API ke UI agar komunitas bisa membuat addon atau kustomisasi tema secara luas tanpa mixin
2. Menyederhanakan penggunaan port Physics Engine untuk addon
3. Memperluas cakupan pengaturan Auto-Keyframe

---

## Kredit

Terima kasih khusus kepada kreator asli dan kontributor upstream yang menjadi fondasi BBS Orbit:

- **McHorse** — Pencipta mod BBS asli
- **[Wemppy4](https://github.com/Wemppy4)** — Pengembang fondasi upstream BBS-FS
- **[xavineditor](https://github.com/xavineditor)** — Kontribusi dan fitur upstream
- **[ElGatoPro300](https://github.com/ElGatoPro300)** — Perbaikan bug dan kontribusi upstream

---

## Lisensi

- **Kode inti BBS Orbit & kontribusi PR**: Berlisensi **GNU LGPL v3.0 atau lebih baru (`LGPL-3.0-or-later`)** ([LICENSE-LGPL-3.0.txt](LICENSE-LGPL-3.0.txt)).
- **Addon API (`mchorse.bbs_mod.api`)**: Berlisensi **MIT + NO CLAUDE (`MITNC-1.0`)** ([LICENSE-MITNC-1.0.txt](LICENSE-MITNC-1.0.txt)). Addon yang hanya menggunakan Addon API tanpa melakukan Mixin langsung ke internal BBS Orbit bebas dari ketentuan LGPLv3 (boleh untuk pemakaian pribadi maupun komersial, dengan pengecualian Anthropic sesuai MITNC-1.0).
- **Kode upstream BBS**: Tetap mempertahankan lisensi **MIT** dan kredit hak cipta aslinya.

Detail lisensi lengkap dapat dilihat di [LICENSE.md](LICENSE.md).
