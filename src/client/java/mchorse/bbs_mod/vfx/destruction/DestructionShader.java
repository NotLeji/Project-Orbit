package mchorse.bbs_mod.vfx.destruction;

import net.minecraft.client.gl.ShaderProgram;

/**
 * Holds custom core shader references for destruction, ballistic debris, and dome levelling.
 */
public final class DestructionShader
{
    public static ShaderProgram PROGRAM;
    public static ShaderProgram BALLISTIC;
    public static ShaderProgram DOME;


    private DestructionShader()
    {}
}
