package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.lezylight.shadow.OccluderCache;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public class WorldMixin
{
    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
    public void onGetRainGradient(CallbackInfoReturnable<Float> info)
    {
        Double rainFactor = BBSRendering.getWeather();

        if (rainFactor != null)
        {
            info.setReturnValue(rainFactor.floatValue());
        }
    }

    @Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z", at = @At("RETURN"))
    private void bbs$onBlockStateChanged(BlockPos pos, BlockState state, int flags, int maxUpdateDepth, CallbackInfoReturnable<Boolean> cir)
    {
        World self = (World) (Object) this;

        if (self.isClient && cir.getReturnValue())
        {
            OccluderCache.invalidateAt(pos.getX(), pos.getY(), pos.getZ());

            if (state.isAir())
            {
                LightRegistry.clearPersistedAtBlock(pos);
            }
        }
    }
}