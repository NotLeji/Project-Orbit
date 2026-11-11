package mchorse.bbs_mod.camera.clips.screen;

/**
 * Data carrier for per-frame film grain strength and particle size.
 */
public class GrainEffect implements LayeredEffect
{
    public int layer;
    public int renderOrder;

    public float strength;
    public float size;


    @Override
    public int layer()
    {
        return this.layer;
    }


    @Override
    public int renderOrder()
    {
        return this.renderOrder;
    }
}
