package mchorse.bbs_mod.mcp.vision;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Pure spatial perception and 3D-to-2D frustum projection for AI sight queries.
 */
public class McpSightQuery
{
    private static volatile Function<McpCameraPose, List<SightEntry>> extraEntrySupplier;


    public static void setExtraEntrySupplier(Function<McpCameraPose, List<SightEntry>> supplier)
    {
        extraEntrySupplier = supplier;
    }


    public static Vector3d computeLookVector(float yawDeg, float pitchDeg)
    {
        double yawRad = Math.toRadians(yawDeg);
        double pitchRad = Math.toRadians(pitchDeg);
        double cosPitch = Math.cos(pitchRad);

        return new Vector3d(
            -Math.sin(yawRad) * cosPitch,
            -Math.sin(pitchRad),
            Math.cos(yawRad) * cosPitch
        ).normalize();
    }


    public static CameraBasis computeCameraBasis(float yawDeg, float pitchDeg)
    {
        Vector3d forward = computeLookVector(yawDeg, pitchDeg);
        Vector3d worldUp = new Vector3d(0D, 1D, 0D);
        Vector3d right = new Vector3d(forward).cross(worldUp);

        if (right.lengthSquared() < 1E-8D)
        {
            double yawRad = Math.toRadians(yawDeg);
            right.set(-Math.cos(yawRad), 0D, -Math.sin(yawRad));
        }

        right.normalize();
        Vector3d up = new Vector3d(right).cross(forward).normalize();

        return new CameraBasis(forward, right, up);
    }


    public static ProjectedPoint projectPoint(McpCameraPose pose, double worldX, double worldY, double worldZ)
    {
        CameraBasis basis = computeCameraBasis(pose.getYaw(), pose.getPitch());
        Vector3d forward = basis.forward();
        Vector3d right = basis.right();
        Vector3d up = basis.up();

        double dx = worldX - pose.getX();
        double dy = worldY - pose.getY();
        double dz = worldZ - pose.getZ();

        double camZ = dx * forward.x + dy * forward.y + dz * forward.z;

        if (camZ <= 0.05D)
        {
            return new ProjectedPoint(0D, 0D, camZ, false, false);
        }

        double camX = dx * right.x + dy * right.y + dz * right.z;
        double camY = dx * up.x + dy * up.y + dz * up.z;

        if (Math.abs(pose.getRoll()) > 1e-4F)
        {
            double rollRad = Math.toRadians(pose.getRoll());
            double cosR = Math.cos(rollRad);
            double sinR = Math.sin(rollRad);
            double rx = camX * cosR - camY * sinR;
            double ry = camX * sinR + camY * cosR;
            camX = rx;
            camY = ry;
        }

        double tanHalfFovY = Math.tan(Math.toRadians(pose.getFov()) * 0.5D);
        double aspect = (double) pose.getWidth() / (double) pose.getHeight();
        double tanHalfFovX = tanHalfFovY * aspect;

        double ndcX = camX / (camZ * tanHalfFovX);
        double ndcY = camY / (camZ * tanHalfFovY);
        double u = 0.5D + 0.5D * ndcX;
        double v = 0.5D - 0.5D * ndcY;
        boolean inFrame = u >= 0D && u <= 1D && v >= 0D && v <= 1D;

        return new ProjectedPoint(u, v, camZ, true, inFrame);
    }


