package mchorse.bbs_mod.vfx.smear;

import mchorse.bbs_mod.forms.renderers.FormRenderingContext;

/**
 * Implemented by {@code ModelFormRenderer} so the smear render can trigger the arc motion-trail
 * draw after the echo copies.
 */
public interface IArcTrailDrawer
{
    void drawArcTrail(FormRenderingContext context);
}
