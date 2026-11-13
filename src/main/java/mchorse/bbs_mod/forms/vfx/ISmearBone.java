package mchorse.bbs_mod.forms.vfx;

/**
 * Per-bone smear and motion-line properties stored on {@code PoseTransform}.
 */
public interface ISmearBone
{
    float smearX();


    float smearY();


    float smearZ();


    void setSmear(float x, float y, float z);


    float smearCount();


    void setSmearCount(float count);


    float smearFalloff();


    void setSmearFalloff(float falloff);


    float smearDissolve();


    void setSmearDissolve(float dissolve);


    float smearManual();


    void setSmearManual(float manual);


    float smearArc();


    void setSmearArc(float arc);


    float smearTime();


    void setSmearTime(float time);


    float smearStretch();


    void setSmearStretch(float stretch);


    float smearDensity();


    void setSmearDensity(float density);


    float smearOpacity();


    void setSmearOpacity(float opacity);


    float smearLines();


    void setSmearLines(float lines);


    float smearLinesCount();


    void setSmearLinesCount(float count);


    float smearLinesWidth();


    void setSmearLinesWidth(float width);


    float smearLinesSpread();


    void setSmearLinesSpread(float spread);


    float smearLinesOffsetX();


    float smearLinesOffsetY();


    float smearLinesOffsetZ();


    void setSmearLinesOffset(float x, float y, float z);


    float smearLinesTexture();


    void setSmearLinesTexture(float texture);


    default boolean hasSmear()
    {
        return this.smearX() != 0F || this.smearY() != 0F || this.smearZ() != 0F
            || this.smearArc() > 0F || this.smearManual() > 0F;
    }
}
