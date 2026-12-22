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

| Component                   | Version / Target                                 |
| --------------------------- | ------------------------------------------------ |
| **Minecraft**               | `1.21.1`                                         |
| **Java**                    | `21`                                             |
| **Gradle / Fabric Loom**    | Gradle `9.4.0` / Loom `1.16-SNAPSHOT`            |
| **Fabric Loader**           | `>=0.16.14` (dev workspace: `0.18.4`)            |
| **Mappings**                | Yarn `1.21.1+build.3`                            |
| **Fabric API**              | `0.116.12+1.21.1`                                |
| **Sodium (Optional)**       | `mc1.21.1-0.8.13-fabric` (`modCompileOnly`, `productionRuntimeMods`)      |
| **Iris Shaders (Optional)** | `1.8.14-beta.1+1.21.1-fabric` (`modCompileOnly`, `productionRuntimeMods`) |
| **Physics Engine**          | `jolt-jni` `6.0.0` (`6.0.2` on Linux ARM64)      |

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

# Launch Fabric dev client (Yarn, Fabric API + BBS only) or dedicated server
./gradlew runClient
./gradlew runServer

# Launch production-like Intermediary client (remapJar + Fabric API + Sodium + Iris)
./gradlew runProdClient
```

### `runClient` vs `runProdClient`

| | `./gradlew runClient` | `./gradlew runProdClient` |
| --- | --- | --- |
| **Mappings** | Yarn dev names (Fabric dev mixin remapper) | Intermediary (matches real launchers, no dev remapper) |
| **BBS build** | Raw compiled classes | Built `remapJar` (release jar, refmaps, bundled Jolt) |
| **Companion mods** | Fabric API + BBS only (Iris `1.8.14-beta.1` crashes Yarn dev remapper) | `productionRuntimeMods` (Fabric API + Sodium `0.8.13` + Iris `1.8.14-beta.1`) |
| **Workflow** | Faster startup, easier Yarn IDE hotswap | Runs `remapJar` first; use for Sodium/Iris shader and release testing |
| **Game directory** | `run/` | `run/` (shared worlds, `config/bbs`, and `shaderpacks/`) |

---

## Roadmap

1. [x] Safe refactor and project initialization
2. [x] Simplify the addon port feature before building Flashback
3. [x] Port Jolt Physics engine
4. [x] Port `LezyLight` (`VFXLIGHT`) and optimize it (multi-dimension testing)
5. [x] Recreate BBS POV feature (fix recording overwrite clip bug)
6. [x] Port TACZ BBS integration into 1.21.1
7. [x] Build embedded MCP server for AI access
8. [x] Migrate to Sodium 0.8.x
9. [x] Add mask support for Color Grade and intensity sliders for color wheels
10. [ ] Port lip-sync feature
11. [ ] Build Flashback feature (`NotLeji` only)
12. [ ] Build a node system for future features
13. [ ] Build a Blender-style NPR shader (high complexity)
14. [ ] Overhaul the UI
15. [ ] Add Discord Rich Presence (RPC)
16. [ ] Expand POV capabilities (e.g. pause menu controls and overlays)

### Future Features

1. [ ] Invert color mode for text, images, and videos (text inverting world colors behind it rather than its own color)
2. [ ] Rename `"Record"` to `"Export"`
3. [ ] Add Mark In / Mark Out range selection for queueing renders (DaVinci Resolve style)
4. [ ] Add FBX model support and additional formats (similar to S&B addon)
5. [x] Expand MCP controls with an independent AI player (including its own vision) so AI does not disrupt user player controls
6. [ ] Make Achivement System for making tutorial fun and not feeling under pressure and forcibly to watch the tutorial

### Addon System Goals

1. Expose UI hooks in the Addon API so the community can build UI extensions and themes without mixins
2. Simplify porting and usage of the Physics Engine for addons
3. Expand Auto-Keyframe settings coverage

---

## Credits

Special thanks to the original creators and upstream contributors whose work made BBS Orbit possible:

- **McHorse** — Creator of the original BBS mod
- **[Wemppy4](https://github.com/Wemppy4)** — Upstream BBS-FS foundation and development
- **[xavineditor](https://github.com/xavineditor)** — Upstream contributions and features
- **[ElGatoPro300](https://github.com/ElGatoPro300)** — Bug fixes and upstream contributions

---

## License

- **BBS Orbit core & contributor PRs**: Licensed under **GNU LGPL v3.0 or later (`LGPL-3.0-or-later`)** ([LICENSE-LGPL-3.0.txt](LICENSE-LGPL-3.0.txt)).
- **Addon API (`mchorse.bbs_mod.api`)**: Licensed under the **MIT + NO CLAUDE License (`MITNC-1.0`)** ([LICENSE-MITNC-1.0.txt](LICENSE-MITNC-1.0.txt)). Addons that build strictly against the Addon API without directly mixing into BBS Orbit internals are free from LGPLv3 (private or commercial addons allowed, excluding Anthropic per MITNC-1.0).
- **Upstream BBS code**: Retains its original **MIT License** and copyright notices.

See [LICENSE.md](LICENSE.md) for complete license details.
