# BBS Orbit GitHub Wiki Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build and verify the complete 23-page English GitHub Wiki for **BBS Orbit** (`NotLeji/Project-Orbit.wiki.git`) with Photocraft-annotated static `.webp` screenshots, `ffmpeg` `libwebp_anim` animated `.webp` demos, and codebase-verified technical references across 3 phases.

**Architecture:** Author all wiki Markdown and `media/<section>/*.webp` assets inside a standalone local git staging repo (`../Project-Orbit.wiki/`) outside the `Project-Orbit` working tree so `master` stays clean. Drive live Minecraft 1.21.1 `runClient` inside a fixed `1280x720` `glovebox` X11 instance paired with BBS Orbit's embedded localhost MCP server for deterministic scene staging and direct video renders, annotate screenshots in `photocraft` using the official BBS Orbit brand palette, encode animated demos with `ffmpeg -c:v libwebp_anim`, and gate every task with an automated Python verifier (`verify_wiki.py`).

**Tech Stack:** GitHub Wiki Markdown + Mermaid, `glovebox` MCP (X11 sandbox), BBS Orbit Embedded MCP (localhost HTTP/SSE JSON-RPC 2.0), `photocraft` MCP (`image.crop`, `shape.create`, `type.create`, `doc_save` `.webp`), `ffmpeg` (`libwebp_anim`), `codebase-memory` MCP, Python 3 (automated wiki integrity verifier).

**Spec:** `docs/superpowers/specs/2026-11-27-bbs-orbit-wiki-design.md`

## Global Constraints

- Target wiki repository is native GitHub Wiki `https://github.com/NotLeji/Project-Orbit.wiki.git` staged locally at `../Project-Orbit.wiki/` (never inside `Project-Orbit` `master`).
- Language is English only across all 23 pages, `_Sidebar.md`, and `_Footer.md`.
- Tone is dense, complete technical & usage documentation (no beginner hand-holding tutorials).
- Media format is 100% `.webp` under `media/<section>/<slug>.webp`: static annotated `.webp` `<= 600 KB` (target `<= 350 KB`, max width `1280px`); animated `.webp` `<= 4 MB` (target `<= 2.5 MB`, 2–5 s loop).
- Photocraft annotation palette matches `bbs-orbit-logo-kit/BRAND_GUIDELINES.md`: DaVinci Yellow `#F5C443` arrows/circles/boxes with Studio Charcoal `#14171F` contrast outline; Studio Blue `#1E4799` numbered circles with Pure White `#FFFFFF` numerals; secondary accents Pure White `#FFFFFF` or Warm Gold `#B87D0A`.
- Runtime target documented accurately: Minecraft `1.21.1`, Java `21`, Fabric Loader `>=0.16.14` (dev `0.18.4`), Fabric API `0.116.12+1.21.1`, optional Sodium `0.8.13` + Iris `1.8.14-beta.1` (`modCompileOnly` in dev `runClient`), `jolt-jni` `6.0.0` (`6.0.2` Linux ARM64), 93 embedded MCP tools.
- PrismLauncher `BBS L` assets are copied selectively into untracked local dev `run/` only; personal/meme files are excluded and raw Prism assets are never committed.
- Zero private/local filesystem paths, credentials, tokens, emails, or `private.md` content in any committed file.

## Review Focus

1. **GitHub Wiki relative media & link resolution:** GitHub Wiki serves pages from the wiki root regardless of subdirectories; broken relative `media/...` paths or mismatched `.md` slug links render broken images/404s. Pinned by `verify_wiki.py` checks in Tasks 1, 3–9.
2. **Oversized or non-WebP media files:** Static `.png` leftovers or animated `.webp` clips exceeding 4 MB stall GitHub Wiki page rendering. Pinned by `verify_wiki.py` RIFF/WEBP header + `ANIM` chunk detection and strict byte caps in Tasks 1, 3–9.
3. **Drifted MCP tool names, commands, or keybinds:** Documenting renamed/missing tools or shortcuts misleads creators and contributors. Pinned by `verify_wiki.py --repo` automated cross-check against `src/**/mcp/tools/*.java` (93 tools) and `BBSCommands.java` in Tasks 6, 8, 9.
4. **Private path or personal asset leakage:** Copying from PrismLauncher `BBS L` or local dev tooling risks leaking local home paths, personal emails, or unrelated personal media into the public/shared wiki. Pinned by `verify_wiki.py` regex hygiene scan and explicit `BBS L` whitelist staging in Tasks 1, 2, 9.
5. **Iris `modCompileOnly` runtime honesty:** Dev `runClient` does not bundle Sodium/Iris; claiming dev screenshots show Iris `.lezypatch` output would be false. Pinned by explicit native vs Iris labeling check in Task 7 (`LezyLight-and-Shaders.md`).

---

## File Structure

- Staging root (outside main repo): `../Project-Orbit.wiki/`
  - `.gitignore` — ignores `.tools/` and temporary files so GitHub Wiki never displays helper scripts as wiki pages.
  - `.tools/verify_wiki.py` — automated validator for pages, `_Sidebar.md`, links, `.webp` magic/animation/size budgets, privacy scan, and Java codebase ground-truth checks.
  - `Home.md`, `_Sidebar.md`, `_Footer.md` — wiki navigation chrome.
  - 22 content pages (`*.md` at wiki root, matching exact slugs in Spec Section 3).
  - `media/brand/` — `lockup-dark.webp`, `lockup-light.webp`.
  - `media/dashboard/`, `media/film/`, `media/camera/`, `media/vfx/`, `media/replays/`, `media/forms/`, `media/audio-export/`, `media/model-editor/`, `media/textures/`, `media/particles/`, `media/tools/`, `media/physics/`, `media/lezylight/`, `media/pov/`, `media/mcp/` — all static & animated `.webp` assets.
