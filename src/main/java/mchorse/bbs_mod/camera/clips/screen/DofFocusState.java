package mchorse.bbs_mod.camera.clips.screen;

/**
 * Per-frame shader Depth-of-Field focus target driven by {@link DofFocusClip}
 * and consumed by Iris's {@code CenterDepthSampler}.
 */
public final class DofFocusState
{
    private static volatile boolean active;
    private static volatile float focusX = 0.5F;
    private static volatile float focusY = 0.5F;
    private static volatile float smoothing = -1F;


    public static void reset()
    {
        active = false;
        focusX = 0.5F;
        focusY = 0.5F;
        smoothing = -1F;
    }


    public static void set(float x, float y, float smooth)
    {
        active = true;
        focusX = Math.max(0.001F, Math.min(0.999F, x));
        focusY = Math.max(0.001F, Math.min(0.999F, y));
        smoothing = smooth;
    }


    public static boolean isActive()
    {
        return active;
    }


    public static float getFocusX()
    {
        return active ? focusX : 0.5F;
    }


    public static float getFocusY()
    {
        return active ? focusY : 0.5F;
    }


    /**
     * Vertical UV coordinate for OpenGL depth textures (0 = bottom, 1 = top).
     */
    public static float getFocusUvY()
    {
        return active ? (1F - focusY) : 0.5F;
    }


    /**
     * Custom focus half-life override in seconds, or {@code -1F} to use the shaderpack's default.
     */
    public static float getSmoothing()
    {
        return active ? smoothing : -1F;
    }


    private DofFocusState()
    {}
}
