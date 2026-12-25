package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.EntityState;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Exponential moving average sneak eye-height evaluator over an 8-tick lookback window.
 */
public class PovSmoothSneak
{
    public static final double DEFAULT_STANDING_EYE_HEIGHT = 1.62D;
    public static final double DEFAULT_SNEAK_HITBOX_HEIGHT = 1.5D;
    private static final int LOOKBACK_TICKS = 8;


    public static double computeSneakTarget(double sneakHitboxHeight)
    {
        return Math.max(0.4D, sneakHitboxHeight * 0.85D);
    }


    public static double computeStandingEyeHeight(Form form)
    {
        if (form != null && form.hitbox.get())
        {
            return form.hitboxHeight.get() * form.hitboxEyeHeight.get();
        }

        return DEFAULT_STANDING_EYE_HEIGHT;
    }


    public static double computeSneakEyeHeight(Form form)
    {
        double sneakHitbox = form != null && form.hitbox.get()
            ? form.hitboxHeight.get() * form.hitboxSneakMultiplier.get()
            : DEFAULT_SNEAK_HITBOX_HEIGHT;

        return computeSneakTarget(sneakHitbox);
    }


    public static double computeEyeHeight(Character replay, Form form, float tick)
    {
        if (replay == null)
        {
            return computeStandingEyeHeight(form);
        }

        Form effectiveForm = form != null ? form : replay.form.get();
        double standing = computeStandingEyeHeight(effectiveForm);
        double sneak = computeSneakEyeHeight(effectiveForm);

        return computeEyeHeight(replay.keyframes.sneaking, replay.looping.get(), tick, standing, sneak);
    }


    /**
     * Computes EMA-smoothed eye height at fractional {@code tick}, respecting {@code looping}.
     */
    public static double computeEyeHeight(KeyframeChannel<Double> sneaking, int looping, float tick, double standing, double sneak)
    {
        if (sneaking == null || sneaking.isEmpty())
        {
            return standing;
        }

        int t = (int) Math.floor(tick);
        float frac = tick - t;
        double current = evaluateWindow(sneaking, looping, t, standing, sneak);
        double next = evaluateWindow(sneaking, looping, t + 1, standing, sneak);

        return Lerps.lerp(current, next, frac);
    }


    private static double evaluateWindow(KeyframeChannel<Double> sneaking, int looping, int endTick, double standing, double sneak)
    {
        double sim = sampleTarget(sneaking, looping, endTick - LOOKBACK_TICKS, standing, sneak);

        for (int i = endTick - LOOKBACK_TICKS + 1; i <= endTick; i++)
        {
            double target = sampleTarget(sneaking, looping, i, standing, sneak);

            sim += (target - sim) * 0.5D;
        }

        return sim;
    }


    private static double sampleTarget(KeyframeChannel<Double> sneaking, int looping, int tick, double standing, double sneak)
    {
        float sampledTick = wrapTick(tick, looping);
        boolean isSneaking = EntityState.isOn(sneaking.interpolate(sampledTick));

        return isSneaking ? sneak : standing;
    }


    private static float wrapTick(int tick, int looping)
    {
        if (looping > 0)
        {
            int wrapped = tick % looping;

            return wrapped < 0 ? wrapped + looping : wrapped;
        }

        return Math.max(0, tick);
    }
}
