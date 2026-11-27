<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/bbs-orbit-lockup-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/bbs-orbit-lockup-light.png">
    <img alt="BBS Orbit" src="docs/assets/bbs-orbit-lockup-dark.png" width="420">
  </picture>
</p>

# BBS Orbit — Project Orbit (`1.21.1`)

> **Languages / Bahasa:** [English](README.md) | [Bahasa Indonesia](README.id.md)

**BBS Orbit** (repository **Project-Orbit**) is an in-engine cinematic animation, scene staging, physics simulation, dynamic lighting, and video production mod for **Minecraft 1.21.1 (Fabric)**. It extends the BBS foundation with Jolt rigid-body/ragdoll/cloth physics, `LezyLight` dynamic & volumetric lighting (with Iris shaderpack patching), world-space POV recording/playback, dual-camera preview, LOD/performance budgeting, an addon API, and an embedded localhost MCP server.

---

## Tech Stack & Compatibility

| Component | Version / Target |
|-----------|------------------|
| **Minecraft** | `1.21.1` |
| **Java** | `21` |
| **Gradle / Fabric Loom** | Gradle `9.4.0` / Loom `1.16-SNAPSHOT` |
| **Fabric Loader** | `>=0.16.14` (dev workspace: `0.18.4`) |
| **Mappings** | Yarn `1.21.1+build.3` |
| **Fabric API** | `0.116.12+1.21.1` |
| **Sodium (Optional)** | `mc1.21.1-0.8.13-fabric` (`modCompileOnly`) |
| **Iris Shaders (Optional)** | `1.8.14-beta.1+1.21.1-fabric` (`modCompileOnly`) |
| **Physics Engine** | `jolt-jni` `6.0.0` (`6.0.2` on Linux ARM64) |

---

## Documentation Index

### Online Documentation (User Manual & Developer Docs)
- **[BBS Orbit Documentation](https://bbs-orbit-docs.telaviv.workers.dev/)** — Complete online **User Manual** (Filmmaking, Camera Clips, Screen VFX, Studio Editors, Jolt Physics, LezyLight, POV System) and **[Developer Docs](https://bbs-orbit-docs.telaviv.workers.dev/developer/)** (Embedded MCP 93-tool reference, Architecture, Addon SDK, Contributing).

### English (In-Repository)
- **[Getting Started & Contributor Onboarding](docs/GETTING_STARTED.md)** — Workspace setup, split-environment rules, subsystem map, how to add features, and troubleshooting.
- **[System Architecture](docs/ARCHITECTURE.md)** — Detailed architecture diagrams, data flows, lifecycles, mixin surface, and verification suites.
- **[Code Style & Contribution Guide](CONTRIBUTING.md)** — Mandatory Java formatting, class layout, and PR rules.
- **[Addon Development Guide](ADDONS.md)** — Public contracts under `mchorse.bbs_mod.api`, events, and `apiCheck`.

### Bahasa Indonesia
- **[Ringkasan Proyek (README)](README.id.md)** — Gambaran umum proyek dan navigasi dokumentasi.
- **[Panduan Awal Kontributor](docs/GETTING_STARTED.id.md)** — Setup proyek, aturan `main` vs `client`, peta folder, cara menambah fitur, dan solusi kendala umum.
- **[Arsitektur Sistem](docs/ARCHITECTURE.id.md)** — Penjelasan arsitektur tiap subsistem, pipeline render, physics, lighting, POV, dan MCP.
- **[Panduan Gaya Kode & Kontribusi](docs/CONTRIBUTING.id.md)** — Aturan gaya penulisan Java dan standar PR dalam bahasa Indonesia.

---

## Quick Start

```bash
# Compile common, client, tests, and verify public addon API contracts
./gradlew build

# Run all 14 wired headless test suites + Fabric pre-launch addonApiCheck
./gradlew check

# Verify public API signatures match api/bbs-api.txt
./gradlew apiCheck

# Launch Fabric dev client or dedicated server
./gradlew runClient
./gradlew runServer
```

See [LICENSE.md](LICENSE.md) for license details.
