package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationInterpolation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.CubeFace;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelUV;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.resources.Pixels;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure, OpenGL-free 3D model authoring engine backing {@code bbs_model}.
 * Handles bones, cubes, meshes, UV mapping, shelf auto-packing, UV-aligned texture painting,
 * UV template generation, and animation clip authoring.
 */
public final class BbsModelAuthoring
{
    private static final int[] TEMPLATE_PALETTE = new int[] {
        0xFFE57373, 0xFF81C784, 0xFF64B5F6, 0xFFFFD54F,
        0xFFBA68C8, 0xFF4DD0E1, 0xFFFF8A65, 0xFFA1887F,
        0xFF90A4AE, 0xFFDCE775, 0xFFF06292, 0xFF4DB6AC
    };


    public static CubeFace parseFace(String raw)
    {
        if (raw == null || raw.isEmpty())
        {
            throw new IllegalArgumentException("Missing face name");
        }

        String key = raw.trim().toLowerCase(Locale.ROOT);

        return switch (key)
        {
            case "front", "north" -> CubeFace.FRONT;
            case "back", "south" -> CubeFace.BACK;
            case "right", "east" -> CubeFace.RIGHT;
            case "left", "west" -> CubeFace.LEFT;
            case "top", "up" -> CubeFace.TOP;
            case "bottom", "down" -> CubeFace.BOTTOM;
            default -> throw new IllegalArgumentException("Unknown cube face: '" + raw + "' (use front/north, back/south, right/east, left/west, top/up, bottom/down)");
        };
    }


    public static JsonObject inspectModelData(Model model, Animations animations)
    {
        JsonObject out = new JsonObject();
        out.addProperty("textureWidth", model.textureWidth);
        out.addProperty("textureHeight", model.textureHeight);
        out.addProperty("boneCount", model.getOrderedGroups().size());

        JsonArray bones = new JsonArray();

        for (ModelGroup group : model.getOrderedGroups())
        {
            JsonObject g = new JsonObject();
            g.addProperty("id", group.id);
            g.addProperty("parent", group.parent != null ? group.parent.id : "");
            g.add("pivot", vec3Json(group.initial.translate));
            g.add("rotate", vec3Json(group.initial.rotate));

            JsonArray cubes = new JsonArray();

            for (int i = 0; i < group.cubes.size(); i++)
            {
                cubes.add(serializeCube(group.cubes.get(i), i));
            }

            g.add("cubes", cubes);
            g.addProperty("meshCount", group.meshes.size());
            bones.add(g);
        }

        out.add("bones", bones);
        out.add("animations", listAnimations(animations));

        return out;
    }


    public static JsonObject serializeCube(ModelCube cube, int index)
    {
        JsonObject c = new JsonObject();
        c.addProperty("index", index);

        if (cube.name != null && !cube.name.isEmpty())
        {
            c.addProperty("name", cube.name);
        }

        c.add("origin", vec3Json(cube.origin));
        c.add("size", vec3Json(cube.size));
        c.add("pivot", vec3Json(cube.pivot));
        c.add("rotate", vec3Json(cube.rotate));
        c.addProperty("inflate", cube.inflate);

        if (cube.material != null && !cube.material.isEmpty())
        {
            c.addProperty("material", cube.material);
        }

        c.add("uvs", serializeCubeUvs(cube));

        return c;
    }


    public static JsonObject serializeCubeUvs(ModelCube cube)
    {
        JsonObject uvs = new JsonObject();

        for (CubeFace face : CubeFace.values())
        {
            ModelUV uv = cube.getUV(face);

            if (uv != null)
            {
                JsonArray arr = new JsonArray();
                arr.add(uv.origin.x);
                arr.add(uv.origin.y);
                arr.add(uv.origin.x + uv.size.x);
                arr.add(uv.origin.y + uv.size.y);

                if (uv.rotation != 0F)
                {
                    arr.add(uv.rotation);
                }

                uvs.add(face.name().toLowerCase(Locale.ROOT), arr);
            }
        }

        return uvs;
    }


    public static JsonObject addBone(Model model, JsonObject args)
    {
        String name = MinecraftServerTools.requireString(args, "bone").trim();

        if (name.isEmpty())
        {
            throw new IllegalArgumentException("Bone name must not be empty");
        }

        ModelGroup existing = model.getGroup(name);

        if (existing != null)
        {
            String parentName = McpToolHelpers.optionalString(args, "parent", "");
            boolean sameParent = (existing.parent == null && parentName.isEmpty())
                || (existing.parent != null && existing.parent.id.equals(parentName));

            if (sameParent && existing.cubes.isEmpty() && existing.meshes.isEmpty() && existing.children.isEmpty())
            {
                if (hasVec3(args, "pivot"))
                {
                    readVec3(args.getAsJsonArray("pivot"), existing.initial.translate);
                }

                if (hasVec3(args, "rotate"))
                {
                    readVec3(args.getAsJsonArray("rotate"), existing.initial.rotate);
                }

                model.initialize();

                JsonObject out = new JsonObject();
                out.addProperty("bone", existing.id);
                out.addProperty("parent", existing.parent != null ? existing.parent.id : "");
                out.add("pivot", vec3Json(existing.initial.translate));

                return out;
            }

            throw new IllegalArgumentException("Bone already exists: " + name);
        }

        String parentName = McpToolHelpers.optionalString(args, "parent");
        ModelGroup parent = null;

        if (parentName != null && !parentName.isEmpty())
        {
            parent = requireBone(model, parentName);
        }

        ModelGroup group = new ModelGroup(name);

        if (parent != null)
        {
            group.initial.translate.set(parent.initial.translate);
        }

        if (hasVec3(args, "pivot"))
        {
            readVec3(args.getAsJsonArray("pivot"), group.initial.translate);
        }

        if (hasVec3(args, "rotate"))
        {
            readVec3(args.getAsJsonArray("rotate"), group.initial.rotate);
        }

        if (parent != null)
        {
            group.parent = parent;
            parent.children.add(group);
        }
        else
        {
            model.topGroups.add(group);
        }

        model.initialize();

        JsonObject out = new JsonObject();
        out.addProperty("bone", group.id);
        out.addProperty("parent", parent != null ? parent.id : "");
        out.add("pivot", vec3Json(group.initial.translate));

        return out;
    }


