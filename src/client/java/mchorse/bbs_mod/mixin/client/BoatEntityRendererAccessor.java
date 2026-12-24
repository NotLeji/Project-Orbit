package mchorse.bbs_mod.mixin.client;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.render.entity.BoatEntityRenderer;
import net.minecraft.client.render.entity.model.CompositeEntityModel;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(BoatEntityRenderer.class)
public interface BoatEntityRendererAccessor
{
    @Accessor("texturesAndModels")
    Map<BoatEntity.Type, Pair<Identifier, CompositeEntityModel<BoatEntity>>> bbs$getTexturesAndModels();
}
