# BBS Orbit — Brand & Logo Usage Guidelines

## 1. Identity & Concept
**BBS Orbit** (*Slate Orbit* — Direction B1) combines a modern hinged film clapperboard with a ringed planet inside the slate, signaling filmmaking-first Minecraft cinematics with a cozy, pro-studio feel.

## 2. Colour Specification
| Role | Name | HEX | Usage |
| :--- | :--- | :--- | :--- |
| **Accent / Focus** | DaVinci Yellow | `#F5C443` | Top hinged clapperboard bar + planet inside the orbital ring + `Orbit` wordmark on dark/blue |
| **Structure (Dark/Blue)** | Pure White | `#FFFFFF` | Clapperboard slate frame + tilted orbital ring + `BBS` wordmark on dark/blue |
| **Primary Surface** | Studio Blue | `#1E4799` | Signature rounded-square icon tile (simple of use; WCAG 8.7:1 with White, 5.3:1 with Yellow) |
| **Dark UI Canvas** | Studio Charcoal | `#14171F` | Dark-mode headers, GitHub dark README, presentation surfaces |
| **Light-Mode Structure** | Studio Blue | `#1E4799` | Slate frame & orbital ring on white/light backgrounds (never use white lines on white) |
| **Light-Mode Accent** | Warm Gold | `#B87D0A` | Top clapperbar & planet on white/light backgrounds for crisp readability |

## 3. Typography
- **Primary Typeface:** `Inter Display` (fallback: `Inter`, system sans-serif).
- **Wordmark Hierarchy:** **`BBS`** in **Bold (700)** + **`Orbit`** in **Medium (500)**, tight studio tracking (`-0.02em`).

## 4. Platform-Specific File Guide
- **Modrinth & CurseForge Icon:** Use `png/modrinth-curseforge-icon-512.png` (rounded Studio Blue tile) or `png/discord-curseforge-square-512.png` (full-bleed square when the platform applies its own corner mask).
- **Minecraft ModMenu (`fabric.mod.json`):** Place `png/modmenu-icon-128.png` (or `64.png`) at `assets/bbs_orbit/icon.png`.
- **Prism Launcher / Mod Lists (16–32 px):** Use the optically thickened small-size cut (`svg/bbs-orbit-mark-small.svg` / `png/prism-launcher-icon-64.png`).
- **GitHub README / Modrinth Banner:** Use `svg/bbs-orbit-lockup-horizontal-dark.svg` (or `png/lockup-horizontal-dark.png`) on dark backgrounds, and `bbs-orbit-lockup-horizontal-light.svg` on light backgrounds.
- **Website / Wiki Favicon:** Use `png/favicon.ico`, `png/favicon-32.png`, and `png/apple-touch-icon-180.png`.

## 5. Clear Space, Minimum Size & Rules
- **Clear Space:** Maintain at least `0.25×` icon height on all sides around the mark or lockup.
- **Minimum Size:** Standalone mark ≥ `16 px` (use `small` cut below `24 px`); horizontal lockup ≥ `120 px` wide.
- **Do:** Keep the exact colour assignment (Yellow top bar + Yellow planet, White slate + White orbit ring on Dark/Blue).
- **Don't:** Do not place the White-slate mark directly on a white background, do not stretch or tilt the mark, and do not add neon glows or heavy drop shadows.