    public static JsonObject setBone(Model model, Animations animations, JsonObject args, List<String[]> renames)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        boolean pivotOnly = McpToolHelpers.optionalBool(args, "pivotOnly", true);

        if (hasVec3(args, "pivot"))
        {
            Vector3f nextPivot = readVec3(args.getAsJsonArray("pivot"), new Vector3f());

            if (pivotOnly)
            {
                group.initial.translate.set(nextPivot);
            }
            else
            {
                Vector3f delta = new Vector3f(nextPivot).sub(group.initial.translate);
                model.shiftGroup(group, delta);
            }
        }

        if (McpToolHelpers.optionalBool(args, "centerPivot", false))
        {
            Vector3f min = new Vector3f();
            Vector3f max = new Vector3f();

            if (group.getGeometryBounds(min, max))
            {
                group.initial.translate.set(
                    (min.x + max.x) * 0.5F,
                    (min.y + max.y) * 0.5F,
                    (min.z + max.z) * 0.5F
                );
            }
        }

        if (hasVec3(args, "rotate"))
        {
            readVec3(args.getAsJsonArray("rotate"), group.initial.rotate);
        }

        if (hasVec3(args, "scaleBranch"))
        {
            Vector3f scale = readVec3(args.getAsJsonArray("scaleBranch"), new Vector3f(1F, 1F, 1F));
            scaleSubtree(group, group.initial.translate, scale);
        }

        String rename = McpToolHelpers.optionalString(args, "rename");

        if (rename != null && !rename.isEmpty() && !rename.equals(group.id))
        {
            if (model.getGroup(rename) != null)
            {
                throw new IllegalArgumentException("Target bone name already exists: " + rename);
            }

            String oldId = group.id;
            group.id = rename;

            if (animations != null)
            {
                for (Animation anim : animations.getAll())
                {
                    AnimationPart part = anim.parts.remove(oldId);

                    if (part != null)
                    {
                        anim.parts.put(rename, part);
                    }
                }
            }

            if (renames != null)
            {
                renames.add(new String[] {oldId, rename});
            }
        }

        model.initialize();

        JsonObject out = new JsonObject();
        out.addProperty("bone", group.id);
        out.add("pivot", vec3Json(group.initial.translate));
        out.add("rotate", vec3Json(group.initial.rotate));

