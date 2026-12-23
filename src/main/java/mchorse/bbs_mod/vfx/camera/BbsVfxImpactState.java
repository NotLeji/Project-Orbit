package mchorse.bbs_mod.vfx.camera;

/**
 * Per-frame bridge between the {@link ImpactClip} camera modifier (common side, sets the state during
 * camera evaluation) and the client-side full-screen post pass ({@code ImpactShader}, reads it
 * after the scene is rendered).
 */
public final class BbsVfxImpactState
{
    private static final float EPS = 0.001F;

    public static boolean active;

    public static float silhouette;
    public static float silR;
    public static float silG;
    public static float silB;
    public static float bgR = 1F;
    public static float bgG = 1F;
    public static float bgB = 1F;
    public static int silTarget = -1;

    public static float silStrokes;
    public static float silStrokeAngle;
    public static float silStrokeLength = 0.04F;
    public static float silStrokeScale = 40F;
    public static float silStrokeRough = 0.6F;

    public static float inkBurst;
    public static float inkR;
    public static float inkG;
    public static float inkB;
    public static float inkRadius = 0.5F;
    public static float inkInner = 0.08F;
    public static float inkSpikes = 18F;
    public static float inkRough = 0.5F;
    public static float inkSeed;

    public static float shockwave;
    public static float shockwaveProgress;
    public static float shockwaveRadius = 0.7F;
    public static float shockwaveWidth = 0.04F;
    public static float swR = 1F;
    public static float swG = 1F;
    public static float swB = 1F;

    public static float flashStar;
    public static float flashStarSize = 0.25F;
    public static float flashStarWidth = 0.012F;
    public static float flashStarGlow = 0.3F;
    public static float flashStarRotation;
    public static float fsR = 1F;
    public static float fsG = 1F;
    public static float fsB = 1F;

    public static float invert;
    public static float flash;
    public static float grayscale;
    public static float threshold;
    public static float chroma;

    public static float flashR = 1F;
    public static float flashG = 1F;
    public static float flashB = 1F;

    public static float thresholdLevel = 0.5F;
    public static float thresholdSoft = 0.05F;
    public static float darkR;
    public static float darkG;
    public static float darkB;
    public static float lightR = 1F;
    public static float lightG = 1F;
    public static float lightB = 1F;

    public static float focusX = 0.5F;
    public static float focusY = 0.5F;

    public static float zoomBlur;
    public static float blurMode;

    public static float zoomLines;
    public static float linesCount = 60F;
    public static float linesThickness = 0.3F;
    public static float linesInner = 0.4F;
    public static float linesMode;
    public static float linesSeed;
    public static float linesR;
    public static float linesG;
    public static float linesB;

    public static float shapes;
    public static float shapesCount = 8F;
    public static float shapesSize = 0.05F;
    public static float shapesSpread = 0.5F;
    public static float centerStar;
    public static float centerCircle;
    public static float shapesR = 1F;
    public static float shapesG = 1F;
    public static float shapesB = 1F;

    public static float outline;
    public static float outlineThreshold = 0.25F;
    public static float outlineR;
    public static float outlineG;
    public static float outlineB;
    public static float halftone;
    public static float halftoneScale = 140F;


    /** Clear only the per-frame effect amounts; settings and focus persist. */
    public static void reset()
    {
        active = false;
        silhouette = 0F;
        inkBurst = 0F;
        shockwave = 0F;
        flashStar = 0F;
        invert = 0F;
        flash = 0F;
        grayscale = 0F;
        threshold = 0F;
        chroma = 0F;
        zoomBlur = 0F;
        zoomLines = 0F;
        shapes = 0F;
        centerStar = 0F;
        centerCircle = 0F;
        outline = 0F;
        halftone = 0F;
    }


    public static boolean hasEffect()
    {
        return active && (silhouette > EPS || inkBurst > EPS || shockwave > EPS || flashStar > EPS
            || invert > EPS || flash > EPS || grayscale > EPS || threshold > EPS
            || chroma > EPS || zoomBlur > EPS || zoomLines > EPS || shapes > EPS
            || centerStar > EPS || centerCircle > EPS || outline > EPS || halftone > EPS);
    }


    private BbsVfxImpactState()
    {}
}