- Temporary raw capture scratch (outside all git repos): `/tmp/bbs-wiki-raw/` (cleaned in Task 9).

---

### Task 1: Initialize Wiki Staging Repo, Brand WebP Assets & Automated Verification Harness

**Files:**
- Create: `../Project-Orbit.wiki/.gitignore`
- Create: `../Project-Orbit.wiki/.tools/verify_wiki.py`
- Create: `../Project-Orbit.wiki/media/brand/lockup-dark.webp`
- Create: `../Project-Orbit.wiki/media/brand/lockup-light.webp`

**Interfaces:**
- Consumes: `bbs-orbit-logo-kit/` or `docs/assets/bbs-orbit-lockup-{dark,light}.png`
- Produces: `../Project-Orbit.wiki/.tools/verify_wiki.py` CLI: `python3 .tools/verify_wiki.py --wiki . [--repo <repo-path>] [--expected-pages <csv>] [--check-mcp] [--check-commands]` returning exit code `0` on full pass, non-zero with exact violation list on failure.

- [ ] **Step 1: Initialize standalone git repo and `.gitignore`**

Run:
```bash
mkdir -p ../Project-Orbit.wiki/.tools ../Project-Orbit.wiki/media/brand /tmp/bbs-wiki-raw
git -C ../Project-Orbit.wiki init -b master
cat << 'EOF' > ../Project-Orbit.wiki/.gitignore
.tools/
*.tmp
.DS_Store
EOF
```
Expected: `../Project-Orbit.wiki` initialized as standalone git repo; `git -C ../Project-Orbit.wiki status` shows clean or only `.gitignore`.

- [ ] **Step 2: Write automated verification script `../Project-Orbit.wiki/.tools/verify_wiki.py`**

```python
#!/usr/bin/env python3
import argparse
import re
import sys
from pathlib import Path

STATIC_WEBP_MAX = 600 * 1024
ANIM_WEBP_MAX = 4 * 1024 * 1024
PRIVACY_PATTERNS = [
    re.compile(r"/home/[a-zA-Z0-9._-]+/"),
    re.compile(r"/Users/[a-zA-Z0-9._-]+/"),
    re.compile(r"[A-Za-z]:\\\\Users\\\\[a-zA-Z0-9._-]+"),
    re.compile(r"\bprivate\.md\b"),
    re.compile(r"[a-zA-Z0-9._%+-]+@(?!example\.com\b)[a-zA-Z0-9.-]+\.[A-Za-z]{2,}"),
]
CHROME_FILES = {"_Sidebar.md", "_Footer.md"}
LINK_RE = re.compile(r"(!?)\[([^\]]*)\]\(([^)]+)\)")
WIKI_LINK_RE = re.compile(r"\[\[([^\]|]+)(?:\|([^\]]+))?\]\]")
IMG_SRC_RE = re.compile(r"""(?:src|srcset)=["']([^"']+)["']""")


def is_webp(path: Path) -> tuple[bool, bool]:
    data = path.read_bytes()
    if len(data) < 16 or data[:4] != b"RIFF" or data[8:12] != b"WEBP":
        return False, False
    return True, (b"ANIM" in data[:64] or b"ANMF" in data[:128])


def extract_mcp_tools(repo: Path) -> set[str]:
    tools: set[str] = set()
    tool_re = re.compile(r'register\(\s*(?:new\s+\w+\s*\(\s*)?"([a-z0-9_]+)"')
    for root in (
        repo / "src/main/java/mchorse/bbs_mod/mcp/tools",
        repo / "src/client/java/mchorse/bbs_mod/mcp/tools",
    ):
        if not root.exists():
            continue
        for java_file in root.glob("*.java"):
            text = java_file.read_text(encoding="utf-8", errors="ignore")
            for match in tool_re.finditer(text):
                tools.add(match.group(1))
    return tools


def extract_bbs_commands(repo: Path) -> set[str]:
    cmd_file = repo / "src/main/java/mchorse/bbs_mod/BBSCommands.java"
    if not cmd_file.exists():
        return set()
    text = cmd_file.read_text(encoding="utf-8", errors="ignore")
    return set(re.findall(r'CommandManager\.literal\("([a-z0-9_]+)"\)', text))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--wiki", required=True)
    parser.add_argument("--repo")
    parser.add_argument("--expected-pages", default="")
    parser.add_argument("--check-mcp", action="store_true")
    parser.add_argument("--check-commands", action="store_true")
    args = parser.parse_args()

    wiki = Path(args.wiki).resolve()
    errors: list[str] = []

    md_files = sorted(p for p in wiki.glob("*.md"))
    md_names = {p.name for p in md_files}
    md_stems = {p.stem for p in md_files}

    if args.expected_pages:
        for slug in [s.strip() for s in args.expected_pages.split(",") if s.strip()]:
            fname = slug if slug.endswith(".md") else f"{slug}.md"
            if fname not in md_names:
                errors.append(f"MISSING_PAGE: {fname}")

    sidebar = wiki / "_Sidebar.md"
    if sidebar.exists():
        sidebar_text = sidebar.read_text(encoding="utf-8")
        sidebar_targets = set()
        for _, _, target in LINK_RE.findall(sidebar_text):
            clean = target.split("#")[0].strip()
            if clean and "://" not in clean and not clean.startswith("media/"):
                sidebar_targets.add(clean[:-3] if clean.endswith(".md") else clean)
        for target, _ in WIKI_LINK_RE.findall(sidebar_text):
            sidebar_targets.add(target.strip().replace(" ", "-"))
        for p in md_files:
            if p.name in CHROME_FILES:
                continue
            if p.stem not in sidebar_targets:
                errors.append(f"UNLISTED_IN_SIDEBAR: {p.name}")

    media_dir = wiki / "media"
    if media_dir.exists():
        for asset in sorted(media_dir.rglob("*")):
            if asset.is_dir():
                continue
            rel = asset.relative_to(wiki)
            if asset.suffix.lower() != ".webp":
                errors.append(f"NON_WEBP_MEDIA: {rel}")
                continue
            valid, animated = is_webp(asset)
            if not valid:
                errors.append(f"INVALID_WEBP_HEADER: {rel}")
                continue
            size = asset.stat().st_size
            limit = ANIM_WEBP_MAX if animated else STATIC_WEBP_MAX
            if size > limit:
                kind = "animated" if animated else "static"
                errors.append(f"OVERSIZED_WEBP ({kind} {size}B > {limit}B): {rel}")

    for p in md_files:
        text = p.read_text(encoding="utf-8")
        for pat in PRIVACY_PATTERNS:
            m = pat.search(text)
            if m:
                errors.append(f"PRIVACY_LEAK in {p.name}: {m.group(0)}")
        for is_img, _, raw_target in LINK_RE.findall(text):
            target = raw_target.split("#")[0].split("?")[0].strip()
            if not target or "://" in target or target.startswith("mailto:"):
                continue
            if is_img or target.startswith("media/"):
                if not (wiki / target).exists():
                    errors.append(f"BROKEN_MEDIA in {p.name}: {target}")
            else:
                stem = target[:-3] if target.endswith(".md") else target
                if stem not in md_stems:
                    errors.append(f"BROKEN_LINK in {p.name}: {target}")
        for raw_src in IMG_SRC_RE.findall(text):
            src = raw_src.split("?")[0].strip()
            if "://" in src:
                continue
            if not (wiki / src).exists():
                errors.append(f"BROKEN_HTML_MEDIA in {p.name}: {src}")

    if args.check_mcp and args.repo:
        repo_tools = extract_mcp_tools(Path(args.repo))
        mcp_page = wiki / "Embedded-MCP-Server.md"
        if not mcp_page.exists():
            errors.append("MISSING_PAGE: Embedded-MCP-Server.md")
        else:
            mcp_text = mcp_page.read_text(encoding="utf-8")
            for tool in sorted(repo_tools):
                if f"`{tool}`" not in mcp_text:
                    errors.append(f"UNDOCUMENTED_MCP_TOOL: {tool}")

    if args.check_commands and args.repo:
        cmds = extract_bbs_commands(Path(args.repo))
        cmd_page = wiki / "Commands-and-Multiplayer.md"
        if not cmd_page.exists():
            errors.append("MISSING_PAGE: Commands-and-Multiplayer.md")
        else:
            cmd_text = cmd_page.read_text(encoding="utf-8")
            for sub in ("bbs", "mcp", "structures", "morph", "model_block", "morph_entity", "films"):
                if sub in cmds and sub not in cmd_text:
                    errors.append(f"UNDOCUMENTED_COMMAND: {sub}")

    if errors:
        for err in errors:
            print(err)
        print(f"FAILED: {len(errors)} issue(s)")
        return 1
    print(f"PASS: {len(md_files)} markdown file(s) verified")
    return 0


if __name__ == "__main__":
    sys.exit(main())
```

