package mchorse.bbs_mod.vfx.forms;

/**
 * Per-bone smear and motion-line parameters implemented directly by
 * {@link mchorse.bbs_mod.utils.pose.PoseTransform}.
 */
public interface ISmearBone
{
    float vfxSmearX();


    float vfxSmearY();


    float vfxSmearZ();


    void vfxSetSmear(float x, float y, float z);


    float vfxSmearCount();


    void vfxSetSmearCount(float count);


    float vfxSmearFalloff();


    void vfxSetSmearFalloff(float falloff);


    float vfxSmearDissolve();


    void vfxSetSmearDissolve(float dissolve);


    float vfxSmearManual();


    void vfxSetSmearManual(float manual);


    float vfxSmearArc();


    void vfxSetSmearArc(float arc);


    float vfxSmearTime();


    void vfxSetSmearTime(float time);


    float vfxSmearStretch();


    void vfxSetSmearStretch(float stretch);


    float vfxSmearDensity();


    void vfxSetSmearDensity(float density);


    float vfxSmearOpacity();


    void vfxSetSmearOpacity(float opacity);


    float vfxSmearLines();


    void vfxSetSmearLines(float lines);


    float vfxSmearLinesCount();


    void vfxSetSmearLinesCount(float count);


    float vfxSmearLinesWidth();


    void vfxSetSmearLinesWidth(float width);


    float vfxSmearLinesSpread();


    void vfxSetSmearLinesSpread(float spread);


    float vfxSmearLinesOffsetX();


    float vfxSmearLinesOffsetY();


    float vfxSmearLinesOffsetZ();


    void vfxSetSmearLinesOffset(float x, float y, float z);


    float vfxSmearLinesTexture();


    void vfxSetSmearLinesTexture(float texture);


    default boolean vfxHasSmear()
    {
        return this.vfxSmearX() != 0F || this.vfxSmearY() != 0F || this.vfxSmearZ() != 0F
            || this.vfxSmearArc() > 0F || this.vfxSmearManual() > 0F;
    }
}
