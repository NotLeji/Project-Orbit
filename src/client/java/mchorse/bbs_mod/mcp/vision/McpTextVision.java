package mchorse.bbs_mod.mcp.vision;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.CensorForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.ui.model_editor.ModelCubeFrames;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-CPU semantic AI vision engine producing structured text data, ASCII maps, and Emoji views
 * for world cameras, film storyboards, and 3D forms/models/animations without GPU readback.
 */
public final class McpTextVision
{
    public static final String FORMAT_IMAGE = "image";
    public static final String FORMAT_TEXT = "text";
    public static final String FORMAT_ASCII = "ascii";
    public static final String FORMAT_EMOJI = "emoji";
    public static final String FORMAT_HYBRID = "hybrid";

    public static final int DEFAULT_COLS = 40;
    public static final int MIN_COLS = 16;
    public static final int MAX_COLS = 96;
    public static final int DEFAULT_ROWS = 20;
    public static final int MIN_ROWS = 8;
    public static final int MAX_ROWS = 48;
    public static final int MAX_STUDIO_TICKS = 16;

    private static final String ASCII_POOL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789#$%&+=~:;,.?!*";
    private static final String SKY_ID = "sky";
    private static final String SKY_EMOJI = "\u2601\uFE0F";
    private static final String ENTITY_EMOJI = "\uD83E\uDDCD";
    private static final String ACTOR_EMOJI = "\uD83C\uDFAC";
    private static final String PIVOT_EMOJI = "\uD83D\uDCCD";
    private static final String CUBE_EMOJI = "\uD83D\uDFE6";
    private static final String HIGHLIGHT_EMOJI = "\uD83D\uDFE8";
    private static final String BONE_EMOJI = "\u25AA\uFE0F";


    public static String parseFormat(JsonObject args)
    {
        if (args == null)
        {
            return FORMAT_IMAGE;
        }

        String raw = McpToolHelpers.optionalString(args, "format", FORMAT_IMAGE).trim().toLowerCase(Locale.ROOT);

        if (raw.isEmpty() || FORMAT_IMAGE.equals(raw) || "png".equals(raw))
        {
            return FORMAT_IMAGE;
        }

        if (FORMAT_TEXT.equals(raw) || "data".equals(raw) || "json".equals(raw))
        {
            return FORMAT_TEXT;
        }

        if (FORMAT_ASCII.equals(raw))
        {
            return FORMAT_ASCII;
        }

        if (FORMAT_EMOJI.equals(raw))
        {
            return FORMAT_EMOJI;
        }

        if (FORMAT_HYBRID.equals(raw) || "all".equals(raw))
        {
            return FORMAT_HYBRID;
        }

        throw new IllegalArgumentException(
            "Unsupported render format: " + raw + " (use image, text, ascii, emoji, or hybrid)"
        );
    }


    public static boolean isTextFormat(JsonObject args)
    {
        return !FORMAT_IMAGE.equals(parseFormat(args));
    }


    public static int resolveCols(JsonObject args)
    {
        int cols = args != null ? McpToolHelpers.optionalInt(args, "cols", DEFAULT_COLS) : DEFAULT_COLS;

        return Math.max(MIN_COLS, Math.min(MAX_COLS, cols));
    }


    public static int resolveRows(JsonObject args)
    {
        int rows = args != null ? McpToolHelpers.optionalInt(args, "rows", DEFAULT_ROWS) : DEFAULT_ROWS;

        return Math.max(MIN_ROWS, Math.min(MAX_ROWS, rows));
    }


    public static List<Integer> resolveStudioTicks(JsonObject args, int defaultTick)
    {
        List<Integer> ticks = new ArrayList<>();

        if (args != null && args.has("ticks") && args.get("ticks").isJsonArray())
        {
            for (JsonElement element : args.getAsJsonArray("ticks"))
            {
                if (ticks.size() >= MAX_STUDIO_TICKS)
                {
                    break;
                }

                ticks.add(element.getAsInt());
            }
        }

        if (ticks.isEmpty())
        {
            ticks.add(defaultTick);
        }

        return ticks;
    }