- [ ] **Step 3: Run verifier RED test (expect failure before `Home.md` exists)**

Run: `python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki --expected-pages Home`
Expected: Exit code `1` with `MISSING_PAGE: Home.md`.

- [ ] **Step 4: Convert official BBS Orbit brand lockups to `.webp` via `ffmpeg`**

Run:
```bash
ffmpeg -y -i docs/assets/bbs-orbit-lockup-dark.png -c:v libwebp -lossless 1 ../Project-Orbit.wiki/media/brand/lockup-dark.webp
ffmpeg -y -i docs/assets/bbs-orbit-lockup-light.png -c:v libwebp -lossless 1 ../Project-Orbit.wiki/media/brand/lockup-light.webp
```
Expected: Both `media/brand/lockup-dark.webp` and `media/brand/lockup-light.webp` exist and pass `verify_wiki.py` WebP header & size checks.

- [ ] **Step 5: Verify brand assets pass verifier and commit scaffold in wiki staging repo**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki
git -C ../Project-Orbit.wiki add .gitignore media/brand/lockup-dark.webp media/brand/lockup-light.webp
git -C ../Project-Orbit.wiki commit -m "chore(wiki): initialize wiki scaffold and brand WebP lockups"
```
Expected: `PASS: 0 markdown file(s) verified` and clean commit in `../Project-Orbit.wiki`.

---

### Task 2: Stage Clean Demo Assets from PrismLauncher `BBS L` and Verify Live Capture Pipeline

**Files:**
- Stage (untracked dev runtime only): `run/saves/`, `run/config/bbs/assets/models/`, `run/config/bbs/assets/structures/`
- Smoke scratch (temporary): `/tmp/bbs-wiki-raw/smoke.png`, `/tmp/bbs-wiki-raw/smoke-annotated.webp`, `/tmp/bbs-wiki-raw/smoke-anim.webp`

**Interfaces:**
- Consumes: PrismLauncher `BBS L` instance (`minecraft/saves/`, `minecraft/config/bbs/assets/`), `./gradlew runClient`, `glovebox` MCP, BBS Orbit embedded MCP (`McpServer`), `photocraft` MCP, `ffmpeg`.
- Produces: Running `glovebox` X11 instance (`1280x720`) hosting live BBS Orbit `runClient` with verified embedded MCP endpoint + proven Photocraft `.webp` annotation and `ffmpeg` `libwebp_anim` commands.

- [ ] **Step 1: Inspect and cherry-pick clean demo assets from `BBS L` into untracked `run/`**

Inspect `BBS L/minecraft/config/bbs/assets/models` and `BBS L/minecraft/saves` first; copy ONLY clean generic demo world (e.g., `BUILDING WITH SAUSAGE - TUTORIAL WORLD` or `PholonCity v12`) and clean generic models/structures into `run/saves/` and `run/config/bbs/assets/`. Explicitly skip personal images (`SUBSCRIBE*.png`, personal chat PNGs, unrelated meme assets). Verify `git status --short` in `Project-Orbit` remains completely empty (confirming `run/` is gitignored).

- [ ] **Step 2: Launch `./gradlew runClient` inside a dedicated `1280x720` `glovebox` instance**

Use `glovebox` MCP `launch_app` (size `1280x720`) to start `./gradlew runClient` from the workspace root; monitor startup via `wait_for_stable` + `screenshot` until Minecraft title screen loads, then enter the staged demo world.

- [ ] **Step 3: Enable & smoke-test BBS Orbit embedded localhost MCP server**

Check `run/config/bbs/settings/bbs.json` or live BBS Settings UI to confirm embedded MCP port/token; verify `curl` JSON-RPC `initialize` / `tools/list` returns live tools from the running client.

- [ ] **Step 4: Smoke-test Photocraft annotation + `.webp` export**

Capture one raw screenshot via `glovebox` to `/tmp/bbs-wiki-raw/smoke.png`. Open in `photocraft` (`doc_open`), test `image.crop`, add a DaVinci Yellow arrow (`shape.create` `kind: "line"`, `arrowEnd: true`, `fill: "#F5C443"`, `stroke: {"width": 2, "color": "#14171F", "align": "outside"}`), add a Studio Blue numbered badge (`shape.create` `kind: "ellipse"`, `fill: "#1E4799"`, `stroke: {"width": 2, "color": "#FFFFFF"}` + `type.create` `"1"` `#FFFFFF`), export via `doc_save` to `/tmp/bbs-wiki-raw/smoke-annotated.webp` (`quality: 90`), and verify RIFF/WEBP header and file size `<= 600 KB`.

