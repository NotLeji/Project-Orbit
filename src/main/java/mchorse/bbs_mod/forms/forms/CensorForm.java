package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * 3D censor/mosaic/blur form usable as a standalone morph or attached body part.
 */
public class CensorForm extends Form
{
    public static final Icon ICON = Icons.VISIBLE;

    public static final int MODE_PIXELATE = 0;
    public static final int MODE_BLUR = 1;
    public static final int MODE_BAR = 2;
    public static final int MODE_TEXTURE = 3;

    public static final int SHAPE_RECT = 0;
    public static final int SHAPE_CIRCLE = 1;

    public final ValueInt mode = new ValueInt("mode", MODE_PIXELATE, 0, 3);
    public final ValueInt shape = new ValueInt("shape", SHAPE_RECT, 0, 1);
    public final ValueBoolean billboard = new ValueBoolean("billboard", true);
    public final ValueBoolean alwaysOnTop = new ValueBoolean("alwaysOnTop", false);
    public final ValueFloat cameraOffset = new ValueFloat("cameraOffset", 0.5F, -4F, 16F);
    public final ValueFloat strength = new ValueFloat("strength", 16F, 1F, 128F);
    public final ValueFloat width = new ValueFloat("width", 1F, 0.05F, 32F);
    public final ValueFloat height = new ValueFloat("height", 1F, 0.05F, 32F);
    public final ValueColor color = new ValueColor("color", new Color(0F, 0F, 0F, 1F));
    public final ValueLink texture = new ValueLink("texture", null);


    public CensorForm()
    {
        super();

        this.add(this.mode);
        this.add(this.shape);
        this.add(this.billboard);
        this.add(this.alwaysOnTop);
        this.add(this.cameraOffset);
        this.add(this.strength);
        this.add(this.width);
        this.add(this.height);
        this.add(this.color);
        this.add(this.texture);
    }


    @Override
    public String getDefaultDisplayName()
    {
        return "Censor";
    }


    @Override
    public Icon getIcon()
    {
        return ICON;
    }
}
