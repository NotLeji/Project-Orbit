package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.utils.clips.Clip;

/**
 * Camera-relative view-space particle burst variant of {@link ParticleEffectPovActionClip}.
 */
public class ViewParticlePovActionClip extends ParticleEffectPovActionClip
{
    public ViewParticlePovActionClip()
    {
        super();

        this.cameraRelative.set(true);
    }


    @Override
    protected Clip create()
    {
        return new ViewParticlePovActionClip();
    }
}
