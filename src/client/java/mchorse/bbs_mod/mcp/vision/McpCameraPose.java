package mchorse.bbs_mod.mcp.vision;

/**
 * Immutable camera descriptor for offscreen AI vision and spatial sight queries.
 */
public class McpCameraPose
{
    public static final int MIN_WIDTH = 160;
    public static final int MAX_WIDTH = 1920;
    public static final int MIN_HEIGHT = 90;
    public static final int MAX_HEIGHT = 1080;
    public static final int DEFAULT_WIDTH = 854;
    public static final int DEFAULT_HEIGHT = 480;
    public static final float MIN_FOV = 10F;
    public static final float MAX_FOV = 150F;
    public static final float DEFAULT_FOV = 70F;

    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;
    private final float roll;
    private final float fov;
    private final int width;
    private final int height;
    private final String mode;
    private final String filmId;
    private final int tick;
    private final boolean renderAiFilm;
    private final boolean hideAiAvatar;
    private final boolean hideHud;


    public static int clampWidth(int width)
    {
        return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, width));
    }


    public static int clampHeight(int height)
    {
        return Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height));
    }


    public static float clampFov(float fov)
    {
        return Math.max(MIN_FOV, Math.min(MAX_FOV, fov));
    }


    public McpCameraPose(
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        float roll,
        float fov,
        int width,
        int height,
        String mode,
        String filmId,
        int tick,
        boolean renderAiFilm,
        boolean hideAiAvatar,
        boolean hideHud
    )
    {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = Math.max(-90F, Math.min(90F, pitch));
        this.roll = roll;
        this.fov = clampFov(fov);
        this.width = clampWidth(width);
        this.height = clampHeight(height);
        this.mode = mode == null || mode.isEmpty() ? "free" : mode;
        this.filmId = filmId == null ? "" : filmId;
        this.tick = tick;
        this.renderAiFilm = renderAiFilm;
        this.hideAiAvatar = hideAiAvatar;
        this.hideHud = hideHud;
    }


    public double getX()
    {
        return this.x;
    }


    public double getY()
    {
        return this.y;
    }


    public double getZ()
    {
        return this.z;
    }


    public float getYaw()
    {
        return this.yaw;
    }


    public float getPitch()
    {
        return this.pitch;
    }


    public float getRoll()
    {
        return this.roll;
    }


    public float getFov()
    {
        return this.fov;
    }


    public int getWidth()
    {
        return this.width;
    }


    public int getHeight()
    {
        return this.height;
    }


    public String getMode()
    {
        return this.mode;
    }


    public String getFilmId()
    {
        return this.filmId;
    }


    public int getTick()
    {
        return this.tick;
    }


    public boolean isRenderAiFilm()
    {
        return this.renderAiFilm;
    }


    public boolean isHideAiAvatar()
    {
        return this.hideAiAvatar;
    }


    public boolean isHideHud()
    {
        return this.hideHud;
    }


    public McpCameraPose withResolution(int newWidth, int newHeight)
    {
        return new McpCameraPose(
            this.x, this.y, this.z,
            this.yaw, this.pitch, this.roll, this.fov,
            newWidth, newHeight,
            this.mode, this.filmId, this.tick,
            this.renderAiFilm, this.hideAiAvatar, this.hideHud
        );
    }
}