- [ ] **Step 5: Smoke-test `ffmpeg` `libwebp_anim` conversion**

Create a 2-second test render from BBS Orbit or sequential frames and run:
```bash
ffmpeg -y -i /tmp/bbs-wiki-raw/smoke.mp4 \
  -vf "fps=18,scale=854:-1:flags=lanczos" \
  -vcodec libwebp_anim -lossless 0 -compression_level 5 -q:v 72 -loop 0 -an \
  /tmp/bbs-wiki-raw/smoke-anim.webp
```
Expected: Valid animated WebP (`ANIM` chunk present) under 2.5 MB.

---

### Task 3: Phase 1 Track 1 — Chrome, Install, Dashboard & Shortcuts/Files Reference

**Files:**
- Create: `../Project-Orbit.wiki/Home.md`
- Create: `../Project-Orbit.wiki/_Sidebar.md`
- Create: `../Project-Orbit.wiki/_Footer.md`
- Create: `../Project-Orbit.wiki/Installation-and-Compatibility.md`
- Create: `../Project-Orbit.wiki/Dashboard-and-Controls.md`
- Create: `../Project-Orbit.wiki/Shortcuts-and-File-Reference.md`
- Create: `../Project-Orbit.wiki/media/dashboard/dashboard-landing.webp`
- Create: `../Project-Orbit.wiki/media/dashboard/dashboard-top-bar.webp`
- Create: `../Project-Orbit.wiki/media/dashboard/gizmo-orbit-controls.webp`
- Create: `../Project-Orbit.wiki/media/dashboard/settings-utility-overlays.webp`

**Interfaces:**
- Consumes: `src/client/java/mchorse/bbs_mod/ui/dashboard/UIDashboard.java`, `src/client/java/mchorse/bbs_mod/ui/Keys.java`, `src/client/resources/assets/bbs/assets/strings/en_us.json`, `src/main/java/mchorse/bbs_mod/BBSSettings.java`, `src/main/java/mchorse/bbs_mod/physics/BBSPhysicsSettings.java`, `build.gradle`, `gradle.properties`, `fabric.mod.json`.
- Produces: Complete wiki chrome (`_Sidebar.md`, `_Footer.md`, `Home.md`) plus Setup, Dashboard, and Shortcuts/Files pages with 4 Photocraft-annotated `.webp` visuals.

- [ ] **Step 1: Extract ground truth for panels, keybinds, settings, and version matrix**

Read `Keys.java`, `UIDashboard.java`, `BBSSettings.java`, `BBSPhysicsSettings.java`, `gradle.properties`, and `fabric.mod.json` via `codebase-memory` / `batch_search` / ranged `read_file`.

- [ ] **Step 2: Capture & Photocraft-annotate 4 Dashboard `.webp` screenshots**

In the live `glovebox` `runClient` session, capture:
1. Dashboard landing screen + 7 top-bar tabs -> annotate numbered zones (1–7 panels, settings, selectors, utility) -> `media/dashboard/dashboard-landing.webp`.
2. Cropped panel top bar & action bar -> arrow/circle callouts -> `media/dashboard/dashboard-top-bar.webp`.
3. Viewport Transform Gizmo + Orbit/Flight camera HUD -> `media/dashboard/gizmo-orbit-controls.webp`.
4. Settings & Utility overlays -> `media/dashboard/settings-utility-overlays.webp`.

