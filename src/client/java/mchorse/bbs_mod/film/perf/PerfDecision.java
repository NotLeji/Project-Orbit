package mchorse.bbs_mod.film.perf;

/**
 * Pure decision core of the replay evaluation budget: no Minecraft or BBS types flow through
 * here, so the rules are pinned by plain headless tests. Ordering is deliberate: protections
 * first, then frustum, then distance buckets, then the throttle phase.
 */
public final class PerfDecision
{
    public enum Verdict
    {
        FULL, THROTTLE, SKIP
    }

    public record Inputs(
        double distanceSq,
        boolean inFrustum,
        boolean shellActor,
        boolean anchoredByOther,
        boolean cameraLocked,
        boolean exception,
        long replayTicks,
        int throttleEvery,
        double throttleDistSq,
        double skipDistSq)
    {
        public Inputs withFrustum(boolean v)
        {
            return new Inputs(this.distanceSq, v, this.shellActor, this.anchoredByOther, this.cameraLocked, this.exception, this.replayTicks, this.throttleEvery, this.throttleDistSq, this.skipDistSq);
        }

        public Inputs withShellActor(boolean v)
        {
            return new Inputs(this.distanceSq, this.inFrustum, v, this.anchoredByOther, this.cameraLocked, this.exception, this.replayTicks, this.throttleEvery, this.throttleDistSq, this.skipDistSq);
        }

        public Inputs withAnchoredByOther(boolean v)
        {
            return new Inputs(this.distanceSq, this.inFrustum, this.shellActor, v, this.cameraLocked, this.exception, this.replayTicks, this.throttleEvery, this.throttleDistSq, this.skipDistSq);
        }

        public Inputs withCameraLocked(boolean v)
        {
            return new Inputs(this.distanceSq, this.inFrustum, this.shellActor, this.anchoredByOther, v, this.exception, this.replayTicks, this.throttleEvery, this.throttleDistSq, this.skipDistSq);
        }

        public Inputs withException(boolean v)
        {
            return new Inputs(this.distanceSq, this.inFrustum, this.shellActor, this.anchoredByOther, this.cameraLocked, v, this.replayTicks, this.throttleEvery, this.throttleDistSq, this.skipDistSq);
        }

        public Inputs withReplayTicks(long v)
        {
            return new Inputs(this.distanceSq, this.inFrustum, this.shellActor, this.anchoredByOther, this.cameraLocked, this.exception, v, this.throttleEvery, this.throttleDistSq, this.skipDistSq);
        }

        public Inputs withThrottleEvery(int v)
        {
            return new Inputs(this.distanceSq, this.inFrustum, this.shellActor, this.anchoredByOther, this.cameraLocked, this.exception, this.replayTicks, v, this.throttleDistSq, this.skipDistSq);
        }
    }


    /**
     * Per-character Process CPU gate: active only while Character Cap (LOD) is active. When
     * {@code characterCapActive} is true, {@code processCpu} is false, and the character is not
     * protected, skip evaluation whenever hidden or culled by Character Cap (LOD).
     */
    public static boolean shouldSkipInactive(boolean characterCapActive, boolean processCpu, boolean hidden, boolean lodCulled, boolean protectedActor)
    {
        return characterCapActive && !processCpu && !protectedActor && (hidden || lodCulled);
    }


    /**
     * Tick-path verdict: the protections and the near band run every tick, the throttle band runs
     * only on the ticks its phase matches, and everything else is left where it was.
     */
    public static Verdict evaluate(Inputs in)
    {
        if (in.exception() || in.shellActor() || in.anchoredByOther() || in.cameraLocked())
        {
            return Verdict.FULL;
        }

        if (!in.inFrustum())
        {
            return Verdict.SKIP;
        }

        if (in.throttleEvery() <= 0 || in.distanceSq() <= in.throttleDistSq())
        {
            return Verdict.FULL;
        }

        if (in.distanceSq() >= in.skipDistSq())
        {
            return Verdict.SKIP;
        }

        return in.replayTicks() % in.throttleEvery() == 0 ? Verdict.THROTTLE : Verdict.SKIP;
    }


    /**
     * Frame-path variant: only a true SKIP (far or outside the frustum) leaves the list; THROTTLE
     * renders like FULL so the per-frame interpolation keeps the pose smooth.
     */
    public static Verdict evaluateFrame(Inputs in)
    {
        if (in.exception() || in.shellActor() || in.anchoredByOther() || in.cameraLocked())
        {
            return Verdict.FULL;
        }

        if (!in.inFrustum())
        {
            return Verdict.SKIP;
        }

        if (in.distanceSq() >= in.skipDistSq())
        {
            return Verdict.SKIP;
        }

        return Verdict.FULL;
    }


    private PerfDecision()
    {}
}
