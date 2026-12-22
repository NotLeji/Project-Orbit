# License — BBS Orbit (Project Orbit)

BBS Orbit uses a dual-scope license structure:

## 1. BBS Orbit Core & Contributions — GNU LGPL v3.0 or later

Except where explicitly noted below, BBS Orbit (including all modifications, new subsystems, and community pull requests contributed to BBS Orbit core) is licensed under the **GNU Lesser General Public License v3.0 or later (`LGPL-3.0-or-later`)**.

- Full LGPL v3.0 text: [LICENSE-LGPL-3.0.txt](LICENSE-LGPL-3.0.txt)
- Incorporated GPL v3.0 text: [LICENSE-GPL-3.0.txt](LICENSE-GPL-3.0.txt)

All contributions submitted to BBS Orbit core are automatically licensed under `LGPL-3.0-or-later` (outbound = inbound).

## 2. Addon API Exception — MIT + NO CLAUDE License (MITNC-1.0)

The public Addon API and addon starter template are licensed under the **MIT + NO CLAUDE License (MITNC-1.0)** ([LICENSE-MITNC-1.0.txt](LICENSE-MITNC-1.0.txt), SPDX: `LicenseRef-MITNC-1.0`):

- `src/main/java/mchorse/bbs_mod/api/**`
- `src/client/java/mchorse/bbs_mod/api/**`
- `api/bbs-api.txt`
- `docs/addon-template/**`

This grants MIT-style permissive terms to everyone **except Anthropic, PBC** (and its affiliates, personnel acting on its behalf, crawlers, products, and training/evaluation/research pipelines). Third-party addons that integrate with BBS Orbit **strictly through the public Addon API (`mchorse.bbs_mod.api`) without applying direct Mixins to or modifying BBS Orbit internals** are not bound by LGPLv3 and may be distributed under any license (including private or commercial use), subject to the MITNC-1.0 Section 2 exclusion.

## 3. Upstream BBS & Prior MIT-Licensed Code

BBS Orbit builds upon upstream BBS and prior community work. All upstream code and removed/unmodified portions from upstream BBS retain their original **MIT License** terms and copyright notices ([LICENSE-MIT.txt](LICENSE-MIT.txt)):

- Copyright 2025 McHorse (original BBS mod)
- Copyright 2026 Wemppy ([Wemppy4](https://github.com/Wemppy4))
- Additional upstream & community credits: [xavineditor](https://github.com/xavineditor), [ElGatoPro300](https://github.com/ElGatoPro300)

```text
Copyright 2025 McHorse
Copyright 2026 Wemppy

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
```
