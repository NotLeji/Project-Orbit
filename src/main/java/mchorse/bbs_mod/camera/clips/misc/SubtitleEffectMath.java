package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.utils.math.ProceduralNoise;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Pure math and text-processing utilities for {@link SubtitleClip} transitions,
 * per-character motion effects, 3D motion tracking projection, and depth linearization.
 */
public final class SubtitleEffectMath
{
    public static final float MAX_BLUR_RADIUS = 12F;


    /**
     * Evaluates both entrance and exit transitions for a subtitle at the given clip-relative tick.
     */
    public static TransitionState evaluateTransitions(
        SubtitleTransitionType inType,
        float inDuration,
        SubtitleTransitionType outType,
        float outDuration,
        float distance,
        float relativeTick,
        int clipDuration
    )
    {
        TransitionState state = new TransitionState();

        if (inType != null && inType != SubtitleTransitionType.NONE && inDuration > 0F)
        {
            float t = clamp01(relativeTick / inDuration);

            applySingleTransition(state, inType, t, distance, false);
        }

        if (outType != null && outType != SubtitleTransitionType.NONE && outDuration > 0F && clipDuration > 0)
        {
            float remaining = clipDuration - relativeTick;
            float t = clamp01(remaining / outDuration);

            applySingleTransition(state, outType, t, distance, true);
        }

        return state;
    }


    private static void applySingleTransition(TransitionState state, SubtitleTransitionType type, float progress, float distance, boolean outgoing)
    {
        float p = clamp01(progress);
        float eased = easeOutCubic(p);
        float inv = 1F - eased;
        float dirSign = outgoing ? -1F : 1F;

        if (type == SubtitleTransitionType.FADE)
        {
            state.alpha *= eased;
        }
        else if (type == SubtitleTransitionType.SLIDE_LEFT)
        {
            state.offsetX += -distance * inv * dirSign;
            state.alpha *= clamp01(p * 2.5F);
        }
        else if (type == SubtitleTransitionType.SLIDE_RIGHT)
        {
            state.offsetX += distance * inv * dirSign;
            state.alpha *= clamp01(p * 2.5F);
        }
        else if (type == SubtitleTransitionType.SLIDE_UP)
        {
            state.offsetY += -distance * inv * dirSign;
            state.alpha *= clamp01(p * 2.5F);
        }
        else if (type == SubtitleTransitionType.SLIDE_DOWN)
        {
            state.offsetY += distance * inv * dirSign;
            state.alpha *= clamp01(p * 2.5F);
        }
        else if (type == SubtitleTransitionType.ZOOM_IN)
        {
            float scale = 0.25F + 0.75F * eased;

            state.scaleX *= scale;
            state.scaleY *= scale;
            state.alpha *= clamp01(p * 2F);
        }
        else if (type == SubtitleTransitionType.ZOOM_OUT)
        {
            float scale = 1F + 0.75F * inv;

            state.scaleX *= scale;
            state.scaleY *= scale;
            state.alpha *= eased;
        }
        else if (type == SubtitleTransitionType.TYPEWRITER)
        {
            state.typewriter = Math.min(state.typewriter, p);
        }
        else if (type == SubtitleTransitionType.BLUR_FOCUS)
        {
            state.blur = Math.max(state.blur, inv * MAX_BLUR_RADIUS);
            state.alpha *= clamp01(p * 1.6F);
        }
        else if (type == SubtitleTransitionType.BOUNCE)
        {
            float bounce = easeOutBack(p);
            float scale = Math.max(0.01F, bounce);

            state.scaleX *= scale;
            state.scaleY *= scale;
            state.offsetY += -Math.abs((float) Math.sin(p * Math.PI * 2.0D)) * distance * 0.25F * (1F - p);
            state.alpha *= clamp01(p * 3F);
        }
    }


    /**
     * Counts visible characters in a Minecraft-formatted string, skipping {@code §x} formatting pairs.
     */
    public static int countVisibleCharacters(String text)
    {
        if (text == null || text.isEmpty())
        {
            return 0;
        }

        int count = 0;

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (c == '\u00A7' && i + 1 < text.length())
            {
                i++;
                continue;
            }

            count++;
        }

