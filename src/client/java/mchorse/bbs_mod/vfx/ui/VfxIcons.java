package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Custom BBS-style icons for VFX forms, tracks, and tools, served from a 96x16 atlas
 * of six 16x16 glyphs at {@code assets/bbs/assets/textures/bbsvfx_icons.png}.
 */
public final class VfxIcons
{
    private static final Link ATLAS = Link.assets("textures/bbsvfx_icons.png");

    public static final Icon BEAM = at("beam", 0);
    public static final Icon DOME = at("dome", 16);
    public static final Icon EXPLOSION = at("explosion", 32);
    public static final Icon DESTRUCTION = at("destruction", 48);
    public static final Icon CRACKS = at("cracks", 64);
    public static final Icon SMOKE = at("smoke", 80);


    private static Icon at(String id, int x)
    {
        return new Icon(ATLAS, "bbsvfx_" + id, x, 0, 16, 16, 96, 16);
    }


    private VfxIcons()
    {}
}