- [ ] **Step 3: Author `Home.md`, `_Sidebar.md`, `_Footer.md`, `Installation-and-Compatibility.md`, `Dashboard-and-Controls.md`, `Shortcuts-and-File-Reference.md`**

Include `<picture>` dark/light brand lockups on `Home.md`, complete 5-track navigation in `_Sidebar.md`, verified compatibility tables, full `config/bbs/` folder map, and complete categorized keyboard shortcut tables.

- [ ] **Step 4: Run verification & commit**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki \
  --expected-pages Home,_Sidebar,_Footer,Installation-and-Compatibility,Dashboard-and-Controls,Shortcuts-and-File-Reference
git -C ../Project-Orbit.wiki add Home.md _Sidebar.md _Footer.md Installation-and-Compatibility.md Dashboard-and-Controls.md Shortcuts-and-File-Reference.md media/dashboard/
git -C ../Project-Orbit.wiki commit -m "docs(wiki): add chrome, setup, dashboard, and shortcuts reference"
```
Note: Links in `_Sidebar.md` to not-yet-written Phase 1/2/3 pages are validated cleanly once all pages exist (or add stub-free progressive sidebar entries / pass full check after all pages land — keep `_Sidebar.md` listing only existing pages per commit OR create full `_Sidebar.md` in Task 8 and keep live-valid `_Sidebar.md` at every commit so `verify_wiki.py` passes with 0 broken links on EVERY single commit!). **Rule:** Update `_Sidebar.md` incrementally with each task's new pages so `verify_wiki.py` ALWAYS exits `0` at every commit.

---

### Task 4: Phase 1 Track 2A — Film Timeline, Camera Clips & Screen VFX

**Files:**
- Create: `../Project-Orbit.wiki/Film-and-Timeline-Editor.md`
- Create: `../Project-Orbit.wiki/Camera-Clips-and-Converters.md`
- Create: `../Project-Orbit.wiki/Screen-VFX-and-Post-Processing.md`
- Modify: `../Project-Orbit.wiki/_Sidebar.md`
- Create: `../Project-Orbit.wiki/media/film/film-editor-zones.webp`
- Create: `../Project-Orbit.wiki/media/film/dope-sheet-graph-anchors.webp`
- Create: `../Project-Orbit.wiki/media/film/motion-path-stencil.webp`
- Create: `../Project-Orbit.wiki/media/film/timeline-scrub-motion-path.webp` (animated)
- Create: `../Project-Orbit.wiki/media/camera/camera-clips-inspector.webp`
- Create: `../Project-Orbit.wiki/media/camera/camera-modifiers-stack.webp`
- Create: `../Project-Orbit.wiki/media/vfx/screen-vfx-stack.webp`
- Create: `../Project-Orbit.wiki/media/vfx/camera-path-color-grade.webp` (animated)

**Interfaces:**
- Consumes: `src/main/java/mchorse/bbs_mod/camera/clips/**`, `src/client/java/mchorse/bbs_mod/ui/film/**`, `src/client/java/mchorse/bbs_mod/film/lod/**`, `src/client/java/mchorse/bbs_mod/film/perf/**`.
- Produces: Complete reference pages for Film/Timeline, Camera Clips & Converters, and Screen VFX with 6 static `.webp` and 2 animated `.webp` demos.

- [ ] **Step 1: Inventory all Film, Camera, Converter, and Screen VFX classes & fields**

Inspect `camera/clips/overwrite/`, `camera/clips/modifiers/` (all 13 modifiers), `camera/clips/converters/`, `camera/clips/misc/`, `camera/clips/screen/`, `ui/film/controller/`, `film/lod/`, and `film/perf/`.

- [ ] **Step 2: Stage demo film via embedded MCP, capture screenshots & direct video render**

Stage a multi-clip film (Dolly + Path + ProceduralShake + ColorClip/LensOptics/Letterbox) in the staged world via embedded MCP. Capture UI panels via `glovebox`, annotate all 6 static screenshots in `photocraft` to `.webp`, and render + encode `timeline-scrub-motion-path.webp` and `camera-path-color-grade.webp` via `ffmpeg -c:v libwebp_anim`.

- [ ] **Step 3: Author all 3 Markdown pages and update `_Sidebar.md`**

Document every overwrite clip, converter, modifier clip, media clip, Iris `ShaderCurvePicker`, screen post-FX clip, interpolation/anchor mode, Motion Path, Undo History, LOD, and `PerfPolicy`.

- [ ] **Step 4: Run verification & commit**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki \
  --expected-pages Film-and-Timeline-Editor,Camera-Clips-and-Converters,Screen-VFX-and-Post-Processing
git -C ../Project-Orbit.wiki add _Sidebar.md Film-and-Timeline-Editor.md Camera-Clips-and-Converters.md Screen-VFX-and-Post-Processing.md media/film/ media/camera/ media/vfx/
git -C ../Project-Orbit.wiki commit -m "docs(wiki): add film timeline, camera clips, and screen VFX docs"
```
Expected: `PASS` with 0 errors.

---

### Task 5: Phase 1 Track 2B — Actor Replays, Forms & Audio/Video Export

**Files:**
- Create: `../Project-Orbit.wiki/Actor-Replays-Recording-and-Actions.md`
- Create: `../Project-Orbit.wiki/Forms-and-Body-Parts.md`
- Create: `../Project-Orbit.wiki/Audio-and-Video-Export.md`
- Modify: `../Project-Orbit.wiki/_Sidebar.md`
- Create: `../Project-Orbit.wiki/media/replays/replays-list-actions.webp`
- Create: `../Project-Orbit.wiki/media/replays/onion-skin-batch-tools.webp`
- Create: `../Project-Orbit.wiki/media/replays/replay-actions-onion-skin.webp` (animated)
- Create: `../Project-Orbit.wiki/media/forms/forms-picker-types.webp`
- Create: `../Project-Orbit.wiki/media/forms/body-parts-hierarchy.webp`
- Create: `../Project-Orbit.wiki/media/forms/forms-bodyparts-animation.webp` (animated)
- Create: `../Project-Orbit.wiki/media/audio-export/audio-editor-waveform.webp`
- Create: `../Project-Orbit.wiki/media/audio-export/video-export-settings.webp`

**Interfaces:**
- Consumes: `src/main/java/mchorse/bbs_mod/actions/types/**`, `src/main/java/mchorse/bbs_mod/forms/forms/**`, `src/client/java/mchorse/bbs_mod/ui/film/replays/**`, `src/client/java/mchorse/bbs_mod/importers/types/**`, `src/client/java/mchorse/bbs_mod/video/**`.
- Produces: Complete Phase 1 wiki set (10 content pages + chrome, 16 static `.webp`, 4 animated `.webp`).

- [ ] **Step 1: Inventory Replays, Actions, Forms, Importers & Video Export code**

Verify all action clip types, all 16+ Form classes, `BodyPartManager`, material/pose visibility, audio importers, and FFmpeg video export options.

- [ ] **Step 2: Capture & Photocraft-annotate 6 static `.webp` + encode 2 animated `.webp` clips**

Capture Replay panel, onion skin/batch overlay, Form picker, BodyPart tree, Audio Editor, Video Export dialog; annotate in `photocraft`; render & encode `replay-actions-onion-skin.webp` and `forms-bodyparts-animation.webp`.

- [ ] **Step 3: Author all 3 pages and update `_Sidebar.md`**

- [ ] **Step 4: Run Phase 1 verification & commit**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki \
  --expected-pages Home,_Sidebar,_Footer,Installation-and-Compatibility,Dashboard-and-Controls,Film-and-Timeline-Editor,Camera-Clips-and-Converters,Screen-VFX-and-Post-Processing,Actor-Replays-Recording-and-Actions,Forms-and-Body-Parts,Audio-and-Video-Export,Shortcuts-and-File-Reference
git -C ../Project-Orbit.wiki add _Sidebar.md Actor-Replays-Recording-and-Actions.md Forms-and-Body-Parts.md Audio-and-Video-Export.md media/replays/ media/forms/ media/audio-export/
git -C ../Project-Orbit.wiki commit -m "docs(wiki): complete Phase 1 core filmmaking reference"
```
Expected: `PASS` across all Phase 1 pages and media.

---

### Task 6: Phase 2 Track 3 — Built-In Studio Editors, In-World Items & Commands

**Files:**
- Create: `../Project-Orbit.wiki/Model-Editor-Rigging-and-IK.md`
- Create: `../Project-Orbit.wiki/Texture-Manager-and-Pixel-Editor.md`
- Create: `../Project-Orbit.wiki/Particle-Editor.md`
- Create: `../Project-Orbit.wiki/Morphing-Model-Blocks-and-Tools.md`
- Create: `../Project-Orbit.wiki/Commands-and-Multiplayer.md`
- Modify: `../Project-Orbit.wiki/_Sidebar.md`
- Create: `../Project-Orbit.wiki/media/model-editor/model-editor-workspace.webp`
- Create: `../Project-Orbit.wiki/media/model-editor/ik-constraints-panel.webp`
- Create: `../Project-Orbit.wiki/media/model-editor/model-editor-ik-posing.webp` (animated)
- Create: `../Project-Orbit.wiki/media/textures/texture-manager-layers.webp`
- Create: `../Project-Orbit.wiki/media/textures/texture-frames-macro.webp`
- Create: `../Project-Orbit.wiki/media/particles/particle-scheme-editor.webp`
- Create: `../Project-Orbit.wiki/media/tools/morphing-panel.webp`
- Create: `../Project-Orbit.wiki/media/tools/model-block-editor.webp`
- Create: `../Project-Orbit.wiki/media/tools/gun-item-selectors.webp`

**Interfaces:**
- Consumes: `src/main/java/mchorse/bbs_mod/cubic/**`, `src/main/java/mchorse/bbs_mod/bobj/**`, `src/client/java/mchorse/bbs_mod/ui/dashboard/textures/**`, `src/client/java/mchorse/bbs_mod/particles/**`, `src/main/java/mchorse/bbs_mod/blocks/**`, `src/main/java/mchorse/bbs_mod/items/**`, `src/main/java/mchorse/bbs_mod/BBSCommands.java`, `src/main/java/mchorse/bbs_mod/network/ServerNetwork.java`.
- Produces: Complete Track 3 reference (5 pages, 8 static `.webp`, 1 animated `.webp`), verified against `BBSCommands.java`.

- [ ] **Step 1: Inventory Model/Texture/Particle editors, Model Blocks, Gun Item, Selectors, and `/bbs` commands**

- [ ] **Step 2: Capture & Photocraft-annotate 8 static `.webp` + encode `model-editor-ik-posing.webp`**

- [ ] **Step 3: Author all 5 pages and update `_Sidebar.md`**

- [ ] **Step 4: Run verification (including `--check-commands`) & commit**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki \
  --repo . --check-commands \
  --expected-pages Model-Editor-Rigging-and-IK,Texture-Manager-and-Pixel-Editor,Particle-Editor,Morphing-Model-Blocks-and-Tools,Commands-and-Multiplayer
git -C ../Project-Orbit.wiki add _Sidebar.md Model-Editor-Rigging-and-IK.md Texture-Manager-and-Pixel-Editor.md Particle-Editor.md Morphing-Model-Blocks-and-Tools.md Commands-and-Multiplayer.md media/model-editor/ media/textures/ media/particles/ media/tools/
git -C ../Project-Orbit.wiki commit -m "docs(wiki): add studio editors, in-world tools, and commands reference"
```
Expected: `PASS` with every `/bbs` command sub-tree verified.

---

### Task 7: Phase 2 Track 4 — BBS Orbit Signature Systems (Physics, LezyLight, POV & Dual Preview)

**Files:**
- Create: `../Project-Orbit.wiki/Physics-Engine.md`
- Create: `../Project-Orbit.wiki/LezyLight-and-Shaders.md`
- Create: `../Project-Orbit.wiki/POV-System.md`
- Modify: `../Project-Orbit.wiki/Film-and-Timeline-Editor.md` (embed Dual Preview static + animated `.webp`)
- Modify: `../Project-Orbit.wiki/_Sidebar.md`
- Create: `../Project-Orbit.wiki/media/film/dual-preview-split.webp`
- Create: `../Project-Orbit.wiki/media/film/dual-preview-switch.webp` (animated)
- Create: `../Project-Orbit.wiki/media/physics/physics-panel-cachebar.webp`
- Create: `../Project-Orbit.wiki/media/physics/ragdoll-cloth-destruction.webp`
- Create: `../Project-Orbit.wiki/media/physics/physics-rigid-ragdoll-destruction.webp` (animated)
- Create: `../Project-Orbit.wiki/media/physics/physics-cloth-balloon-chain.webp` (animated)
- Create: `../Project-Orbit.wiki/media/lezylight/lezylight-forms-controls.webp`
- Create: `../Project-Orbit.wiki/media/lezylight/lezylight-air-barn-toon.webp`
- Create: `../Project-Orbit.wiki/media/lezylight/lezylight-spot-volumetric.webp` (animated)
- Create: `../Project-Orbit.wiki/media/pov/pov-clip-cutaway-stack.webp`
- Create: `../Project-Orbit.wiki/media/pov/pov-hud-gui-actions.webp`
- Create: `../Project-Orbit.wiki/media/pov/pov-cutaway-hands-hud.webp` (animated)

**Interfaces:**
- Consumes: `src/main/java/mchorse/bbs_mod/physics/**`, `src/client/java/mchorse/bbs_mod/physics/**`, `src/main/java/mchorse/bbs_mod/lezylight/**`, `src/main/java/mchorse/bbs_mod/forms/forms/lights/**`, `src/client/java/mchorse/bbs_mod/lezylight/**`, `src/main/java/mchorse/bbs_mod/pov/**`, `src/client/java/mchorse/bbs_mod/pov/**`.
- Produces: Complete Track 4 reference (3 pages + Dual Preview media, 7+ static `.webp`, 5 animated `.webp`).

- [ ] **Step 1: Inventory Physics, LezyLight, POV, and Dual Preview source ground truth**

Verify all Jolt rig types, `PhysicsBake` & `CacheBar`, `LightForm` variants & structs (`LightAir`, `LightBarn`, `LightStyle`, `LightToon`), Iris `.lezypatch` SSBO bindings (`5`, `8`), `PovCameraClips` cutaway rules, and all 10 `PovActionClip` variants.

- [ ] **Step 2: Stage Physics, LezyLight, POV & Dual Preview scenes and capture all visuals**

Capture UI panels via `glovebox`, annotate in `photocraft` to `.webp`, and render/encode all 5 animated `.webp` clips via `ffmpeg -c:v libwebp_anim`. Label native dev `runClient` LezyLight captures accurately (and label any Iris `.lezypatch` comparison explicitly if captured from an Iris-enabled runtime).

- [ ] **Step 3: Author `Physics-Engine.md`, `LezyLight-and-Shaders.md`, `POV-System.md`, update `Film-and-Timeline-Editor.md` & `_Sidebar.md`**

- [ ] **Step 4: Run Phase 2 verification & commit**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki \
  --expected-pages Physics-Engine,LezyLight-and-Shaders,POV-System,Film-and-Timeline-Editor
git -C ../Project-Orbit.wiki add _Sidebar.md Film-and-Timeline-Editor.md Physics-Engine.md LezyLight-and-Shaders.md POV-System.md media/film/ media/physics/ media/lezylight/ media/pov/
git -C ../Project-Orbit.wiki commit -m "docs(wiki): add Physics, LezyLight, POV, and Dual Preview docs"
```
Expected: `PASS` across all Phase 1 + Phase 2 pages and WebPs.

---

### Task 8: Phase 3 Track 5 — Embedded MCP (93 Tools), Architecture, Addons, Contributing & Troubleshooting

**Files:**
- Create: `../Project-Orbit.wiki/Embedded-MCP-Server.md`
- Create: `../Project-Orbit.wiki/Architecture-Overview.md`
- Create: `../Project-Orbit.wiki/Addon-Development.md`
- Create: `../Project-Orbit.wiki/Contributing-and-Testing.md`
- Create: `../Project-Orbit.wiki/Troubleshooting-and-FAQ.md`
- Modify: `../Project-Orbit.wiki/_Sidebar.md`
- Create: `../Project-Orbit.wiki/media/mcp/mcp-settings-server.webp`
- Create: `../Project-Orbit.wiki/media/mcp/mcp-harness-installer.webp`

**Interfaces:**
- Consumes: `src/main/java/mchorse/bbs_mod/mcp/**`, `src/client/java/mchorse/bbs_mod/mcp/**`, `docs/ARCHITECTURE.md`, `ADDONS.md`, `CONTRIBUTING.md`, `docs/GETTING_STARTED.md`, `AGENTS.md`, `api/bbs-api.txt`.
- Produces: Complete Track 5 reference with all 93 MCP tools programmatically verified against Java source + GitHub-native Mermaid diagrams + 2 Photocraft-annotated `.webp` visuals.

- [ ] **Step 1: Programmatically extract all 93 MCP tool names, parameters, and categories**

Inspect all tool classes under `src/main/java/mchorse/bbs_mod/mcp/tools/` and `src/client/java/mchorse/bbs_mod/mcp/tools/` so every single registered tool is listed accurately with category, side (`common`/`server`/`client`), and purpose.

- [ ] **Step 2: Capture & Photocraft-annotate MCP UI screenshots**

Capture MCP server settings and `McpHarnessInstaller` overlay in `glovebox`, annotate in `photocraft` to `media/mcp/mcp-settings-server.webp` and `media/mcp/mcp-harness-installer.webp`.

- [ ] **Step 3: Author all 5 Track 5 pages with Mermaid diagrams and canonical repo links; finalize `_Sidebar.md`**

Include GitHub-compatible `mermaid` flowcharts/sequence diagrams (quoting labels with parentheses/brackets) in `Architecture-Overview.md` and `Embedded-MCP-Server.md`. Link directly to `docs/ARCHITECTURE.md`, `ADDONS.md`, `CONTRIBUTING.md`, and `docs/addon-template/` in `NotLeji/Project-Orbit`.

- [ ] **Step 4: Run full Track 5 verification (including `--check-mcp`) & commit**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki \
  --repo . --check-mcp --check-commands \
  --expected-pages Embedded-MCP-Server,Architecture-Overview,Addon-Development,Contributing-and-Testing,Troubleshooting-and-FAQ
git -C ../Project-Orbit.wiki add _Sidebar.md Embedded-MCP-Server.md Architecture-Overview.md Addon-Development.md Contributing-and-Testing.md Troubleshooting-and-FAQ.md media/mcp/
git -C ../Project-Orbit.wiki commit -m "docs(wiki): add MCP 93-tool reference, architecture, addons, and FAQ"
```
Expected: `PASS` with 93/93 MCP tools verified.

---

### Task 9: Final Whole-Wiki Audit, Runtime Cleanup & GitHub Wiki Publish

**Files:**
- Verify: All 23 pages + `_Sidebar.md` + `_Footer.md` + `media/**/*.webp` in `../Project-Orbit.wiki/`
- Clean: Close `glovebox` instance, delete `/tmp/bbs-wiki-raw/`

**Interfaces:**
- Consumes: Complete `../Project-Orbit.wiki/` repository and remote `https://github.com/NotLeji/Project-Orbit.wiki.git`.
- Produces: Clean audited wiki repository pushed to `NotLeji/Project-Orbit.wiki.git` (gated on GitHub Wiki seed page initialization).

