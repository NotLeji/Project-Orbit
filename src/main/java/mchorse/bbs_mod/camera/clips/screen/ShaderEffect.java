package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Data carrier for built-in or custom GLSL post-processing shader passes.
 */
public class ShaderEffect implements LayeredEffect
{
    public int layer;
    public int renderOrder;
    public ShaderPreset preset = ShaderPreset.DEEP_GLOW;
    public Link shaderLink;
    public float intensity = 1F;
    public float param1 = 0.65F;
    public float param2 = 1F;
    public float param3 = 1.4F;
    public float param4 = 0.35F;
    public int color1 = Colors.WHITE;
    public int color2 = Colors.A100;
    public float centerX = 0.5F;
    public float centerY = 0.5F;
    public float time = 0F;


    public void reset()
    {
        this.layer = 0;
        this.renderOrder = 0;
        this.preset = ShaderPreset.DEEP_GLOW;
        this.shaderLink = null;
        this.intensity = 1F;
        this.param1 = 0.65F;
        this.param2 = 1F;
        this.param3 = 1.4F;
        this.param4 = 0.35F;
        this.color1 = Colors.WHITE;
        this.color2 = Colors.A100;
        this.centerX = 0.5F;
        this.centerY = 0.5F;
        this.time = 0F;
    }


    @Override
    public int layer()
    {
        return this.layer;
    }


    @Override
    public int renderOrder()
    {
        return this.renderOrder;
    }
}
