# 3D Model Editor Authoring & Studio Preview (`bbs_model`)

Direct Blockbench-style 3D modeling inside BBS Orbit via **`bbs_model`** (native `.bbs.json` + `config.json` + PNG textures with instant live hot-reload across `UIModelEditorPanel`, `UIFilmPanel`, and `McpWorkspace`).

## 1. Recommended Modeling Workflow

1. **Create (or convert) editable model:**
   - New model: `bbs_model(action="create", id="my_prop", textureWidth=64, textureHeight=64, empty=true)`
   - Existing `.geo.json` / cubic model: `bbs_model(action="convert_editable", model="source_key", targetModel="my_fork")`
2. **Build geometry in one atomic call (`batch_edit`):**
   - Pack `{"op": "bone_add", ...}`, `{"op": "cube_add", ...}`, `cube_duplicate` (supports `mirrorX: true` for symmetry), `mesh_add`, `uv_auto_pack`, and `anim_create`/`anim_set_keyframe` into ONE `bbs_model(action="batch_edit", model="my_prop", ops=[...])` (each item uses `"op"`, NOT `"action"`).
   - Wrap multi-call authoring sessions in `bbs_session(action="task_begin", label="...")` ... `bbs_session(action="task_end")` for single `Ctrl+Z` undo in `UIModelEditorPanel`.
3. **Texture directly onto UVs:**
   - Optional layout check: `bbs_model(action="texture_export_uv_template", model="my_prop")` returns a color-coded UV PNG.
   - Paint cleanly per bone/cube/face: `bbs_model(action="texture_create", model="my_prop", clear=true, bgColor="#00000000", fills=[{"bone":"blade","color":"#FFCFD8DC"},{"bone":"handle","color":"#FF5D4037"}], rects=[...], pixels=[...])` (or pass `base64Png`). Automatically hot-reloads in `TextureManager` and `ModelManager`.
4. **Visually inspect in isolated studio viewport:**
   - `bbs_model(action="preview", model="my_prop", angle="sheet", showPivots=true, showWireframe=true)` renders a 2x2 studio sheet (`front`, `three_quarter`, `right`, `top`) completely independent of world chunks or player distance.
   - For AI models without native image vision (or frame-by-frame animation checks), pass `format="text"|"ascii"|"emoji"|"hybrid"` with optional `cols`/`rows` and `ticks=[0, 10, 20]` (up to 16 ticks) for pure-CPU posed bone coordinates and ASCII/Emoji geometry projection.
   - For Form + BodyPart tuning on a replay, use `bbs_form(action="preview", replayIndex=0, angle="sheet", focusBone="right_arm", showPivots=true)` (or `bbs_render(action="form_preview"|"model_preview")`).
5. **Use in film:**
   - Attach directly to a replay via `bbs_form(action="set", model="my_prop")` or `bbs_form(action="part_add", formType="bbs:model", model="my_prop", bone="right_arm")`.

## 2. Actions Reference (`bbs_model`)

| Category | Actions | Key Parameters |
|---|---|---|
| Lifecycle | `list`, `inspect`, `create`, `open`, `save`, `duplicate`, `delete`, `reload`, `convert_editable` | `model`/`id`, `sourceModel`, `targetModel`, `textureWidth`, `textureHeight`, `empty`, `openUi` |
| Bones | `bone_add`, `bone_set`, `bone_remove`, `bone_reparent` | `bone`, `parent`, `pivot: [x,y,z]`, `rotate: [rx,ry,rz]`, `rename`, `pivotOnly`, `centerPivot`, `scaleBranch: [sx,sy,sz]`, `keepChildren`, `index` |
| Cubes & Meshes | `cube_add`, `cube_set`, `cube_remove`, `cube_duplicate`, `mesh_add`, `mesh_remove`, `batch_edit` | `bone`, `cubeIndex`/`cubeName`, `origin`/`from: [x,y,z]`, `size: [w,h,d]`, `pivot`, `rotate`, `inflate`, `name`, `material`, `boxUv: [u,v]`, `faces`, `mirror`, `mirrorX`, `offset`, `vertices`, `uvs`, `ops` |
| UVs & Textures | `uv_get`, `uv_set`, `uv_auto_pack`, `texture_export_uv_template`, `texture_create`, `texture_reload` | `boxUv`, `faces` (accepts `front/north`, `back/south`, `right/east`, `left/west`, `top/up`, `bottom/down`), `hiddenFaces`, `padding`, `autoResize`, `filename`, `fills`, `rects`, `pixels`, `base64Png`, `bind` |
| Animations & Config | `anim_list`, `anim_create`, `anim_delete`, `anim_set_keyframe`, `config_get`, `config_set` | `name`, `duration`/`durationTicks`, `bone`, `entries: [{bone?, tick\|time, translate?, rotate?, scale?, interp?}]`, `properties`, `texture`, `anchor`, `uiScale`, `culling`, `procedural` |
| Vision Preview | `preview` | `angle` (`sheet`\|`three_quarter`\|`front`\|`back`\|`left`\|`right`\|`top`\|`bottom`), `focusBone`, `highlightBone`, `highlightCube`, `animation`, `tick`, `ticks` (1..16 for text/ASCII/Emoji anim), `format` (`image`\|`text`\|`ascii`\|`emoji`\|`hybrid`), `cols`, `rows`, `showPivots`, `showWireframe`, `showBounds`, `width`, `height`, `savePath` |

## 3. Coordinate & Unit Rules

- **Model pixels:** 16 pixels = 1 Minecraft block (`1.0` world meter). Standard Steve height is 32 pixels (`y: 0..32`).
- **Rotations:** Euler degrees `[rx, ry, rz]` in ZYX order.
- **Face aliases:** `north`=`front`, `south`=`back`, `east`=`right`, `west`=`left`, `up`=`top`, `down`=`bottom`.
- **BodyPart `bbs_form` tips:** `part_add`/`part_set` apply top-level `transform` to the `BodyPart` only (inner `form.transform` stays identity); `formPath` supports both stable `partId` and 0-based numeric index (e.g. `"0"`); use `bbs_form(action="copy_to", sourceReplayIndex=0, targetIndices=[1,2,3])` to propagate a tuned Form without altering target keyframes.