        return out;
    }


    public static JsonObject removeBone(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        boolean keepChildren = McpToolHelpers.optionalBool(args, "keepChildren", false);

        List<ModelGroup> siblingList = group.parent != null ? group.parent.children : model.topGroups;
        int idx = siblingList.indexOf(group);
        siblingList.remove(group);

        if (keepChildren)
        {
            int insertAt = Math.max(0, Math.min(idx, siblingList.size()));

            for (ModelGroup child : new ArrayList<>(group.children))
            {
                child.parent = group.parent;
                siblingList.add(insertAt++, child);
            }

            group.children.clear();
        }

        model.initialize();

        JsonObject out = new JsonObject();
        out.addProperty("removed", boneId);
        out.addProperty("boneCount", model.getOrderedGroups().size());

        return out;
    }


    public static JsonObject reparentBone(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        String newParentName = McpToolHelpers.optionalString(args, "parent", "");
        ModelGroup newParent = newParentName.isEmpty() ? null : requireBone(model, newParentName);

        if (newParent != null && isDescendantOrSelf(group, newParent))
        {
            throw new IllegalArgumentException("Cannot reparent bone '" + boneId + "' into itself or its descendant '" + newParentName + "'");
        }

        List<ModelGroup> oldList = group.parent != null ? group.parent.children : model.topGroups;
        oldList.remove(group);

        group.parent = newParent;
        List<ModelGroup> targetList = newParent != null ? newParent.children : model.topGroups;
        int index = McpToolHelpers.hasArg(args, "index")
            ? Math.max(0, Math.min(args.get("index").getAsInt(), targetList.size()))
            : targetList.size();
        targetList.add(index, group);

        model.initialize();

        JsonObject out = new JsonObject();
        out.addProperty("bone", group.id);
        out.addProperty("parent", newParent != null ? newParent.id : "");
        out.addProperty("index", index);

        return out;
    }


    public static JsonObject addCube(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        ModelCube cube = new ModelCube();

        cube.size.set(4F, 4F, 4F);
        cube.origin.set(group.initial.translate.x - 2F, group.initial.translate.y - 2F, group.initial.translate.z - 2F);
        cube.pivot.set(group.initial.translate);
        cube.setupBoxUV(new Vector2f(0F, 0F), McpToolHelpers.optionalBool(args, "mirror", false));

        applyCubeArgs(cube, args, true);
        group.cubes.add(cube);
        cube.generateQuads(model.textureWidth, model.textureHeight);

        int idx = group.cubes.size() - 1;
        JsonObject out = serializeCube(cube, idx);
        out.addProperty("bone", group.id);

        return out;
    }


    public static JsonObject setCube(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        int index = resolveCubeIndex(group, args);
        ModelCube cube = group.cubes.get(index);

        applyCubeArgs(cube, args, false);
        cube.generateQuads(model.textureWidth, model.textureHeight);

        JsonObject out = serializeCube(cube, index);
        out.addProperty("bone", group.id);

        return out;
    }


    public static JsonObject removeCube(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        int index = resolveCubeIndex(group, args);

        group.cubes.remove(index);

        JsonObject out = new JsonObject();
        out.addProperty("bone", group.id);
        out.addProperty("removedIndex", index);
        out.addProperty("remainingCubes", group.cubes.size());

        return out;
    }


    public static JsonObject duplicateCube(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup sourceGroup = requireBone(model, boneId);
        int index = resolveCubeIndex(sourceGroup, args);
        ModelCube source = sourceGroup.cubes.get(index);

        ModelCube copy = new ModelCube();
        copy.fromData(source.toData());

        if (McpToolHelpers.optionalBool(args, "mirrorX", false))
        {
            copy.origin.x = -(copy.origin.x + copy.size.x);
            copy.pivot.x = -copy.pivot.x;
            copy.rotate.y = -copy.rotate.y;
            copy.rotate.z = -copy.rotate.z;
        }

        if (hasVec3(args, "offset"))
        {
            Vector3f offset = readVec3(args.getAsJsonArray("offset"), new Vector3f());
            copy.shift(offset);
        }

        String targetBone = McpToolHelpers.optionalString(args, "targetBone");
        ModelGroup destGroup = (targetBone != null && !targetBone.isEmpty()) ? requireBone(model, targetBone) : sourceGroup;

        if (McpToolHelpers.hasArg(args, "name"))
        {
            copy.name = args.get("name").getAsString();
        }

        destGroup.cubes.add(copy);
        copy.generateQuads(model.textureWidth, model.textureHeight);

        int newIdx = destGroup.cubes.size() - 1;
        JsonObject out = serializeCube(copy, newIdx);
        out.addProperty("bone", destGroup.id);

        return out;
    }


    public static JsonObject addMesh(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        JsonArray verticesArr = BbsAnimationMcpTools.requireArray(args, "vertices");
        JsonArray uvsArr = BbsAnimationMcpTools.requireArray(args, "uvs");

        if (verticesArr.size() < 9 || verticesArr.size() % 9 != 0)
        {
            throw new IllegalArgumentException("vertices must be a flat float array of triangles (multiple of 9 floats)");
        }

        int vertexCount = verticesArr.size() / 3;

        if (uvsArr.size() != vertexCount * 2)
        {
            throw new IllegalArgumentException("uvs length (" + uvsArr.size() + ") must equal vertexCount * 2 (" + (vertexCount * 2) + ")");
        }

        MapType map = new MapType();
        ListType vList = new ListType();
        ListType uList = new ListType();

        for (JsonElement el : verticesArr)
        {
            vList.addFloat(el.getAsFloat());
        }

        for (JsonElement el : uvsArr)
        {
            uList.addFloat(el.getAsFloat());
        }

        map.put("vertices", vList);
        map.put("uvs", uList);

        if (hasVec3(args, "origin"))
        {
            Vector3f o = readVec3(args.getAsJsonArray("origin"), new Vector3f());
            map.put("origin", DataStorageUtils.vector3fToData(o));
        }

        if (hasVec3(args, "rotate"))
        {
            Vector3f r = readVec3(args.getAsJsonArray("rotate"), new Vector3f());
            map.put("rotate", DataStorageUtils.vector3fToData(r));
        }

        if (McpToolHelpers.hasArg(args, "material"))
        {
            map.putString("material", args.get("material").getAsString());
        }

        if (McpToolHelpers.hasArg(args, "alpha"))
        {
            map.putFloat("alpha", args.get("alpha").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "translucent"))
        {
            map.putBool("translucent", args.get("translucent").getAsBoolean());
        }

        ModelMesh mesh = new ModelMesh();
        mesh.fromData(map);
        group.meshes.add(mesh);

        JsonObject out = new JsonObject();
        out.addProperty("bone", group.id);
        out.addProperty("meshIndex", group.meshes.size() - 1);
        out.addProperty("triangles", vertexCount / 3);

        return out;
    }


    public static JsonObject removeMesh(Model model, JsonObject args)
    {
        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        int index = MinecraftServerTools.requireInt(args, "meshIndex");

        if (index < 0 || index >= group.meshes.size())
        {
            throw new IllegalArgumentException("Invalid meshIndex: " + index + " (count=" + group.meshes.size() + ")");
        }

        group.meshes.remove(index);

        JsonObject out = new JsonObject();
        out.addProperty("bone", group.id);
        out.addProperty("removedMeshIndex", index);
        out.addProperty("remainingMeshes", group.meshes.size());

        return out;
    }


    public static JsonObject getUvs(Model model, JsonObject args)
    {
        JsonObject out = new JsonObject();
        out.addProperty("textureWidth", model.textureWidth);
        out.addProperty("textureHeight", model.textureHeight);

        String filterBone = McpToolHelpers.optionalString(args, "bone");
        int filterCube = McpToolHelpers.optionalInt(args, "cubeIndex", -1);
        JsonArray entries = new JsonArray();

        for (ModelGroup group : model.getOrderedGroups())
        {
            if (filterBone != null && !filterBone.isEmpty() && !filterBone.equals(group.id))
            {
                continue;
            }

            for (int i = 0; i < group.cubes.size(); i++)
            {
                if (filterCube >= 0 && filterCube != i)
                {
                    continue;
                }

                ModelCube cube = group.cubes.get(i);
                JsonObject entry = new JsonObject();
                entry.addProperty("bone", group.id);
                entry.addProperty("cubeIndex", i);
                entry.addProperty("name", cube.name == null ? "" : cube.name);
                entry.add("uvs", serializeCubeUvs(cube));
                entries.add(entry);
            }
        }

        out.add("cubes", entries);

        return out;
    }


    public static JsonObject setUv(Model model, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "textureWidth") || McpToolHelpers.hasArg(args, "textureHeight"))
        {
            int w = Math.max(16, Math.min(2048, McpToolHelpers.optionalInt(args, "textureWidth", model.textureWidth)));
            int h = Math.max(16, Math.min(2048, McpToolHelpers.optionalInt(args, "textureHeight", model.textureHeight)));
            model.setTextureSize(w, h);
        }

        if (!McpToolHelpers.hasArg(args, "bone"))
        {
            JsonObject out = new JsonObject();
            out.addProperty("textureWidth", model.textureWidth);
            out.addProperty("textureHeight", model.textureHeight);

            return out;
        }

        String boneId = MinecraftServerTools.requireString(args, "bone");
        ModelGroup group = requireBone(model, boneId);
        int index = resolveCubeIndex(group, args);
        ModelCube cube = group.cubes.get(index);

        applyUvArgs(cube, args);
        cube.generateQuads(model.textureWidth, model.textureHeight);

        JsonObject out = new JsonObject();
        out.addProperty("bone", group.id);
        out.addProperty("cubeIndex", index);
        out.addProperty("textureWidth", model.textureWidth);
        out.addProperty("textureHeight", model.textureHeight);
        out.add("uvs", serializeCubeUvs(cube));

        return out;
    }


    /**
     * Deterministic shelf bin-packer assigning non-overlapping box-UV rectangles to every cube.
     */
    public static JsonObject autoPackUvs(Model model, JsonObject args)
    {
        int padding = Math.max(0, Math.min(8, McpToolHelpers.optionalInt(args, "padding", 1)));
        boolean autoResize = McpToolHelpers.optionalBool(args, "autoResize", true);
        boolean mirror = McpToolHelpers.optionalBool(args, "mirror", false);

        List<PackItem> items = new ArrayList<>();

        for (ModelGroup group : model.getOrderedGroups())
        {
            for (int i = 0; i < group.cubes.size(); i++)
            {
                ModelCube cube = group.cubes.get(i);
                int w = Math.max(1, (int) Math.ceil(Math.abs(cube.size.x)));
                int h = Math.max(1, (int) Math.ceil(Math.abs(cube.size.y)));
                int d = Math.max(1, (int) Math.ceil(Math.abs(cube.size.z)));
                int boxW = 2 * (d + w);
                int boxH = d + h;

                items.add(new PackItem(cube, boxW, boxH));
            }
        }

        items.sort(Comparator.comparingInt((PackItem a) -> a.h).reversed().thenComparingInt((PackItem a) -> -a.w));

        int targetW = Math.max(16, model.textureWidth);
        int targetH = Math.max(16, model.textureHeight);

        for (PackItem item : items)
        {
            while (item.w + padding > targetW && autoResize && targetW < 2048)
            {
                targetW *= 2;
            }
        }

        while (true)
        {
            int curX = 0;
            int curY = 0;
            int shelfH = 0;
            boolean fits = true;

            for (PackItem item : items)
            {
                if (curX > 0 && curX + item.w > targetW)
                {
                    curX = 0;
                    curY += shelfH + padding;
                    shelfH = 0;
                }

                if (curY + item.h > targetH)
                {
                    fits = false;

                    break;
                }

                item.x = curX;
                item.y = curY;
                curX += item.w + padding;
                shelfH = Math.max(shelfH, item.h);
            }

            if (fits || !autoResize || (targetW >= 2048 && targetH >= 2048))
            {
                if (!fits)
                {
                    throw new IllegalStateException("Cubes do not fit into " + targetW + "x" + targetH + " atlas (enable autoResize or increase texture size)");
                }

                break;
            }

            if (targetW <= targetH && targetW < 2048)
            {
                targetW *= 2;
            }
            else if (targetH < 2048)
            {
                targetH *= 2;
            }
        }

        model.textureWidth = targetW;
        model.textureHeight = targetH;

        for (PackItem item : items)
        {
            item.cube.setupBoxUV(new Vector2f(item.x, item.y), mirror);
        }

        model.regenerateQuads();

        JsonObject out = new JsonObject();
        out.addProperty("packedCubes", items.size());
        out.addProperty("textureWidth", targetW);
        out.addProperty("textureHeight", targetH);
        out.addProperty("padding", padding);

        return out;
    }


    public static Pixels renderUvTemplate(Model model)
    {
        int w = Math.max(16, model.textureWidth);
        int h = Math.max(16, model.textureHeight);
        Pixels pixels = Pixels.fromSize(w, h);

        pixels.drawRect(0, 0, w, h, 0xFF1A1D24);

        int colorIndex = 0;

        for (ModelGroup group : model.getOrderedGroups())
        {
            for (ModelCube cube : group.cubes)
            {
                int baseColor = TEMPLATE_PALETTE[colorIndex % TEMPLATE_PALETTE.length];
                colorIndex++;

                for (CubeFace face : CubeFace.values())
                {
                    ModelUV uv = cube.getUV(face);

                    if (uv == null)
                    {
                        continue;
                    }

                    int x1 = clampCoord((int) Math.floor(Math.min(uv.sx(), uv.ex())), w);
                    int y1 = clampCoord((int) Math.floor(Math.min(uv.sy(), uv.ey())), h);
                    int x2 = clampCoord((int) Math.ceil(Math.max(uv.sx(), uv.ex())), w);
                    int y2 = clampCoord((int) Math.ceil(Math.max(uv.sy(), uv.ey())), h);
                    int rw = Math.max(1, x2 - x1);
                    int rh = Math.max(1, y2 - y1);

                    pixels.drawRect(x1, y1, rw, rh, shadeFaceColor(baseColor, face));

                    if (rw >= 3 && rh >= 3)
                    {
                        int border = 0xFF101216;
                        pixels.drawRect(x1, y1, rw, 1, border);
                        pixels.drawRect(x1, y1 + rh - 1, rw, 1, border);
                        pixels.drawRect(x1, y1, 1, rh, border);
                        pixels.drawRect(x1 + rw - 1, y1, 1, rh, border);
                    }
                }
            }
        }

        return pixels;
    }


    public static Pixels paintTexture(Model model, Pixels existing, JsonObject args)
    {
        int w = Math.max(16, Math.min(2048, McpToolHelpers.optionalInt(args, "width", model.textureWidth)));
        int h = Math.max(16, Math.min(2048, McpToolHelpers.optionalInt(args, "height", model.textureHeight)));
        Pixels pixels = (existing != null && existing.width == w && existing.height == h && !McpToolHelpers.optionalBool(args, "clear", false))
            ? existing
            : Pixels.fromSize(w, h);

        if (pixels != existing)
        {
            int bg = McpToolHelpers.hasArg(args, "bgColor") ? parseArgb(args.get("bgColor")) : 0x00000000;
            pixels.drawRect(0, 0, w, h, bg);
        }

        if (args.has("fills") && args.get("fills").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("fills"))
            {
                if (!el.isJsonObject())
                {
                    continue;
                }

                JsonObject fill = el.getAsJsonObject();
                int argb = parseArgb(fill.get("color"));
                String boneFilter = McpToolHelpers.optionalString(fill, "bone");
                int cubeFilter = McpToolHelpers.optionalInt(fill, "cubeIndex", -1);
                String faceFilter = McpToolHelpers.optionalString(fill, "face");
                CubeFace targetFace = (faceFilter != null && !faceFilter.isEmpty()) ? parseFace(faceFilter) : null;

                for (ModelGroup group : model.getOrderedGroups())
                {
                    if (boneFilter != null && !boneFilter.isEmpty() && !boneFilter.equals(group.id))
                    {
                        continue;
                    }

                    for (int i = 0; i < group.cubes.size(); i++)
                    {
                        if (cubeFilter >= 0 && cubeFilter != i)
                        {
                            continue;
                        }

                        paintCubeUv(pixels, group.cubes.get(i), targetFace, argb);
                    }
                }
            }
        }

        if (args.has("rects") && args.get("rects").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("rects"))
            {
                if (!el.isJsonObject())
                {
                    continue;
                }

                JsonObject r = el.getAsJsonObject();
                int rx = McpToolHelpers.optionalInt(r, "x", 0);
                int ry = McpToolHelpers.optionalInt(r, "y", 0);
                int rw = McpToolHelpers.optionalInt(r, "w", 1);
                int rh = McpToolHelpers.optionalInt(r, "h", 1);
                int argb = parseArgb(r.get("color"));

                pixels.drawRect(rx, ry, rw, rh, argb);
            }
        }

        if (args.has("pixels") && args.get("pixels").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("pixels"))
            {
                if (!el.isJsonObject())
                {
                    continue;
                }

                JsonObject p = el.getAsJsonObject();
                int px = MinecraftServerTools.requireInt(p, "x");
                int py = MinecraftServerTools.requireInt(p, "y");

                if (px >= 0 && px < pixels.width && py >= 0 && py < pixels.height)
                {
                    Color c = new Color().set(parseArgb(p.get("color")));
                    pixels.setColor(px, py, c);
                }
            }
        }

        return pixels;
    }


    public static JsonArray listAnimations(Animations animations)
    {
        JsonArray arr = new JsonArray();

        if (animations == null)
        {
            return arr;
        }

        for (Animation anim : animations.getAll())
        {
            JsonObject o = new JsonObject();
            o.addProperty("name", anim.id);
            o.addProperty("duration", anim.getLength());
            o.addProperty("durationTicks", anim.getLengthInTicks());
            o.addProperty("boneCount", anim.parts.size());

            JsonArray bones = new JsonArray();

            for (String bone : anim.parts.keySet())
            {
                bones.add(bone);
            }

            o.add("bones", bones);
            arr.add(o);
        }

        return arr;
    }


    public static JsonObject createAnimation(Animations animations, MolangParser parser, JsonObject args)
    {
        String name = MinecraftServerTools.requireString(args, "name").trim();

        if (name.isEmpty())
        {
            throw new IllegalArgumentException("Animation name must not be empty");
        }

        double duration = McpToolHelpers.hasArg(args, "durationTicks")
            ? args.get("durationTicks").getAsDouble() / 20D
            : McpToolHelpers.optionalDouble(args, "duration", 1D);
        Animation anim = animations.get(name);

        if (anim == null)
        {
            anim = new Animation(name, parser);
            animations.add(anim);
        }

        anim.setLength(Math.max(0.05D, duration));

        JsonObject out = new JsonObject();
        out.addProperty("name", anim.id);
        out.addProperty("duration", anim.getLength());
        out.addProperty("durationTicks", anim.getLengthInTicks());

        return out;
    }


    public static JsonObject deleteAnimation(Animations animations, JsonObject args)
    {
        String name = MinecraftServerTools.requireString(args, "name");
        Animation removed = animations.animations.remove(name);

        if (removed == null)
        {
            throw new IllegalArgumentException("Animation not found: " + name);
        }

        JsonObject out = new JsonObject();
        out.addProperty("deleted", name);
        out.addProperty("remaining", animations.animations.size());

        return out;
    }


    public static JsonObject setAnimationKeyframes(Animations animations, MolangParser parser, JsonObject args)
    {
        String name = MinecraftServerTools.requireString(args, "name");
        Animation anim = animations.get(name);

        if (anim == null)
        {
            anim = new Animation(name, parser);
            anim.setLength(McpToolHelpers.optionalDouble(args, "duration", 1D));
            animations.add(anim);
        }

        String defaultBone = McpToolHelpers.optionalString(args, "bone");
        JsonArray entries = new JsonArray();

        if (args.has("entries") && args.get("entries").isJsonArray())
        {
            entries = args.getAsJsonArray("entries");
        }
        else
        {
            entries.add(args);
        }

        int written = 0;

        for (JsonElement el : entries)
        {
            if (!el.isJsonObject())
            {
                continue;
            }

            JsonObject entry = el.getAsJsonObject();
            String bone = McpToolHelpers.optionalString(entry, "bone", defaultBone);

            if (bone == null || bone.isEmpty())
            {
                throw new IllegalArgumentException("Missing required bone name for animation keyframe");
            }

            float tick = McpToolHelpers.hasArg(entry, "tick")
                ? entry.get("tick").getAsFloat()
                : (float) (McpToolHelpers.optionalDouble(entry, "time", 0D) * 20D);
            IInterp interp = AnimationInterpolation.byName(McpToolHelpers.optionalString(entry, "interp", "linear"));
            AnimationPart part = anim.parts.computeIfAbsent(bone, (k) -> new AnimationPart(parser));

            if (hasVec3(entry, "translate"))
            {
                insertChannelVec(part.x, part.y, part.z, parser, tick, interp, entry.getAsJsonArray("translate"));
                written++;
            }

            if (hasVec3(entry, "rotate"))
            {
                insertChannelVec(part.rx, part.ry, part.rz, parser, tick, interp, entry.getAsJsonArray("rotate"));
                written++;
            }

            if (hasVec3(entry, "scale"))
            {
                insertChannelVec(part.sx, part.sy, part.sz, parser, tick, interp, entry.getAsJsonArray("scale"));
                written++;
            }

            if (tick / 20D > anim.getLength())
            {
                anim.setLength(tick / 20D);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("name", anim.id);
        out.addProperty("duration", anim.getLength());
        out.addProperty("writtenChannels", written);

        return out;
    }


    public static JsonObject applyBatchOps(Model model, Animations animations, MolangParser parser, JsonArray ops, List<String[]> renames)
    {
        JsonArray results = new JsonArray();
        boolean touchedAnimations = false;

        for (int i = 0; i < ops.size(); i++)
        {
            JsonElement el = ops.get(i);

            if (!el.isJsonObject())
            {
                throw new IllegalArgumentException("Batch op at index " + i + " must be a JSON object");
            }

            JsonObject op = el.getAsJsonObject();
            String type = MinecraftServerTools.requireString(op, "op").toLowerCase(Locale.ROOT);
            JsonObject res;

            switch (type)
            {
                case "bone_add" -> res = addBone(model, op);
                case "bone_set" -> res = setBone(model, animations, op, renames);
                case "bone_remove" -> res = removeBone(model, op);
                case "bone_reparent" -> res = reparentBone(model, op);
                case "cube_add" -> res = addCube(model, op);
                case "cube_set" -> res = setCube(model, op);
                case "cube_remove" -> res = removeCube(model, op);
                case "cube_duplicate" -> res = duplicateCube(model, op);
                case "mesh_add" -> res = addMesh(model, op);
                case "mesh_remove" -> res = removeMesh(model, op);
                case "uv_set" -> res = setUv(model, op);
                case "uv_auto_pack" -> res = autoPackUvs(model, op);
                case "anim_create" ->
                {
                    res = createAnimation(animations, parser, op);
                    touchedAnimations = true;
                }
                case "anim_delete" ->
                {
                    res = deleteAnimation(animations, op);
                    touchedAnimations = true;
                }
                case "anim_set_keyframe" ->
                {
                    res = setAnimationKeyframes(animations, parser, op);
                    touchedAnimations = true;
                }
                default -> throw new IllegalArgumentException("Unsupported batch op '" + type + "' at index " + i);
            }

            res.addProperty("op", type);
            results.add(res);
        }

        model.initialize();
        model.regenerateQuads();

        JsonObject out = new JsonObject();
        out.addProperty("applied", results.size());
        out.addProperty("touchedAnimations", touchedAnimations);
        out.add("results", results);

        return out;
    }


    private static void applyCubeArgs(ModelCube cube, JsonObject args, boolean isNew)
    {
        if (McpToolHelpers.hasArg(args, "name"))
        {
            cube.name = args.get("name").getAsString();
        }

        if (hasVec3(args, "from"))
        {
            readVec3(args.getAsJsonArray("from"), cube.origin);
        }
        else if (hasVec3(args, "origin"))
        {
            readVec3(args.getAsJsonArray("origin"), cube.origin);
        }

        if (hasVec3(args, "size"))
        {
            readVec3(args.getAsJsonArray("size"), cube.size);
        }

        if (hasVec3(args, "pivot"))
        {
            readVec3(args.getAsJsonArray("pivot"), cube.pivot);
        }
        else if (isNew && (hasVec3(args, "from") || hasVec3(args, "origin")))
        {
            cube.pivot.set(
                cube.origin.x + cube.size.x * 0.5F,
                cube.origin.y + cube.size.y * 0.5F,
                cube.origin.z + cube.size.z * 0.5F
            );
        }

        if (hasVec3(args, "rotate"))
        {
            readVec3(args.getAsJsonArray("rotate"), cube.rotate);
        }

        if (McpToolHelpers.hasArg(args, "inflate"))
        {
            cube.inflate = args.get("inflate").getAsFloat();
        }
        else if (McpToolHelpers.hasArg(args, "offset"))
        {
            cube.inflate = args.get("offset").getAsFloat();
        }

        if (McpToolHelpers.hasArg(args, "material"))
        {
            cube.material = args.get("material").getAsString();
        }

        applyUvArgs(cube, args);
    }


    private static void applyUvArgs(ModelCube cube, JsonObject args)
    {
        if (args.has("boxUv") && args.get("boxUv").isJsonArray())
        {
            JsonArray arr = args.getAsJsonArray("boxUv");

            if (arr.size() >= 2)
            {
                cube.setupBoxUV(new Vector2f(arr.get(0).getAsFloat(), arr.get(1).getAsFloat()), McpToolHelpers.optionalBool(args, "mirror", false));
            }
        }

        JsonObject facesObj = null;

        if (args.has("faces") && args.get("faces").isJsonObject())
        {
            facesObj = args.getAsJsonObject("faces");
        }
        else if (args.has("uvs") && args.get("uvs").isJsonObject())
        {
            facesObj = args.getAsJsonObject("uvs");
        }

        if (facesObj != null)
        {
            for (Map.Entry<String, JsonElement> entry : facesObj.entrySet())
            {
                CubeFace face = parseFace(entry.getKey());
                JsonElement val = entry.getValue();

                if (val == null || val.isJsonNull())
                {
                    cube.hideUV(face);
                }
                else if (val.isJsonArray())
                {
                    JsonArray arr = val.getAsJsonArray();

                    if (arr.size() >= 4)
                    {
                        ModelUV uv = ModelUV.fromXY(
                            arr.get(0).getAsFloat(),
                            arr.get(1).getAsFloat(),
                            arr.get(2).getAsFloat(),
                            arr.get(3).getAsFloat()
                        );

                        if (arr.size() >= 5)
                        {
                            uv.rotation = arr.get(4).getAsFloat();
                        }

                        cube.setUV(face, uv);
                    }
                }
            }
        }

        if (args.has("hiddenFaces") && args.get("hiddenFaces").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("hiddenFaces"))
            {
                cube.hideUV(parseFace(el.getAsString()));
            }
        }
    }


    private static void paintCubeUv(Pixels pixels, ModelCube cube, CubeFace targetFace, int argb)
    {
        for (CubeFace face : CubeFace.values())
        {
            if (targetFace != null && targetFace != face)
            {
                continue;
            }

            ModelUV uv = cube.getUV(face);

            if (uv == null)
            {
                continue;
            }

            int x1 = clampCoord((int) Math.floor(Math.min(uv.sx(), uv.ex())), pixels.width);
            int y1 = clampCoord((int) Math.floor(Math.min(uv.sy(), uv.ey())), pixels.height);
            int x2 = clampCoord((int) Math.ceil(Math.max(uv.sx(), uv.ex())), pixels.width);
            int y2 = clampCoord((int) Math.ceil(Math.max(uv.sy(), uv.ey())), pixels.height);
            int rw = Math.max(0, x2 - x1);
            int rh = Math.max(0, y2 - y1);

            if (rw > 0 && rh > 0)
            {
                pixels.drawRect(x1, y1, rw, rh, argb);
            }
        }
    }


    private static void insertChannelVec(
        KeyframeChannel<MolangExpression> x,
        KeyframeChannel<MolangExpression> y,
        KeyframeChannel<MolangExpression> z,
        MolangParser parser,
        float tick,
        IInterp interp,
        JsonArray arr
    )
    {
        if (arr.size() < 3)
        {
            throw new IllegalArgumentException("Keyframe vector must have 3 elements");
        }

        int ix = x.insert(tick, parseMolang(parser, arr.get(0)));
        int iy = y.insert(tick, parseMolang(parser, arr.get(1)));
        int iz = z.insert(tick, parseMolang(parser, arr.get(2)));

        x.get(ix).getInterpolation().setInterp(interp);
        y.get(iy).getInterpolation().setInterp(interp);
        z.get(iz).getInterpolation().setInterp(interp);
        x.sort();
        y.sort();
        z.sort();
    }


    private static MolangExpression parseMolang(MolangParser parser, JsonElement el)
    {
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber())
        {
            return new MolangValue(parser, new Constant(el.getAsDouble()));
        }

        try
        {
            return parser.parseExpression(el.getAsString());
        }
        catch (Exception e)
        {
            throw new IllegalArgumentException("Invalid Molang expression: " + el, e);
        }
    }


    private static void scaleSubtree(ModelGroup group, Vector3f anchor, Vector3f scale)
    {
        for (ModelCube cube : group.cubes)
        {
            cube.origin.sub(anchor).mul(scale).add(anchor);
            cube.size.mul(scale);
            cube.pivot.sub(anchor).mul(scale).add(anchor);
            cube.inflate *= (scale.x + scale.y + scale.z) / 3F;
        }

        for (ModelGroup child : group.children)
        {
            child.initial.translate.sub(anchor).mul(scale).add(anchor);
            scaleSubtree(child, anchor, scale);
        }
    }


    private static ModelGroup requireBone(Model model, String boneId)
    {
        ModelGroup group = model.getGroup(boneId);

        if (group == null)
        {
            throw new IllegalArgumentException("Bone not found: " + boneId);
        }

        return group;
    }


    private static int resolveCubeIndex(ModelGroup group, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "cubeIndex"))
        {
            int idx = args.get("cubeIndex").getAsInt();

            if (idx < 0 || idx >= group.cubes.size())
            {
                throw new IllegalArgumentException("Invalid cubeIndex: " + idx + " on bone '" + group.id + "' (count=" + group.cubes.size() + ")");
            }

            return idx;
        }

        String cubeName = McpToolHelpers.optionalString(args, "cubeName");

        if (cubeName != null && !cubeName.isEmpty())
        {
            for (int i = 0; i < group.cubes.size(); i++)
            {
                if (cubeName.equals(group.cubes.get(i).name))
                {
                    return i;
                }
            }

            throw new IllegalArgumentException("Cube named '" + cubeName + "' not found on bone '" + group.id + "'");
        }

        throw new IllegalArgumentException("Missing required cubeIndex or cubeName");
    }


    private static boolean isDescendantOrSelf(ModelGroup ancestor, ModelGroup candidate)
    {
        ModelGroup cursor = candidate;

        while (cursor != null)
        {
            if (cursor == ancestor)
            {
                return true;
            }

            cursor = cursor.parent;
        }

        return false;
    }


    private static int parseArgb(JsonElement el)
    {
        if (el == null || el.isJsonNull())
        {
            return 0xFFFFFFFF;
        }

        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber())
        {
            return el.getAsInt();
        }

        String raw = el.getAsString().trim();

        if (raw.startsWith("#"))
        {
            raw = raw.substring(1);
        }
        else if (raw.startsWith("0x") || raw.startsWith("0X"))
        {
            raw = raw.substring(2);
        }

        long parsed = Long.parseLong(raw, 16);

        if (raw.length() <= 6)
        {
            parsed |= 0xFF000000L;
        }

        return (int) parsed;
    }


    private static int shadeFaceColor(int baseArgb, CubeFace face)
    {
        float factor = switch (face)
        {
            case TOP -> 1.0F;
            case FRONT -> 0.92F;
            case RIGHT -> 0.84F;
            case LEFT -> 0.78F;
            case BACK -> 0.72F;
            case BOTTOM -> 0.64F;
        };
        int a = (baseArgb >>> 24) & 0xFF;
        int r = Math.min(255, (int) (((baseArgb >>> 16) & 0xFF) * factor));
        int g = Math.min(255, (int) (((baseArgb >>> 8) & 0xFF) * factor));
        int b = Math.min(255, (int) ((baseArgb & 0xFF) * factor));

        return (a << 24) | (r << 16) | (g << 8) | b;
    }


    private static int clampCoord(int value, int max)
    {
        return Math.max(0, Math.min(max, value));
    }


    private static boolean hasVec3(JsonObject obj, String key)
    {
        return obj != null && obj.has(key) && obj.get(key).isJsonArray() && obj.getAsJsonArray(key).size() >= 3;
    }


    private static Vector3f readVec3(JsonArray arr, Vector3f target)
    {
        return target.set(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat());
    }


    private static JsonArray vec3Json(Vector3f v)
    {
        JsonArray arr = new JsonArray();
        arr.add(v.x);
        arr.add(v.y);
        arr.add(v.z);

        return arr;
    }


    private BbsModelAuthoring()
    {}


    private static final class PackItem
    {
        final ModelCube cube;
        final int w;
        final int h;
        int x;
        int y;

        PackItem(ModelCube cube, int w, int h)
        {
            this.cube = cube;
            this.w = w;
            this.h = h;
        }
    }
}
