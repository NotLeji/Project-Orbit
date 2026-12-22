package mchorse.bbs_mod.vfx.destruction;

import net.minecraft.client.gl.ShaderProgram;

/**
 * Holds the custom {@code destruction_box}, {@code destruction_ballistic}, and
 * {@code dome_level_inst} core shaders loaded in {@code BBSShaders}.
 */
public final class DestructionShader
{
    public static ShaderProgram PROGRAM;
    public static ShaderProgram BALLISTIC;
    public static ShaderProgram DOME;


    private DestructionShader()
    {}
}
