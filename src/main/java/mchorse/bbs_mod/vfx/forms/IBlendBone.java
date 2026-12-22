package mchorse.bbs_mod.vfx.forms;

/**
 * Per-bone blend interface implemented directly by {@link mchorse.bbs_mod.utils.pose.PoseTransform}.
 */
public interface IBlendBone
{
    /** Legacy sentinel key preserved for saved scene compatibility. */
    String WHOLE_BONE = "xavin$whole";


    int vfxBlendMode();


    void vfxSetBlendMode(int mode);


    float vfxBlendFactor();


    void vfxSetBlendFactor(float factor);
}
