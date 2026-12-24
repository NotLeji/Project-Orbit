package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.entity.MinecartEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecartEntityRenderer.class)
public interface MinecartEntityRendererAccessor
{
    @Accessor("model")
    EntityModel<?> bbs$getModel();
}
