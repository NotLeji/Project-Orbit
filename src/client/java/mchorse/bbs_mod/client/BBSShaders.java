package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.lezylight.render.DustPass;
import mchorse.bbs_mod.lezylight.render.FlarePass;
import mchorse.bbs_mod.lezylight.render.LightCompositor;
import mchorse.bbs_mod.lezylight.render.VolumetricPass;
import mchorse.bbs_mod.lezylight.shadow.ShadowMapper;
import mchorse.bbs_mod.vfx.beam.BeamHeat;
import mchorse.bbs_mod.vfx.beam.BeamVolume;
import mchorse.bbs_mod.vfx.destruction.DestructionShader;
import mchorse.bbs_mod.vfx.dome.DomeLevelVAO;
import mchorse.bbs_mod.vfx.dome.DomeVolume;
import mchorse.bbs_mod.vfx.explosion.CracksVolume;
import mchorse.bbs_mod.vfx.explosion.ExplosionSmokeVolume;
import mchorse.bbs_mod.vfx.explosion.SmokeVolume;
import mchorse.bbs_mod.vfx.impact.ImpactShader;
import mchorse.bbs_mod.vfx.smear.SmearDissolveShader;
import mchorse.bbs_mod.vfx.wind.WindVolume;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.util.Optional;

public class BBSShaders
{
    private static ShaderProgram model;
    private static ShaderProgram multiLink;
    private static ShaderProgram subtitles;
    private static ShaderProgram censor;
    private static ShaderProgram selection;
    private static ShaderProgram pixelArt;
    private static ShaderProgram pixelArtText;
    private static ShaderProgram pixelArtTextIntensity;

    private static ShaderProgram pickerPreview;
    private static ShaderProgram pickerBillboard;
    private static ShaderProgram pickerBillboardNoShading;
    private static ShaderProgram pickerParticles;
    private static ShaderProgram pickerModels;

    private static ShaderProgram lightComposite;
    private static ShaderProgram lightVolumetric;
    private static ShaderProgram lightVolumetricUp;
    private static ShaderProgram lightGlass;
    private static ShaderProgram lightDust;
    private static ShaderProgram lightFlare;

    static
    {
        setup();
    }

