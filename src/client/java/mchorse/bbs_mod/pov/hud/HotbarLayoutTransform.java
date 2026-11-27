package mchorse.bbs_mod.pov.hud;

import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Vector2f;

/**
 * Applies {@code 2 px/unit} HUD master and nested sub-layout transforms around their vanilla pivots.
 */
public class HotbarLayoutTransform
{
    public static final float PIXELS_PER_UNIT = 2F;
    public static final float MIN_SCALE = 0.05F;

    public static final float MASTER_PIVOT_X = 91F;
    public static final float MASTER_PIVOT_Y = 0.5F;
    public static final float SLOTS_PIVOT_X = 91F;
    public static final float SLOTS_PIVOT_Y = 11F;
    public static final float HEARTS_PIVOT_X = 40.5F;
    public static final float HEARTS_PIVOT_Y = -12.5F;
    public static final float FOOD_PIVOT_X = 141.5F;
    public static final float FOOD_PIVOT_Y = -12.5F;
    public static final float EXP_PIVOT_X = 91F;
    public static final float EXP_PIVOT_Y = -4.5F;


    /**
     * Clamps scale magnitude to at least {@link #MIN_SCALE} while preserving sign.
     */
    public static float safeScale(float scale)
    {
        if (!Float.isFinite(scale))
        {
            return 1F;
        }

        return scale < 0F ? -Math.max(MIN_SCALE, -scale) : Math.max(MIN_SCALE, scale);
    }


    /**
     * Computes the unscaled top-left origin of the {@code 182x22} HUD master layout in screen coordinates.
     */
    public static Vector2f computeMasterOrigin(float originX, float originY, float width, float height, Transform layout)
    {
        Transform safe = layout == null ? Transform.DEFAULT : layout;
        float sy = safeScale(safe.scale.y);
        float x = originX + Math.round(width * 0.5F - MASTER_PIVOT_X) + safe.translate.x * PIXELS_PER_UNIT;
        float y = originY + height - safe.translate.y * PIXELS_PER_UNIT - MASTER_PIVOT_Y - 21.5F * sy;

        return new Vector2f(x, y);
    }


    /**
     * Pushes and applies the master {@code hotbar_layout} transform onto {@code matrices}.
     */
    public static void pushMaster(MatrixStack matrices, float originX, float originY, float width, float height, Transform layout)
    {
        Transform safe = layout == null ? Transform.DEFAULT : layout;
        Vector2f origin = computeMasterOrigin(originX, originY, width, height, safe);
        float sx = safeScale(safe.scale.x);
        float sy = safeScale(safe.scale.y);

        matrices.push();
        matrices.translate(origin.x + MASTER_PIVOT_X, origin.y + MASTER_PIVOT_Y, safe.translate.z * PIXELS_PER_UNIT);
        matrices.multiply(safe.createRotation());
        matrices.scale(sx, sy, 1F);
        matrices.translate(-MASTER_PIVOT_X, -MASTER_PIVOT_Y, 0F);
    }


    /**
     * Pushes and applies a HUD transform anchored around viewport {@code (anchorX, anchorY)}.
     */
    public static void pushAnchored(MatrixStack matrices, float anchorX, float anchorY, Transform layout)
    {
        Transform safe = layout == null ? Transform.DEFAULT : layout;
        float sx = safeScale(safe.scale.x);
        float sy = safeScale(safe.scale.y);

        matrices.push();
        matrices.translate(anchorX + safe.translate.x * PIXELS_PER_UNIT, anchorY - safe.translate.y * PIXELS_PER_UNIT, safe.translate.z * PIXELS_PER_UNIT);
        matrices.multiply(safe.createRotation());
        matrices.scale(sx, sy, 1F);
        matrices.translate(-anchorX, -anchorY, 0F);
    }


    /**
     * Pushes and applies a nested sub-layout transform around {@code (pivotX, pivotY)} in HUD space.
     */
    public static void pushSubLayout(MatrixStack matrices, Transform subLayout, float pivotX, float pivotY)
    {
        Transform safe = subLayout == null ? Transform.DEFAULT : subLayout;
        float sx = safeScale(safe.scale.x);
        float sy = safeScale(safe.scale.y);

        matrices.push();
        matrices.translate(safe.translate.x * PIXELS_PER_UNIT + pivotX, -safe.translate.y * PIXELS_PER_UNIT + pivotY, safe.translate.z * PIXELS_PER_UNIT);
        matrices.multiply(safe.createRotation());
        matrices.scale(sx, sy, 1F);
        matrices.translate(-pivotX, -pivotY, 0F);
    }


    /**
     * Converts the live mouse cursor into centered HUD layout units ({@link #PIXELS_PER_UNIT}).
     */
    public static Vector2f sampleHudCursor(MinecraftClient mc)
    {
        int scaledW = Math.max(1, mc.getWindow().getScaledWidth());
        int scaledH = Math.max(1, mc.getWindow().getScaledHeight());
        double mouseX = mc.mouse.getX() * scaledW / Math.max(1, mc.getWindow().getWidth());
        double mouseY = mc.mouse.getY() * scaledH / Math.max(1, mc.getWindow().getHeight());
        float tx = (float) ((mouseX - scaledW * 0.5D) / PIXELS_PER_UNIT);
        float ty = (float) ((scaledH * 0.5D - mouseY) / PIXELS_PER_UNIT);

        return new Vector2f(tx, ty);
    }
}
