package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Glyphs for the four LezyLight forms served from a 64x16 atlas.
 */
public final class LightIcons
{
    private static final Link ATLAS = Link.assets("textures/lezylight/lezylight_icons.png");

    public static final Icon POINT = at("point", 0);
    public static final Icon SPOT = at("spot", 16);
    public static final Icon AREA = at("area", 32);
    public static final Icon AMBIENT = at("ambient", 48);


    private static Icon at(String id, int x)
    {
        return new Icon(ATLAS, "lezylight_" + id, x, 0, 16, 16, 64, 16);
    }


    private LightIcons()
    {}
}
