package mchorse.bbs_mod.forms.forms.lights;

import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * Directionless ambient fill form (zone or hemisphere).
 */
public class AmbientLightForm extends LightForm
{
    public final ValueInt mode = new ValueInt("mode", Mode.ZONE.ordinal(), 0, Mode.values().length - 1);
    public final ValueInt volume = new ValueInt("volume", Volume.SPHERE.ordinal(), 0, Volume.values().length - 1);
    public final ValueFloat sizeX = new ValueFloat("size_x", 8F, 0.1F, 256F);
    public final ValueFloat sizeY = new ValueFloat("size_y", 4F, 0.1F, 256F);
    public final ValueFloat sizeZ = new ValueFloat("size_z", 8F, 0.1F, 256F);
    public final ValueFloat edgeFalloff = new ValueFloat("edge_falloff", 0.35F, 0F, 1F);
    public final ValueColor groundColor = new ValueColor("ground_color", new Color(0.25F, 0.22F, 0.18F, 1F));
    public final ValueFloat occlusion = new ValueFloat("occlusion", 1F, 0F, 1F);


    public AmbientLightForm()
    {
        super();

        this.shadows.set(false);

        this.add(this.mode);
        this.add(this.volume);
        this.add(this.sizeX);
        this.add(this.sizeY);
        this.add(this.sizeZ);
        this.add(this.edgeFalloff);
        this.add(this.groundColor);
        this.add(this.occlusion);
    }


    /**
     * Returns the ambient mode (zone or hemisphere).
     */
    public Mode getMode()
    {
        return Mode.byIndex(this.mode.get());
    }


    /**
     * Returns the zone volume shape (sphere or box).
     */
    public Volume getVolume()
    {
        return Volume.byIndex(this.volume.get());
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "ambient light";
    }


    @Override
    public String getFormId()
    {
        return "ambient_light";
    }


    /**
     * Ambient fill modes.
     */
    public enum Mode
    {
        ZONE,
        HEMISPHERE;


        public static Mode byIndex(int index)
        {
            Mode[] values = values();

            return values[Math.max(0, Math.min(values.length - 1, index))];
        }
    }


    /**
     * Zone volume geometries.
     */
    public enum Volume
    {
        SPHERE,
        BOX;


        public static Volume byIndex(int index)
        {
            Volume[] values = values();

            return values[Math.max(0, Math.min(values.length - 1, index))];
        }
    }
}
