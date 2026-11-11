package mchorse.bbs_mod.camera.clips.screen;

import java.util.Comparator;

/**
 * An overlay a camera clip leaves behind for the end-of-frame pass, tagged with the timeline layer
 * it came from.
 */
public interface LayeredEffect
{
    public static final Comparator<LayeredEffect> COMPARATOR = Comparator
        .comparingInt(LayeredEffect::layer)
        .thenComparingInt(LayeredEffect::renderOrder);

    /**
     * Timeline track this overlay's clip sits on. Lower layers composite first.
     */
    public int layer();


    /**
     * Order the clip was applied in, breaking ties inside a single layer.
     */
    public int renderOrder();
}