    /**
     * Computes the normalized world-space ray direction for a normalized viewport cell center.
     * Matches the exact camera basis used by {@link McpSightQuery#projectPoint}.
     */
    public static Vector3d computeGridRay(McpCameraPose pose, int col, int row, int cols, int rows)
    {
        Vector3d forward = McpSightQuery.computeLookVector(pose.getYaw(), pose.getPitch());
        Vector3d worldUp = new Vector3d(0D, 1D, 0D);
        Vector3d right = new Vector3d(forward).cross(worldUp);

        if (right.lengthSquared() < 1E-8D)
        {
            double yawRad = Math.toRadians(pose.getYaw());
            right.set(-Math.cos(yawRad), 0D, -Math.sin(yawRad));
        }

        right.normalize();
        Vector3d up = new Vector3d(right).cross(forward).normalize();

        double u = (col + 0.5D) / Math.max(1, cols);
        double v = (row + 0.5D) / Math.max(1, rows);
        double ndcX = (u - 0.5D) * 2D;
        double ndcY = (0.5D - v) * 2D;

        double tanHalfFovY = Math.tan(Math.toRadians(pose.getFov()) * 0.5D);
        double aspect = (double) pose.getWidth() / (double) Math.max(1, pose.getHeight());
        double tanHalfFovX = tanHalfFovY * aspect;

        double camX = ndcX * tanHalfFovX;
        double camY = ndcY * tanHalfFovY;

        if (Math.abs(pose.getRoll()) > 1E-4F)
        {
            double rollRad = -Math.toRadians(pose.getRoll());
            double cosR = Math.cos(rollRad);
            double sinR = Math.sin(rollRad);
            double rx = camX * cosR - camY * sinR;
            double ry = camX * sinR + camY * cosR;
            camX = rx;
            camY = ry;
        }

        return new Vector3d(
            forward.x + right.x * camX + up.x * camY,
            forward.y + right.y * camX + up.y * camY,
            forward.z + right.z * camX + up.z * camY
        ).normalize();
    }


    /**
     * Captures a pure-CPU semantic world view using a camera frustum ray-grid plus sight entities/replays.
     */
    public static JsonObject captureWorldView(McpCameraPose pose, String format, int cols, int rows, double maxDistance)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc != null ? mc.world : null;

        if (world == null)
        {
            throw new IllegalStateException("Client world is not loaded");
        }

        double range = Math.max(1D, Math.min(256D, maxDistance));
        JsonObject sight = McpSightQuery.querySight(pose, range);
        Vec3d origin = new Vec3d(pose.getX(), pose.getY(), pose.getZ());

        String[][] cellIds = new String[rows][cols];
        double[][] cellDepth = new double[rows][cols];
        Map<String, BlockAggregate> blocks = new LinkedHashMap<>();

        for (int r = 0; r < rows; r++)
        {
            for (int c = 0; c < cols; c++)
            {
                Vector3d ray = computeGridRay(pose, c, r, cols, rows);
                Vec3d end = origin.add(ray.x * range, ray.y * range, ray.z * range);
                BlockHitResult hit = mc.player != null
                    ? world.raycast(new RaycastContext(
                        origin, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.SOURCE_ONLY, mc.player
                    ))
                    : null;

                if (hit != null && hit.getType() == HitResult.Type.BLOCK)
                {
                    BlockPos bp = hit.getBlockPos();
                    BlockState state = world.getBlockState(bp);
                    String blockId = Registries.BLOCK.getId(state.getBlock()).toString();
                    double dist = origin.distanceTo(hit.getPos());

                    cellIds[r][c] = blockId;
                    cellDepth[r][c] = dist;

                    BlockAggregate agg = blocks.computeIfAbsent(blockId, (k) -> new BlockAggregate(k));
                    agg.record(bp.getX(), bp.getY(), bp.getZ(), dist);
                }
                else
                {
                    cellIds[r][c] = SKY_ID;
                    cellDepth[r][c] = Double.POSITIVE_INFINITY;
                }
            }
        }

        overlaySightObjects(sight, cellIds, cellDepth, cols, rows);

