package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.vfx.camera.BbsVfxImpactState;
import mchorse.bbs_mod.vfx.camera.ImpactClip;

/**
 * Standalone verification checks for {@link ImpactClip} and {@link BbsVfxImpactState}.
 */
public class ImpactClipTest
{
    public static void main(String[] args)
    {
        stateInitialAndReset();
        clipInitializationAndChannels();
        effectDetectionCoversShockwaveAndInk();
        applyClipScalingAndKeyframeOverride();

        System.out.println("ImpactClipTest passed");
    }


    private static void stateInitialAndReset()
    {
        BbsVfxImpactState.reset();
        check(!BbsVfxImpactState.active, "active should be false after reset");
        check(!BbsVfxImpactState.hasEffect(), "hasEffect should be false after reset");

        BbsVfxImpactState.active = true;
        BbsVfxImpactState.silhouette = 0.5F;
        check(BbsVfxImpactState.hasEffect(), "hasEffect should be true with silhouette > 0");

        BbsVfxImpactState.reset();
        check(!BbsVfxImpactState.active, "active should reset to false");
        check(!BbsVfxImpactState.hasEffect(), "hasEffect should reset to false");
        check(BbsVfxImpactState.silhouette == 0F, "silhouette should reset to 0");
    }


    private static void clipInitializationAndChannels()
    {
        ImpactClip clip = new ImpactClip();

        check(clip.silhouette.get() == 0F, "default silhouette should be 0");
        check(clip.target.get() == -1, "default target should be -1");
        check(clip.silhouetteKf != null && clip.inkBurstKf != null && clip.shockwaveKf != null && clip.flashStarKf != null, "keyframe channels present");
        check(!clip.kfChannels.isEmpty() && clip.kfChannels.size() == clip.kfNames.size(), "kfChannels and kfNames match");
    }


    private static void effectDetectionCoversShockwaveAndInk()
    {
        BbsVfxImpactState.reset();
        BbsVfxImpactState.active = true;

        BbsVfxImpactState.inkBurst = 0.8F;
        check(BbsVfxImpactState.hasEffect(), "inkBurst triggers hasEffect");

        BbsVfxImpactState.inkBurst = 0F;
        check(!BbsVfxImpactState.hasEffect(), "zero inkBurst clears hasEffect");

        BbsVfxImpactState.shockwave = 0.3F;
        check(BbsVfxImpactState.hasEffect(), "shockwave triggers hasEffect");

        BbsVfxImpactState.shockwave = 0F;
        BbsVfxImpactState.flashStar = 0.9F;
        check(BbsVfxImpactState.hasEffect(), "flashStar triggers hasEffect");

        BbsVfxImpactState.flashStar = 0F;
        BbsVfxImpactState.outline = 0.6F;
        check(BbsVfxImpactState.hasEffect(), "outline triggers hasEffect");

        BbsVfxImpactState.outline = 0F;
        BbsVfxImpactState.halftone = 0.5F;
        check(BbsVfxImpactState.hasEffect(), "halftone triggers hasEffect");

        BbsVfxImpactState.reset();
        check(BbsVfxImpactState.outline == 0F && BbsVfxImpactState.halftone == 0F, "outline and halftone reset to 0");
    }


    @SuppressWarnings("unchecked")
    private static void applyClipScalingAndKeyframeOverride()
    {
        ImpactClip clip = new ImpactClip();
        clip.duration.set(20);
        clip.silhouette.set(0.8F);
        clip.target.set(2);
        clip.flashStar.set(1F);

        ClipContext context = new ClipContext()
        {
            @Override
            public boolean apply(Clip c, Object pos)
            {
                return false;
            }
        };
        context.setup(5, 5, 0F);

        Position pos = new Position();
        clip.apply(context, pos);

        check(BbsVfxImpactState.active, "apply should activate state");
        check(Math.abs(BbsVfxImpactState.silhouette - 0.8F) < 1e-4F, "silhouette value mismatch");
        check(BbsVfxImpactState.silTarget == 2, "silTarget mismatch");
        check(Math.abs(BbsVfxImpactState.flashStar - 1F) < 1e-4F, "flashStar mismatch");

        clip.silhouetteKf.insert(5F, 0.35D);
        clip.apply(context, pos);
        check(Math.abs(BbsVfxImpactState.silhouette - 0.35F) < 1e-4F, "keyframe should override slider");

        BbsVfxImpactState.reset();
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