- [ ] **Step 1: Close `glovebox` instance and clean scratch files**

Close the launched `glovebox` instance (`close_instance`) and remove `/tmp/bbs-wiki-raw/`.

- [ ] **Step 2: Run full end-to-end verification across all 23 pages + chrome**

Run:
```bash
python3 ../Project-Orbit.wiki/.tools/verify_wiki.py --wiki ../Project-Orbit.wiki \
  --repo . --check-mcp --check-commands \
  --expected-pages Home,_Sidebar,_Footer,Installation-and-Compatibility,Dashboard-and-Controls,Film-and-Timeline-Editor,Camera-Clips-and-Converters,Screen-VFX-and-Post-Processing,Actor-Replays-Recording-and-Actions,Forms-and-Body-Parts,Audio-and-Video-Export,Model-Editor-Rigging-and-IK,Texture-Manager-and-Pixel-Editor,Particle-Editor,Morphing-Model-Blocks-and-Tools,Commands-and-Multiplayer,Physics-Engine,LezyLight-and-Shaders,POV-System,Embedded-MCP-Server,Architecture-Overview,Addon-Development,Contributing-and-Testing,Troubleshooting-and-FAQ,Shortcuts-and-File-Reference
```
Expected: `PASS: 25 markdown file(s) verified` (23 pages + `_Sidebar.md` + `_Footer.md`), 0 broken links, 0 non-WebP media, 0 over-budget WebPs, 0 privacy hits, 93/93 MCP tools, all `/bbs` commands verified.

- [ ] **Step 3: Confirm `Project-Orbit` repo hygiene**

Run: `git status --short` in `Project-Orbit` root.
Expected: Completely clean working tree (zero wiki files, zero `run/` assets tracked).

- [ ] **Step 4: Push to `NotLeji/Project-Orbit.wiki.git` (or prompt user if seed page uninitialized)**

Check `git ls-remote https://github.com/NotLeji/Project-Orbit.wiki.git`:
- If remote exists: attach `origin`, merge/rebase or force-update after confirming with user, and `git push origin master`.
- If remote still returns `Repository not found`: stop at the publishing gate and ask the user to create 1 seed page in `NotLeji/Project-Orbit` -> Wiki tab, then push immediately upon confirmation.
