package mchorse.bbs_mod.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mchorse.bbs_mod.pov.hand.HandPlaybackSession;
import mchorse.bbs_mod.pov.hand.PovHandMatrices;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.pov.hand.PovItemPose;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routes first-person held item rendering through {@link PovHandRenderer},
 * {@link HandPlaybackSession}, and {@link PovItemPose} during POV playback and editor preview.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererPovMixin implements PovHandRenderer.HeldItemAccessor
{
    @Invoker("renderFirstPersonItem")
    @Override
    public abstract void bbs$renderFirstPersonItem(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light);


    @Accessor("equipProgressMainHand")
    @Override
    public abstract float bbs$getEquipProgressMainHand();


    @Accessor("equipProgressOffHand")
    @Override
    public abstract float bbs$getEquipProgressOffHand();


    @Inject(
        method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void bbsPov$onRenderItem(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate vertexConsumers, ClientPlayerEntity player, int light, CallbackInfo ci)
    {
        if (PovHandRenderer.shouldRenderInGame())
        {
            ci.cancel();
        }
    }


    @WrapOperation(
        method = "renderFirstPersonItem",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;isUsingSpyglass()Z")
    )
    private boolean bbsPov$neverHideSpyglassHand(AbstractClientPlayerEntity player, Operation<Boolean> original)
    {
        if (HandPlaybackSession.isActive())
        {
            return false;
        }

        return original.call(player);
    }


    @WrapOperation(
        method = "renderFirstPersonItem",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;getMainArm()Lnet/minecraft/util/Arm;")
    )
    private Arm bbsPov$overrideMainArm(AbstractClientPlayerEntity player, Operation<Arm> original)
    {
        if (HandPlaybackSession.isActive())
        {
            return HandPlaybackSession.getMainArm();
        }

        return original.call(player);
    }


    @WrapOperation(
        method = "renderFirstPersonItem",
        at = @At(value = "FIELD", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;offHand:Lnet/minecraft/item/ItemStack;")
    )
    private ItemStack bbsPov$overrideOffhandField(HeldItemRenderer instance, Operation<ItemStack> original)
    {
        if (HandPlaybackSession.isActive() && HandPlaybackSession.getCurrentState() != null)
        {
            ItemStack off = HandPlaybackSession.getCurrentState().offHandItem;

            return off == null ? ItemStack.EMPTY : off;
        }

        return original.call(instance);
    }


    @Inject(method = "renderArm", at = @At("HEAD"), cancellable = true)
    private void bbsPov$onRenderArm(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, Arm arm, CallbackInfo ci)
    {
        if (HandPlaybackSession.isActive())
        {
            PovHandRenderer.renderHeldItemArm(matrices, light, arm);
            ci.cancel();
        }
    }


    @Inject(method = "renderArmHoldingItem", at = @At("HEAD"), cancellable = true)
    private void bbsPov$onRenderArmHoldingItem(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, float equipProgress, float swingProgress, Arm arm, CallbackInfo ci)
    {
        if (HandPlaybackSession.isActive())
        {
            matrices.push();
            PovHandRenderer.applyBareArmTransform(matrices, arm, equipProgress, swingProgress);
            PovHandRenderer.renderHeldItemArm(matrices, light, arm);
            matrices.pop();
            ci.cancel();
        }
    }


    @WrapOperation(
        method = "renderFirstPersonItem",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V")
    )
    private void bbsPov$applyItemPose(HeldItemRenderer instance, LivingEntity entity, ItemStack stack, ModelTransformationMode mode, boolean leftHanded, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, Operation<Void> original)
    {
        if (HandPlaybackSession.isActive())
        {
            Hand activeHand = PovHandRenderer.getActiveRenderHand();

            if (!PovItemPose.isVisible(HandPlaybackSession.getCurrentState(), activeHand))
            {
                return;
            }

            String virtualBone = PovItemPose.getVirtualBone(activeHand);

            PovHandMatrices.putOrigin(virtualBone, matrices.peek().getPositionMatrix());
            matrices.push();
            PovItemPose.apply(matrices, HandPlaybackSession.getCurrentState(), activeHand);
            PovHandRenderer.putItemGizmoMatrix(virtualBone, matrices, stack, mode, leftHanded);
            original.call(instance, entity, stack, mode, leftHanded, matrices, vertexConsumers, light);
            matrices.pop();

            return;
        }

        original.call(instance, entity, stack, mode, leftHanded, matrices, vertexConsumers, light);
    }
}