    public static void setup()
    {
        if (model != null) model.close();
        if (subtitles != null) subtitles.close();
        if (censor != null) censor.close();
        if (selection != null) selection.close();
        if (pixelArt != null) pixelArt.close();
        if (pixelArtText != null) pixelArtText.close();
        if (pixelArtTextIntensity != null) pixelArtTextIntensity.close();

        if (pickerPreview != null) pickerPreview.close();
        if (pickerBillboard != null) pickerBillboard.close();
        if (pickerBillboardNoShading != null) pickerBillboardNoShading.close();
        if (pickerParticles != null) pickerParticles.close();
        if (pickerModels != null) pickerModels.close();

        if (lightComposite != null) lightComposite.close();
        if (lightVolumetric != null) lightVolumetric.close();
        if (lightVolumetricUp != null) lightVolumetricUp.close();
        if (lightGlass != null) lightGlass.close();
        if (lightDust != null) lightDust.close();
        if (lightFlare != null) lightFlare.close();

        try
        {
            ResourceFactory factory = new ProxyResourceFactory(MinecraftClient.getInstance().getResourceManager());

            model = new ShaderProgram(factory, "model", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            multiLink = new ShaderProgram(factory, "multilink", VertexFormats.POSITION_TEXTURE_COLOR);
            subtitles = new ShaderProgram(factory, "subtitles", VertexFormats.POSITION_TEXTURE_COLOR);
            censor = new ShaderProgram(factory, "censor", VertexFormats.POSITION_TEXTURE_COLOR);
            selection = new ShaderProgram(factory, "selection", VertexFormats.POSITION_TEXTURE_COLOR);

            pickerPreview = new ShaderProgram(factory, "picker_preview", VertexFormats.POSITION_TEXTURE_COLOR);
            pickerBillboard = new ShaderProgram(factory, "picker_billboard", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            pickerBillboardNoShading = new ShaderProgram(factory, "picker_billboard_no_shading", VertexFormats.POSITION_TEXTURE_LIGHT_COLOR);
            pickerParticles = new ShaderProgram(factory, "picker_particles", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
            pickerModels = new ShaderProgram(factory, "picker_models", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        }
        catch (IOException e)
        {
            e.printStackTrace();
        }

        /* Kept in a try of their own: these are a cosmetic nicety, and a driver
         * that refuses to compile them must not take the shaders the editor
         * can't work without (bone picking, models) down with them. Everything
         * asking for these falls back to vanilla's programs when they're null. */
        try
        {
            ResourceFactory factory = new ProxyResourceFactory(MinecraftClient.getInstance().getResourceManager());

            pixelArt = new ShaderProgram(factory, "pixelart", VertexFormats.POSITION_TEXTURE_COLOR);
            pixelArtText = new ShaderProgram(factory, "pixelart_text", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
            pixelArtTextIntensity = new ShaderProgram(factory, "pixelart_text_intensity", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
        }
        catch (IOException e)
        {
            /* All or nothing: text must not end up half swapped */
            if (pixelArt != null) pixelArt.close();
            if (pixelArtText != null) pixelArtText.close();
            if (pixelArtTextIntensity != null) pixelArtTextIntensity.close();

            pixelArt = pixelArtText = pixelArtTextIntensity = null;

            e.printStackTrace();
        }

        /* Kept isolated from core BBS shaders so LezyLight programs never take editor picking down. */
        try
        {
            ResourceFactory factory = new ProxyResourceFactory(MinecraftClient.getInstance().getResourceManager());

            lightComposite = new ShaderProgram(factory, "light_composite", VertexFormats.POSITION);
            lightVolumetric = new ShaderProgram(factory, "light_volumetric", VertexFormats.POSITION);
            lightVolumetricUp = new ShaderProgram(factory, "light_volumetric_up", VertexFormats.POSITION);
            lightGlass = new ShaderProgram(factory, "light_glass", VertexFormats.POSITION_COLOR);
            lightDust = new ShaderProgram(factory, "light_dust", VertexFormats.POSITION_TEXTURE);
            lightFlare = new ShaderProgram(factory, "light_flare", VertexFormats.POSITION);
        }
        catch (IOException e)
        {
            if (lightComposite != null) lightComposite.close();
            if (lightVolumetric != null) lightVolumetric.close();
            if (lightVolumetricUp != null) lightVolumetricUp.close();
            if (lightGlass != null) lightGlass.close();
            if (lightDust != null) lightDust.close();
            if (lightFlare != null) lightFlare.close();

            lightComposite = lightVolumetric = lightVolumetricUp = lightGlass = lightDust = lightFlare = null;

            e.printStackTrace();
        }

        LightCompositor.setShader(lightComposite);
        VolumetricPass.setShader(lightVolumetric);
        VolumetricPass.setUpShader(lightVolumetricUp);
        ShadowMapper.setGlassShader(lightGlass);
        DustPass.setShader(lightDust);
        FlarePass.setShader(lightFlare);
        SmearDissolveShader.build();
        ImpactShader.build();
        loadVfxVolumetricShaders();
    }


    private static void loadVfxVolumetricShaders()
    {
        ResourceFactory factory = createProxyFactory(MinecraftClient.getInstance().getResourceManager());

        BeamHeat.PROGRAM = loadVfxShader(factory, "beam_heat", VertexFormats.POSITION_TEXTURE_COLOR);
        BeamVolume.PROGRAM = loadVfxShader(factory, "beam_volume", VertexFormats.POSITION_TEXTURE);
        DomeVolume.PROGRAM = loadVfxShader(factory, "dome_volume", VertexFormats.POSITION_TEXTURE);
        DomeLevelVAO.PROGRAM = loadVfxShader(factory, "dome_level_inst", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        DestructionShader.DOME = DomeLevelVAO.PROGRAM;
        DestructionShader.PROGRAM = loadVfxShader(factory, "destruction_box", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        DestructionShader.BALLISTIC = loadVfxShader(factory, "destruction_ballistic", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        CracksVolume.PROGRAM = loadVfxShader(factory, "cracks_volume", VertexFormats.POSITION_TEXTURE);
        SmokeVolume.PROGRAM = loadVfxShader(factory, "smoke_volume", VertexFormats.POSITION_TEXTURE);
        ExplosionSmokeVolume.PROGRAM = loadVfxShader(factory, "explosion_smoke", VertexFormats.POSITION_TEXTURE);
        WindVolume.PROGRAM = loadVfxShader(factory, "wind_volume", VertexFormats.POSITION_TEXTURE);
    }


    private static ShaderProgram loadVfxShader(ResourceFactory factory, String name, net.minecraft.client.render.VertexFormat format)
    {
        try
        {
            return new ShaderProgram(factory, name, format);
        }
        catch (IOException e)
        {
            e.printStackTrace();

            return null;
        }
    }

    public static ShaderProgram getModel()
    {
        if (SmearRenderState.active && SmearRenderState.dissolve > 0F)
        {
            ShaderProgram dissolve = SmearDissolveShader.get();

            if (dissolve != null)
            {
                return dissolve;
            }
        }

        return model;
    }

    public static ShaderProgram getMultilinkProgram()
    {
        return multiLink;
    }

    public static ShaderProgram getSubtitlesProgram()
    {
        return subtitles;
    }

    public static ShaderProgram getCensorProgram()
    {
        return censor;
    }

    public static ShaderProgram getSelectionProgram()
    {
        return selection;
    }

    /**
     * Textured UI quads with the seam between texels smoothed, for when the
     * interface is drawn at a fractional scale (see the shader's own comment).
     */
    public static ShaderProgram getPixelArtProgram()
    {
        return pixelArt;
    }

    public static ShaderProgram getPixelArtTextProgram()
    {
        return pixelArtText;
    }

    public static ShaderProgram getPixelArtTextIntensityProgram()
    {
        return pixelArtTextIntensity;
    }

    public static ShaderProgram getPickerPreviewProgram()
    {
        return pickerPreview;
    }

    public static ShaderProgram getPickerBillboardProgram()
    {
        return pickerBillboard;
    }

    public static ShaderProgram getPickerBillboardNoShadingProgram()
    {
        return pickerBillboardNoShading;
    }

    public static ShaderProgram getPickerParticlesProgram()
    {
        return pickerParticles;
    }

    public static ShaderProgram getPickerModelsProgram()
    {
        return pickerModels;
    }

    public static ShaderProgram getLightCompositeProgram()
    {
        return lightComposite;
    }

    public static ShaderProgram getLightVolumetricProgram()
    {
        return lightVolumetric;
    }

    public static ShaderProgram getLightVolumetricUpProgram()
    {
        return lightVolumetricUp;
    }

    public static ShaderProgram getLightGlassProgram()
    {
        return lightGlass;
    }

    public static ShaderProgram getLightDustProgram()
    {
        return lightDust;
    }

    public static ShaderProgram getLightFlareProgram()
    {
        return lightFlare;
    }

    public static ResourceFactory createProxyFactory(ResourceManager manager)
    {
        return new ProxyResourceFactory(manager);
    }


    private static class ProxyResourceFactory implements ResourceFactory
    {
        private ResourceManager manager;

        public ProxyResourceFactory(ResourceManager manager)
        {
            this.manager = manager;
        }

        @Override
        public Optional<Resource> getResource(Identifier id)
        {
            if (id.getPath().contains("/core/"))
            {
                return this.manager.getResource(Identifier.of(BBSMod.MOD_ID, id.getPath()));
            }

            /* #moj_import always resolves in the minecraft namespace, so our own
             * includes have to be looked up in BBS first, vanilla's second */
            if (id.getPath().contains("/include/"))
            {
                Optional<Resource> resource = this.manager.getResource(Identifier.of(BBSMod.MOD_ID, id.getPath()));

                if (resource.isPresent())
                {
                    return resource;
                }
            }

            return this.manager.getResource(id);
        }
    }
}
