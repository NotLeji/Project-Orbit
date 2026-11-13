package mchorse.bbs_mod.forms.vfx;

/**
 * Exposes per-bone blend ({@link BlendMode} index and 0..1 factor) on {@code PoseTransform}.
 */
public interface IBlendBone
{
    /**
     * Legacy sentinel key for whole-model blend stored inside the {@code blend} pose.
     */
    String WHOLE_BONE = "xavin$whole";


    int blendMode();


    void setBlendMode(int mode);


    float blendFactor();


    void setBlendFactor(float factor);
}