    public static ProjectedBounds projectBox(
        McpCameraPose pose,
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ
    )
    {
        double[] xs = new double[] {minX, maxX};
        double[] ys = new double[] {minY, maxY};
        double[] zs = new double[] {minZ, maxZ};

        double uMin = Double.POSITIVE_INFINITY;
        double vMin = Double.POSITIVE_INFINITY;
        double uMax = Double.NEGATIVE_INFINITY;
        double vMax = Double.NEGATIVE_INFINITY;
        double minDepth = Double.POSITIVE_INFINITY;
        boolean anyFront = false;

        for (double x : xs)
        {
            for (double y : ys)
            {
                for (double z : zs)
                {
                    ProjectedPoint pt = projectPoint(pose, x, y, z);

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
            }
        }

        if (!anyFront)
        {
            return new ProjectedBounds(0D, 0D, 0D, 0D, 0D, false);
        }

        double clampedUMin = Math.max(0D, Math.min(1D, uMin));
        double clampedVMin = Math.max(0D, Math.min(1D, vMin));
        double clampedUMax = Math.max(0D, Math.min(1D, uMax));
        double clampedVMax = Math.max(0D, Math.min(1D, vMax));
        boolean visible = clampedUMax > 0D && clampedUMin < 1D && clampedVMax > 0D && clampedVMin < 1D && uMax >= 0D && uMin <= 1D && vMax >= 0D && vMin <= 1D;

        return new ProjectedBounds(clampedUMin, clampedVMin, clampedUMax, clampedVMax, minDepth, visible);
    }


    public static JsonObject querySight(McpCameraPose pose, double maxDistance)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;

        if (world == null)
        {
            throw new IllegalStateException("Client world is not loaded");
        }

        double range = Math.max(1D, Math.min(256D, maxDistance));
        Vector3d look = computeLookVector(pose.getYaw(), pose.getPitch());
        Vec3d origin = new Vec3d(pose.getX(), pose.getY(), pose.getZ());
        Vec3d end = origin.add(look.x * range, look.y * range, look.z * range);

        JsonObject out = new JsonObject();
        out.add("camera", poseToJson(pose));

        if (mc.player != null)
        {
            BlockHitResult blockHit = world.raycast(new RaycastContext(
                origin,
                end,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                mc.player
            ));

            if (blockHit.getType() == HitResult.Type.BLOCK)
            {
                BlockState state = world.getBlockState(blockHit.getBlockPos());
                JsonObject bh = new JsonObject();
                bh.addProperty("block", Registries.BLOCK.getId(state.getBlock()).toString());
                bh.addProperty("x", blockHit.getBlockPos().getX());
                bh.addProperty("y", blockHit.getBlockPos().getY());
                bh.addProperty("z", blockHit.getBlockPos().getZ());
                bh.addProperty("face", blockHit.getSide().asString());
                bh.addProperty("distance", origin.distanceTo(blockHit.getPos()));
                out.add("blockHit", bh);
            }
        }

        Entity hitEntity = null;
        double closestEntityDistSq = range * range;
        List<JsonObject> visibleEntities = new ArrayList<>();

        for (Entity entity : world.getEntities())
        {
            double distSq = entity.squaredDistanceTo(origin);

            if (distSq > range * range)
            {
                continue;
            }

            Box box = entity.getBoundingBox();
            Optional<Vec3d> hit = box.expand(0.1D).raycast(origin, end);

            if (hit.isPresent())
            {
                double hitDistSq = origin.squaredDistanceTo(hit.get());

                if (hitDistSq < closestEntityDistSq)
                {
                    closestEntityDistSq = hitDistSq;
                    hitEntity = entity;
                }
            }

            ProjectedBounds bounds = projectBox(pose, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);

            if (bounds.visible())
            {
                ProjectedPoint center = projectPoint(pose, entity.getX(), entity.getY() + entity.getHeight() * 0.5D, entity.getZ());
                JsonObject eo = new JsonObject();
                eo.addProperty("uuid", entity.getUuidAsString());
                eo.addProperty("type", Registries.ENTITY_TYPE.getId(entity.getType()).toString());
                eo.addProperty("name", entity.getName().getString());
                eo.addProperty("x", entity.getX());
                eo.addProperty("y", entity.getY());
                eo.addProperty("z", entity.getZ());
                eo.addProperty("distance", Math.sqrt(distSq));
                eo.addProperty("u", center.u());
                eo.addProperty("v", center.v());
                eo.addProperty("inFrame", center.inFrame());
                eo.add("bounds", boundsToJson(bounds));
                visibleEntities.add(eo);
            }
        }

        if (hitEntity != null)
        {
            JsonObject eh = new JsonObject();
            eh.addProperty("uuid", hitEntity.getUuidAsString());
            eh.addProperty("type", Registries.ENTITY_TYPE.getId(hitEntity.getType()).toString());
            eh.addProperty("name", hitEntity.getName().getString());
            eh.addProperty("distance", Math.sqrt(closestEntityDistSq));
            out.add("entityHit", eh);
        }

        visibleEntities.sort(Comparator.comparingDouble((o) -> o.get("distance").getAsDouble()));
        JsonArray entitiesArr = new JsonArray();

        for (int i = 0; i < Math.min(64, visibleEntities.size()); i++)
        {
            entitiesArr.add(visibleEntities.get(i));
        }

        out.add("visibleEntities", entitiesArr);

        JsonArray replaysArr = new JsonArray();
        Function<McpCameraPose, List<SightEntry>> supplier = extraEntrySupplier;

        if (supplier != null)
        {
            for (SightEntry entry : supplier.apply(pose))
            {
                ProjectedPoint center = projectPoint(pose, entry.x(), entry.y(), entry.z());

                if (center.inFront())
                {
                    JsonObject ro = new JsonObject();
                    ro.addProperty("kind", entry.kind());
                    ro.addProperty("id", entry.id());
                    ro.addProperty("label", entry.label());
                    ro.addProperty("x", entry.x());
                    ro.addProperty("y", entry.y());
                    ro.addProperty("z", entry.z());
                    ro.addProperty("distance", origin.distanceTo(new Vec3d(entry.x(), entry.y(), entry.z())));
                    ro.addProperty("u", center.u());
                    ro.addProperty("v", center.v());
                    ro.addProperty("inFrame", center.inFrame());
                    replaysArr.add(ro);
                }
            }
        }

        out.add("visibleWorkspaceEntries", replaysArr);

        return out;
    }


    private static JsonObject poseToJson(McpCameraPose pose)
    {
        JsonObject cam = new JsonObject();
        cam.addProperty("mode", pose.getMode());
        cam.addProperty("x", pose.getX());
        cam.addProperty("y", pose.getY());
        cam.addProperty("z", pose.getZ());
        cam.addProperty("yaw", pose.getYaw());
        cam.addProperty("pitch", pose.getPitch());
        cam.addProperty("roll", pose.getRoll());
        cam.addProperty("fov", pose.getFov());
        cam.addProperty("width", pose.getWidth());
        cam.addProperty("height", pose.getHeight());

        return cam;
    }


    private static JsonObject boundsToJson(ProjectedBounds b)
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("uMin", b.uMin());
        obj.addProperty("vMin", b.vMin());
        obj.addProperty("uMax", b.uMax());
        obj.addProperty("vMax", b.vMax());
        obj.addProperty("depth", b.depth());

        return obj;
    }


    public record CameraBasis(Vector3d forward, Vector3d right, Vector3d up)
    {}


    public record ProjectedPoint(double u, double v, double depth, boolean inFront, boolean inFrame)
    {}


    public record ProjectedBounds(double uMin, double vMin, double uMax, double vMax, double depth, boolean visible)
    {}


    public record SightEntry(String kind, String id, String label, double x, double y, double z)
    {}
}
