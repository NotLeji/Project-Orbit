package mchorse.bbs_mod.vfx.smear;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormats;

import java.io.IOException;

/**
 * Model shader copy with a {@code Dissolve} uniform for smear-frame copies.
 */
public final class SmearDissolveShader
{
    private static ShaderProgram program;


    public static ShaderProgram get()
    {
        return program;
    }


    public static void build()
    {
        if (program != null)
        {
            program.close();
            program = null;
        }

        try
        {
            program = new ShaderProgram(
                BBSShaders.createProxyFactory(MinecraftClient.getInstance().getResourceManager()),
                "model_dissolve",
                VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        }
        catch (IOException e)
        {
            BBSLog.error("VFX_SHADER", "COMPILE_FAIL", e, "shader", "model_dissolve");
        }
    }


    private SmearDissolveShader()
    {}
}