        return count;
    }


    /**
     * Truncates a Minecraft-formatted string to a typewriter progress in {@code [0, 1]}
     * without breaking {@code §x} formatting codes.
     */
    public static String applyTypewriter(String text, float progress)
    {
        if (text == null || text.isEmpty() || progress >= 1F)
        {
            return text == null ? "" : text;
        }

        if (progress <= 0F)
        {
            return "";
        }

        int totalVisible = countVisibleCharacters(text);
        int targetVisible = Math.max(0, Math.min(totalVisible, (int) Math.floor(totalVisible * progress + 1E-4F)));

        if (targetVisible <= 0)
        {
            return "";
        }

        if (targetVisible >= totalVisible)
        {
            return text;
        }

        StringBuilder result = new StringBuilder(text.length());
        int seen = 0;

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (c == '\u00A7' && i + 1 < text.length())
            {
                result.append(c).append(text.charAt(i + 1));
                i++;
                continue;
            }

            if (seen >= targetVisible)
            {
                break;
            }

            result.append(c);
            seen++;
        }

        return result.toString();
    }


    /**
     * Computes deterministic per-character offset for continuous motion effects (wave, shake, bounce).
     */
    public static void evaluateCharMotion(
        SubtitleMotionType type,
        int charIndex,
        float timeSeconds,
        float amplitude,
        float speed,
        float frequency,
        Vector2f outOffset
    )
    {
        outOffset.set(0F, 0F);

        if (type == null || type == SubtitleMotionType.NONE || amplitude == 0F)
        {
            return;
        }

        float phase = timeSeconds * speed * 6F + charIndex * frequency;

        if (type == SubtitleMotionType.WAVE)
        {
            outOffset.y = (float) Math.sin(phase) * amplitude;
        }
        else if (type == SubtitleMotionType.SHAKE)
        {
            double t = timeSeconds * speed * 14D;
            float nx = (float) ProceduralNoise.fbm(t, charIndex * 31 + 17, 2, 0.5D);
            float ny = (float) ProceduralNoise.fbm(t + 53.7D, charIndex * 47 + 101, 2, 0.5D);

            outOffset.set(nx * amplitude, ny * amplitude);
        }
        else if (type == SubtitleMotionType.BOUNCE)
        {
            float hop = Math.abs((float) Math.sin(phase * 0.65F));

            outOffset.y = -hop * amplitude;
        }
    }


    /**
     * Projects a 3D world position into virtual overlay coordinates {@code [0..unitWidth, 0..unitHeight]}
     * and positive view-space depth in blocks. Returns {@code false} if behind the camera.
     */
    public static boolean projectWorldToScreen(
        Vector3d worldPos,
        Vector3d cameraPos,
        Matrix4f viewMatrix,
        Matrix4f projMatrix,
        float unitWidth,
        float unitHeight,
        Vector3f outScreenAndDepth
    )
    {
        if (worldPos == null || cameraPos == null || viewMatrix == null || projMatrix == null || outScreenAndDepth == null)
        {
            return false;
        }

        float rx = (float) (worldPos.x - cameraPos.x);
        float ry = (float) (worldPos.y - cameraPos.y);
        float rz = (float) (worldPos.z - cameraPos.z);

        Vector4f viewPos = new Vector4f(rx, ry, rz, 1F);

        viewMatrix.transform(viewPos);

        float viewDepth = -viewPos.z;

        if (viewDepth <= 0.01F)
        {
            return false;
        }

        Vector4f clipPos = new Vector4f(viewPos);

        projMatrix.transform(clipPos);

        if (clipPos.w <= 1E-5F)
        {
            return false;
        }

        float ndcX = clipPos.x / clipPos.w;
        float ndcY = clipPos.y / clipPos.w;

        float screenX = (ndcX * 0.5F + 0.5F) * unitWidth;
        float screenY = (0.5F - ndcY * 0.5F) * unitHeight;

        outScreenAndDepth.set(screenX, screenY, viewDepth);

        return true;
    }


    /**
     * Converts a hardware OpenGL depth buffer sample {@code [0, 1]} to positive linear view-space depth.
     */
    public static float linearizeDepth(float depthSample, float projM22, float projM32)
    {
        float zNdc = depthSample * 2F - 1F;
        float denom = zNdc + projM22;

        if (Math.abs(denom) < 1E-6F)
        {
            return 10000F;
        }

        return projM32 / denom;
    }


    public static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }


    private static float easeOutCubic(float t)
    {
        float inv = 1F - t;

        return 1F - inv * inv * inv;
    }


    private static float easeOutBack(float t)
    {
        float c1 = 1.70158F;
        float c3 = c1 + 1F;
        float u = t - 1F;

        return 1F + c3 * u * u * u + c1 * u * u;
    }


    private SubtitleEffectMath()
    {}


    /**
     * Evaluated transition modifiers for a single frame.
     */
    public static class TransitionState
    {
        public float alpha = 1F;
        public float offsetX = 0F;
        public float offsetY = 0F;
        public float scaleX = 1F;
        public float scaleY = 1F;
        public float blur = 0F;
        public float typewriter = 1F;
    }
}
