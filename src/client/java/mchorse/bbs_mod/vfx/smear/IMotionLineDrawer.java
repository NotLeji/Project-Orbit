package mchorse.bbs_mod.vfx.smear;

/**
 * Implemented by {@code ModelFormRenderer} so the smear render can draw motion lines after all
 * echo copies.
 */
public interface IMotionLineDrawer
{
    void drawDeferredLines();
}