        return assembleWorldJson(pose, format, cols, rows, range, sight, cellIds, blocks);
    }


    private static void overlaySightObjects(JsonObject sight, String[][] cellIds, double[][] cellDepth, int cols, int rows)
    {
        if (sight.has("visibleEntities"))
        {
            for (JsonElement el : sight.getAsJsonArray("visibleEntities"))
            {
                JsonObject eo = el.getAsJsonObject();
                double dist = eo.get("distance").getAsDouble();
                boolean inFrame = !eo.has("inFrame") || eo.get("inFrame").getAsBoolean();

                /* Skip entities overlapping the camera origin or whose projected center is outside the frame */
                if (dist < 0.35D || !inFrame)
                {
                    eo.addProperty("occluded", false);
                    continue;
                }

                double u = eo.get("u").getAsDouble();
                double v = eo.get("v").getAsDouble();
                int c = clampIndex((int) Math.floor(u * cols), cols);
                int r = clampIndex((int) Math.floor(v * rows), rows);
                boolean occluded = dist > cellDepth[r][c] + 0.75D;

                eo.addProperty("occluded", occluded);

                if (!occluded)
                {
                    String label = "entity:" + eo.get("type").getAsString();
                    cellIds[r][c] = label;
                    cellDepth[r][c] = dist;
                }
            }
        }

        if (sight.has("visibleWorkspaceEntries"))
        {
            for (JsonElement el : sight.getAsJsonArray("visibleWorkspaceEntries"))
            {
                JsonObject ro = el.getAsJsonObject();

                if (!ro.get("inFrame").getAsBoolean())
                {
                    continue;
                }

                double u = ro.get("u").getAsDouble();
                double v = ro.get("v").getAsDouble();
                double dist = ro.get("distance").getAsDouble();
                int c = clampIndex((int) Math.floor(u * cols), cols);
                int r = clampIndex((int) Math.floor(v * rows), rows);
                boolean occluded = dist > cellDepth[r][c] + 0.75D;

                ro.addProperty("occluded", occluded);

                if (!occluded)
                {
                    String label = "actor:" + ro.get("label").getAsString();
                    cellIds[r][c] = label;
                    cellDepth[r][c] = dist;
                }
            }
        }
    }


    private static JsonObject assembleWorldJson(
        McpCameraPose pose,
        String format,
        int cols,
        int rows,
        double range,
        JsonObject sight,
        String[][] cellIds,
        Map<String, BlockAggregate> blocks
    )
    {
        JsonObject out = new JsonObject();
        out.addProperty("format", format);
        out.addProperty("cols", cols);
        out.addProperty("rows", rows);
        out.addProperty("maxDistance", range);
        out.add("camera", sight.get("camera"));

        if (sight.has("blockHit"))
        {
            out.add("blockHit", sight.get("blockHit"));
        }

        if (sight.has("entityHit"))
        {
            out.add("entityHit", sight.get("entityHit"));
        }

        List<BlockAggregate> sortedBlocks = new ArrayList<>(blocks.values());
        sortedBlocks.sort(Comparator.comparingInt((BlockAggregate a) -> a.count).reversed());

        JsonArray blockSummary = new JsonArray();

        for (BlockAggregate agg : sortedBlocks)
        {
            blockSummary.add(agg.toJson());
        }

        out.add("blockSummary", blockSummary);
        out.add("visibleEntities", sight.get("visibleEntities"));
        out.add("visibleWorkspaceEntries", sight.get("visibleWorkspaceEntries"));

        List<String> uniqueIds = collectUniqueCellIds(cellIds);
        boolean includeAscii = FORMAT_ASCII.equals(format) || FORMAT_TEXT.equals(format) || FORMAT_HYBRID.equals(format);
        boolean includeEmoji = FORMAT_EMOJI.equals(format) || FORMAT_HYBRID.equals(format);

        if (includeAscii)
        {
            Map<String, Character> asciiMap = assignAsciiSymbols(uniqueIds);
            out.addProperty("ascii", renderAsciiGrid(cellIds, asciiMap));
            out.add("asciiLegend", buildAsciiLegend(asciiMap));
        }

        if (includeEmoji)
        {
            out.addProperty("emoji", renderEmojiGrid(cellIds));
            out.add("emojiLegend", buildEmojiLegend(uniqueIds));
        }

        return out;
    }


    /**
     * Builds a studio camera pose matching {@link McpStudioPreviewRenderer}'s orbit convention.
     */
    public static McpCameraPose buildStudioCameraPose(
        Vector3f center,
        float distance,
        float fov,
        float yawDeg,
        float pitchDeg,
        int cols,
        int rows
    )
    {
        float yawRad = MathUtils.toRad(yawDeg);
        float pitchRad = MathUtils.toRad(pitchDeg);
        float cosP = (float) Math.cos(pitchRad);
        float sinP = (float) Math.sin(pitchRad);
        float cosY = (float) Math.cos(yawRad);
        float sinY = (float) Math.sin(yawRad);

        double camX = center.x - sinY * cosP * distance;
        double camY = center.y + sinP * distance;
        double camZ = center.z + cosY * cosP * distance;
        float lookYaw = ((180F + yawDeg) % 360F + 540F) % 360F - 180F;
        int virtualW = Math.max(McpCameraPose.MIN_WIDTH, cols * 8);
        int virtualH = Math.max(McpCameraPose.MIN_HEIGHT, rows * 16);

        return new McpCameraPose(
            camX, camY, camZ, lookYaw, pitchDeg, 0F, fov,
            virtualW, virtualH, "studio", "", 0, false, false, false
        );
    }


    /**
     * Extracts posed cube geometry and bone pivots from a prepared Form without OpenGL.
     */
    public static StudioGeometry extractStudioGeometry(
        Form form,
        MatrixCache bones,
        Vector3f boundsMin,
        Vector3f boundsMax,
        String highlightBone,
        int highlightCube
    )
    {
        List<ProjectedCube> cubes = new ArrayList<>();
        List<ProjectedBone> boneList = new ArrayList<>();
        Map<String, String> parentMap = new HashMap<>();

        if (form instanceof ModelForm && bones != null && FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
        {
            ModelInstance instance = renderer.getModel();

            if (instance != null && instance.model instanceof Model cubic)
            {
                for (ModelGroup group : cubic.getOrderedGroups())
                {
                    parentMap.put(group.id, group.parent != null ? group.parent.id : "");
                    MatrixCacheEntry entry = bones.get(group.id);

                    if (entry == null)
                    {
                        continue;
                    }

                    Matrix4f groupFrame = ModelCubeFrames.groupFrame(entry, group);

                    for (int i = 0; i < group.cubes.size(); i++)
                    {
                        ModelCube cube = group.cubes.get(i);
                        Vector3f localMin = ModelCubeFrames.boxMin(cube, new Vector3f());
                        Vector3f localMax = ModelCubeFrames.boxMax(cube, new Vector3f());
                        Matrix4f cubeFrame = ModelCubeFrames.cubeFrame(groupFrame, cube);
                        Vector3f[] corners = transformBoxCorners(cubeFrame, localMin, localMax);
                        boolean highlighted = highlightBone != null && highlightBone.equals(group.id)
                            && (highlightCube < 0 || highlightCube == i);

                        cubes.add(new ProjectedCube(group.id, i, corners, highlighted));
                    }
                }
            }
        }

        if (bones != null)
        {
            for (String key : bones.keySet())
            {
                MatrixCacheEntry entry = bones.get(key);

                if (entry == null || entry.matrix() == null)
                {
                    continue;
                }

                Vector3f pos = entry.matrix().getTranslation(new Vector3f());
                String parent = parentMap.getOrDefault(key, "");

                boneList.add(new ProjectedBone(key, parent, pos.x, pos.y, pos.z));
            }
        }

        if (cubes.isEmpty() && boundsMin != null && boundsMax != null)
        {
            Vector3f[] corners = transformBoxCorners(new Matrix4f().identity(), boundsMin, boundsMax);
            cubes.add(new ProjectedCube(form != null ? form.getFormId() : "bounds", 0, corners, false));
        }

        return new StudioGeometry(cubes, boneList);
    }


    /**
     * Renders a single studio angle view (bones + projected cubes + optional CensorForm metadata) to JSON.
     */
    public static JsonObject renderStudioAngle(
        Form form,
        StudioGeometry geometry,
        McpCameraPose pose,
        String angleName,
        String format,
        int cols,
        int rows
    )
    {
        JsonObject view = renderProjectedStudioCanvas(pose, geometry.cubes(), geometry.bones(), format, cols, rows);
        view.addProperty("angle", angleName);

        if (form instanceof CensorForm censor)
        {
            JsonObject censorInfo = new JsonObject();
            censorInfo.addProperty("mode", censor.mode.get());
            censorInfo.addProperty("shape", censor.shape.get());
            censorInfo.addProperty("billboard", censor.billboard.get());
            censorInfo.addProperty("alwaysOnTop", censor.alwaysOnTop.get());
            censorInfo.addProperty("strength", censor.strength.get());
            censorInfo.addProperty("width", censor.width.get());
            censorInfo.addProperty("height", censor.height.get());
            view.add("censor", censorInfo);
        }

        return view;
    }


    /**
     * Pure-CPU Z-buffered 3D-to-2D rasterizer for model/form cubes and bone skeletons.
     */
    public static JsonObject renderProjectedStudioCanvas(
        McpCameraPose pose,
        List<ProjectedCube> cubes,
        List<ProjectedBone> bones,
        String format,
        int cols,
        int rows
    )
    {
        char[][] asciiCanvas = new char[rows][cols];
        String[][] emojiCanvas = new String[rows][cols];
        double[][] zBuf = new double[rows][cols];

        for (int r = 0; r < rows; r++)
        {
            Arrays.fill(asciiCanvas[r], ' ');
            Arrays.fill(emojiCanvas[r], "\u2B1B");
            Arrays.fill(zBuf[r], Double.POSITIVE_INFINITY);
        }

        Map<String, Character> boneSymbols = new LinkedHashMap<>();
        int poolIdx = 0;

        for (ProjectedCube cube : cubes)
        {
            if (!boneSymbols.containsKey(cube.boneName()))
            {
                char sym = preferredStudioChar(cube.boneName(), boneSymbols.values(), poolIdx);
                boneSymbols.put(cube.boneName(), sym);
                poolIdx++;
            }

            rasterizeCube(pose, cube, boneSymbols.get(cube.boneName()), asciiCanvas, emojiCanvas, zBuf, cols, rows);
        }

        Map<String, McpSightQuery.ProjectedPoint> projectedBones = new LinkedHashMap<>();
        JsonArray bonesArr = new JsonArray();

        for (ProjectedBone bone : bones)
        {
            McpSightQuery.ProjectedPoint pt = McpSightQuery.projectPoint(pose, bone.x(), bone.y(), bone.z());
            projectedBones.put(bone.name(), pt);

            JsonObject bo = new JsonObject();
            bo.addProperty("name", bone.name());

            if (!bone.parent().isEmpty())
            {
                bo.addProperty("parent", bone.parent());
            }

            bo.addProperty("x", round3(bone.x()));
            bo.addProperty("y", round3(bone.y()));
            bo.addProperty("z", round3(bone.z()));
            bo.addProperty("u", round3(pt.u()));
            bo.addProperty("v", round3(pt.v()));
            bo.addProperty("inFrame", pt.inFrame());
            bonesArr.add(bo);
        }

        drawBoneLinks(bones, projectedBones, asciiCanvas, emojiCanvas, cols, rows);

        JsonObject out = new JsonObject();
        out.addProperty("cols", cols);
        out.addProperty("rows", rows);
        out.addProperty("cubeCount", cubes.size());
        out.addProperty("boneCount", bones.size());
        out.add("bones", bonesArr);

        boolean includeAscii = FORMAT_ASCII.equals(format) || FORMAT_TEXT.equals(format) || FORMAT_HYBRID.equals(format);
        boolean includeEmoji = FORMAT_EMOJI.equals(format) || FORMAT_HYBRID.equals(format);

        if (includeAscii)
        {
            out.addProperty("ascii", joinCharRows(asciiCanvas));

            JsonObject legend = new JsonObject();
            legend.addProperty("@", "bone_pivot");
            legend.addProperty("+", "bone_link");
            legend.addProperty("*", "highlighted_cube");

            for (Map.Entry<String, Character> e : boneSymbols.entrySet())
            {
                legend.addProperty(String.valueOf(e.getValue()), e.getKey());
            }

            out.add("asciiLegend", legend);
        }

        if (includeEmoji)
        {
            out.addProperty("emoji", joinStringRows(emojiCanvas));

            JsonObject legend = new JsonObject();
            legend.addProperty(PIVOT_EMOJI, "bone_pivot");
            legend.addProperty(BONE_EMOJI, "bone_link");
            legend.addProperty(CUBE_EMOJI, "cube_geometry");
            legend.addProperty(HIGHLIGHT_EMOJI, "highlighted_cube");
            legend.addProperty("\u2B1B", "background");
            out.add("emojiLegend", legend);
        }

        return out;
    }


    private static void rasterizeCube(
        McpCameraPose pose,
        ProjectedCube cube,
        char symbol,
        char[][] asciiCanvas,
        String[][] emojiCanvas,
        double[][] zBuf,
        int cols,
        int rows
    )
    {
        double uMin = Double.POSITIVE_INFINITY;
        double vMin = Double.POSITIVE_INFINITY;
        double uMax = Double.NEGATIVE_INFINITY;
        double vMax = Double.NEGATIVE_INFINITY;
        double minDepth = Double.POSITIVE_INFINITY;
        boolean anyFront = false;

        for (Vector3f corner : cube.corners())
        {
            McpSightQuery.ProjectedPoint pt = McpSightQuery.projectPoint(pose, corner.x, corner.y, corner.z);

            if (pt.inFront())
            {
                anyFront = true;
                uMin = Math.min(uMin, pt.u());
                vMin = Math.min(vMin, pt.v());
                uMax = Math.max(uMax, pt.u());
                vMax = Math.max(vMax, pt.v());
                minDepth = Math.min(minDepth, pt.depth());
            }
        }

        if (!anyFront || uMax < 0D || uMin > 1D || vMax < 0D || vMin > 1D)
        {
            return;
        }

        int c0 = clampIndex((int) Math.floor(uMin * cols), cols);
        int c1 = clampIndex((int) Math.floor(uMax * cols), cols);
        int r0 = clampIndex((int) Math.floor(vMin * rows), rows);
        int r1 = clampIndex((int) Math.floor(vMax * rows), rows);
        char drawChar = cube.highlighted() ? '*' : symbol;
        String drawEmoji = cube.highlighted() ? HIGHLIGHT_EMOJI : CUBE_EMOJI;

        for (int r = r0; r <= r1; r++)
        {
            for (int c = c0; c <= c1; c++)
            {
                if (minDepth < zBuf[r][c])
                {
                    zBuf[r][c] = minDepth;
                    asciiCanvas[r][c] = drawChar;
                    emojiCanvas[r][c] = drawEmoji;
                }
            }
        }
    }


    private static void drawBoneLinks(
        List<ProjectedBone> bones,
        Map<String, McpSightQuery.ProjectedPoint> projected,
        char[][] asciiCanvas,
        String[][] emojiCanvas,
        int cols,
        int rows
    )
    {
        for (ProjectedBone bone : bones)
        {
            McpSightQuery.ProjectedPoint child = projected.get(bone.name());

            if (child == null || !child.inFrame())
            {
                continue;
            }

            if (!bone.parent().isEmpty())
            {
                McpSightQuery.ProjectedPoint parent = projected.get(bone.parent());

                if (parent != null && parent.inFrame())
                {
                    drawLine(
                        clampIndex((int) Math.floor(parent.u() * cols), cols),
                        clampIndex((int) Math.floor(parent.v() * rows), rows),
                        clampIndex((int) Math.floor(child.u() * cols), cols),
                        clampIndex((int) Math.floor(child.v() * rows), rows),
                        asciiCanvas, emojiCanvas
                    );
                }
            }
        }

        for (ProjectedBone bone : bones)
        {
            McpSightQuery.ProjectedPoint pt = projected.get(bone.name());

            if (pt != null && pt.inFrame())
            {
                int c = clampIndex((int) Math.floor(pt.u() * cols), cols);
                int r = clampIndex((int) Math.floor(pt.v() * rows), rows);
                asciiCanvas[r][c] = '@';
                emojiCanvas[r][c] = PIVOT_EMOJI;
            }
        }
    }


    private static void drawLine(int x0, int y0, int x1, int y1, char[][] ascii, String[][] emoji)
    {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int steps = Math.max(dx, dy);

        if (steps == 0)
        {
            return;
        }

        for (int i = 1; i < steps; i++)
        {
            int x = x0 + (x1 - x0) * i / steps;
            int y = y0 + (y1 - y0) * i / steps;

            if (ascii[y][x] == ' ')
            {
                ascii[y][x] = '+';
                emoji[y][x] = BONE_EMOJI;
            }
        }
    }


    public static String classifyBlockEmoji(String id)
    {
        if (id == null || SKY_ID.equals(id))
        {
            return SKY_EMOJI;
        }

        if (id.startsWith("actor:"))
        {
            return ACTOR_EMOJI;
        }

        if (id.startsWith("entity:"))
        {
            return ENTITY_EMOJI;
        }

        String lower = id.toLowerCase(Locale.ROOT);

        if (lower.contains("obsidian") || lower.contains("blackstone") || lower.contains("coal_block") || lower.contains("basalt"))
        {
            return "\u2B1B";
        }

        if (lower.contains("lava") || lower.contains("fire") || lower.contains("magma"))
        {
            return "\uD83D\uDD25";
        }

        if (lower.contains("water") || lower.contains("ice") || lower.contains("kelp") || lower.contains("seagrass"))
        {
            return "\uD83D\uDCA7";
        }

        if (lower.contains("grass") || lower.contains("leaves") || lower.contains("moss") || lower.contains("vine") || lower.contains("fern") || lower.contains("azalea"))
        {
            return "\uD83C\uDF3F";
        }

        if (lower.contains("log") || lower.contains("wood") || lower.contains("plank") || lower.contains("fence") || lower.contains("door") || lower.contains("chest") || lower.contains("barrel"))
        {
            return "\uD83E\uDEB5";
        }

        if (lower.contains("dirt") || lower.contains("mud") || lower.contains("podzol") || lower.contains("path") || lower.contains("farmland"))
        {
            return "\uD83D\uDFEB";
        }

        if (lower.contains("ore") || lower.contains("diamond") || lower.contains("emerald") || lower.contains("lapis") || lower.contains("amethyst"))
        {
            return "\uD83D\uDC8E";
        }

        if (lower.contains("brick") || lower.contains("terracotta") || lower.contains("nether"))
        {
            return "\uD83E\uDDF1";
        }

        if (lower.contains("sand") || lower.contains("gold") || lower.contains("hay") || lower.contains("sponge") || lower.contains("yellow"))
        {
            return "\uD83D\uDFE8";
        }

        if (lower.contains("snow") || lower.contains("quartz") || lower.contains("white") || lower.contains("iron") || lower.contains("calcite"))
        {
            return "\u2B1C";
        }

        if (lower.contains("glass") || lower.contains("pane"))
        {
            return "\uD83E\uDE9F";
        }

        if (lower.contains("torch") || lower.contains("lantern") || lower.contains("lamp") || lower.contains("glowstone") || lower.contains("beacon"))
        {
            return "\uD83D\uDCA1";
        }

        if (lower.contains("stone") || lower.contains("cobble") || lower.contains("deepslate") || lower.contains("bedrock") || lower.contains("gravel") || lower.contains("andesite") || lower.contains("diorite") || lower.contains("granite"))
        {
            return "\uD83E\uDEA8";
        }

        return "\uD83D\uDCE6";
    }


    public static char preferredAsciiChar(String id)
    {
        if (id == null || SKY_ID.equals(id))
        {
            return ' ';
        }

        if (id.startsWith("actor:"))
        {
            return 'A';
        }

        if (id.startsWith("entity:"))
        {
            return 'E';
        }

        String shortName = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;

        if (shortName.contains("obsidian"))
        {
            return 'O';
        }

        if (shortName.contains("water"))
        {
            return '~';
        }

        if (shortName.contains("lava") || shortName.contains("fire"))
        {
            return '!';
        }

        if (shortName.contains("grass") || shortName.contains("leaves"))
        {
            return ',';
        }

        if (shortName.contains("stone") || shortName.contains("cobble") || shortName.contains("deepslate"))
        {
            return '#';
        }

        if (shortName.contains("dirt") || shortName.contains("mud"))
        {
            return ':';
        }

        if (shortName.contains("wood") || shortName.contains("plank") || shortName.contains("log"))
        {
            return '=';
        }

        if (!shortName.isEmpty() && Character.isLetter(shortName.charAt(0)))
        {
            return Character.toUpperCase(shortName.charAt(0));
        }

        return '?';
    }


    public static Map<String, Character> assignAsciiSymbols(Collection<String> ids)
    {
        Map<String, Character> map = new LinkedHashMap<>();
        Set<Character> used = new HashSet<>();
        used.add(' ');

        for (String id : ids)
        {
            if (SKY_ID.equals(id))
            {
                map.put(id, ' ');
                continue;
            }

            char preferred = preferredAsciiChar(id);

            if (!used.contains(preferred))
            {
                map.put(id, preferred);
                used.add(preferred);
            }
            else
            {
                char fallback = '?';

                for (int i = 0; i < ASCII_POOL.length(); i++)
                {
                    char candidate = ASCII_POOL.charAt(i);

                    if (!used.contains(candidate))
                    {
                        fallback = candidate;
                        break;
                    }
                }

                map.put(id, fallback);
                used.add(fallback);
            }
        }

        return map;
    }


    private static char preferredStudioChar(String boneName, Collection<Character> used, int index)
    {
        if (boneName != null && !boneName.isEmpty())
        {
            char first = Character.toUpperCase(boneName.charAt(0));

            if (Character.isLetterOrDigit(first) && !used.contains(first))
            {
                return first;
            }
        }

        for (int i = 0; i < ASCII_POOL.length(); i++)
        {
            char c = ASCII_POOL.charAt((index + i) % ASCII_POOL.length());

            if (c != '@' && c != '+' && c != '*' && !used.contains(c))
            {
                return c;
            }
        }

        return '#';
    }


    private static List<String> collectUniqueCellIds(String[][] cellIds)
    {
        Set<String> seen = new HashSet<>();
        List<String> ordered = new ArrayList<>();

        for (String[] row : cellIds)
        {
            for (String id : row)
            {
                if (seen.add(id))
                {
                    ordered.add(id);
                }
            }
        }

        return ordered;
    }


    private static String renderAsciiGrid(String[][] cellIds, Map<String, Character> asciiMap)
    {
        StringBuilder sb = new StringBuilder();

        for (int r = 0; r < cellIds.length; r++)
        {
            if (r > 0)
            {
                sb.append('\n');
            }

            for (int c = 0; c < cellIds[r].length; c++)
            {
                sb.append(asciiMap.getOrDefault(cellIds[r][c], '?'));
            }
        }

        return sb.toString();
    }


    private static String renderEmojiGrid(String[][] cellIds)
    {
        StringBuilder sb = new StringBuilder();

        for (int r = 0; r < cellIds.length; r++)
        {
            if (r > 0)
            {
                sb.append('\n');
            }

            for (int c = 0; c < cellIds[r].length; c++)
            {
                sb.append(classifyBlockEmoji(cellIds[r][c]));
            }
        }

        return sb.toString();
    }


    private static JsonObject buildAsciiLegend(Map<String, Character> asciiMap)
    {
        JsonObject legend = new JsonObject();

        for (Map.Entry<String, Character> e : asciiMap.entrySet())
        {
            legend.addProperty(String.valueOf(e.getValue()), e.getKey());
        }

        return legend;
    }


    private static JsonObject buildEmojiLegend(List<String> uniqueIds)
    {
        Map<String, List<String>> grouped = new LinkedHashMap<>();

        for (String id : uniqueIds)
        {
            String emoji = classifyBlockEmoji(id);
            grouped.computeIfAbsent(emoji, (k) -> new ArrayList<>()).add(id);
        }

        JsonObject legend = new JsonObject();

        for (Map.Entry<String, List<String>> e : grouped.entrySet())
        {
            legend.addProperty(e.getKey(), String.join(", ", e.getValue()));
        }

        return legend;
    }


    private static Vector3f[] transformBoxCorners(Matrix4f matrix, Vector3f min, Vector3f max)
    {
        float[] xs = new float[] {min.x, max.x};
        float[] ys = new float[] {min.y, max.y};
        float[] zs = new float[] {min.z, max.z};
        Vector3f[] corners = new Vector3f[8];
        int idx = 0;

        for (float x : xs)
        {
            for (float y : ys)
            {
                for (float z : zs)
                {
                    corners[idx++] = matrix.transformPosition(new Vector3f(x, y, z));
                }
            }
        }

        return corners;
    }


    private static String joinCharRows(char[][] grid)
    {
        StringBuilder sb = new StringBuilder();

        for (int r = 0; r < grid.length; r++)
        {
            if (r > 0)
            {
                sb.append('\n');
            }

            sb.append(grid[r]);
        }

        return sb.toString();
    }


    private static String joinStringRows(String[][] grid)
    {
        StringBuilder sb = new StringBuilder();

        for (int r = 0; r < grid.length; r++)
        {
            if (r > 0)
            {
                sb.append('\n');
            }

            for (int c = 0; c < grid[r].length; c++)
            {
                sb.append(grid[r][c]);
            }
        }

        return sb.toString();
    }


    private static int clampIndex(int idx, int size)
    {
        return Math.max(0, Math.min(size - 1, idx));
    }


    private static double round3(double v)
    {
        return Math.round(v * 1000D) / 1000D;
    }


    private McpTextVision()
    {}


    public record ProjectedCube(String boneName, int cubeIndex, Vector3f[] corners, boolean highlighted)
    {}


    public record ProjectedBone(String name, String parent, double x, double y, double z)
    {}


    public record StudioGeometry(List<ProjectedCube> cubes, List<ProjectedBone> bones)
    {}


    private static final class BlockAggregate
    {
        private final String blockId;
        private int count;
        private double nearestDistance = Double.POSITIVE_INFINITY;
        private int nearestX;
        private int nearestY;
        private int nearestZ;


        private BlockAggregate(String blockId)
        {
            this.blockId = blockId;
        }


        private void record(int x, int y, int z, double distance)
        {
            this.count += 1;

            if (distance < this.nearestDistance)
            {
                this.nearestDistance = distance;
                this.nearestX = x;
                this.nearestY = y;
                this.nearestZ = z;
            }
        }


        private JsonObject toJson()
        {
            JsonObject obj = new JsonObject();
            obj.addProperty("block", this.blockId);
            obj.addProperty("cells", this.count);
            obj.addProperty("nearestDistance", round3(this.nearestDistance));
            obj.addProperty("nearestX", this.nearestX);
            obj.addProperty("nearestY", this.nearestY);
            obj.addProperty("nearestZ", this.nearestZ);

            return obj;
        }
    }
}
