package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import net.minecraft.block.BlockState;
import org.joml.Vector3f;

/**
 * One captured block of a destruction form: its position relative to the structure origin
 * plus its block state, biome tint, and captured pre-cut lightmap coordinates.
 */
public class DestructionBlock extends ValueGroup
{
    public final ValueInt x = new ValueInt("x", 0);
    public final ValueInt y = new ValueInt("y", 0);
    public final ValueInt z = new ValueInt("z", 0);
    public final ValueBlockState state = new ValueBlockState("state");
    public final ValueInt tint = new ValueInt("tint", -1);
    public final ValueInt light = new ValueInt("light", -1);


    public DestructionBlock(String id)
    {
        super(id);

        this.add(this.x);
        this.add(this.y);
        this.add(this.z);
        this.add(this.state);
        this.add(this.tint);
        this.add(this.light);
    }


    public Vector3f position()
    {
        return new Vector3f(this.x.get(), this.y.get(), this.z.get());
    }


    public BlockState blockState()
    {
        return this.state.get();
    }
}
