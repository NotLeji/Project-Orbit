package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.PreviewSnap;
import mchorse.bbs_mod.forms.structure.StructureWand;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.pov.camera.PovPlaybackInput;
import mchorse.bbs_mod.ui.framework.UIScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The structure wand takes the mouse buttons here, before the game decides what a click means:
 * this is the one place a click passes through whether it lands on a block, an entity or the air,
 * and the wand must act the same on all three.
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void bbs$clearPersistedLightsOnScreenClose(Screen screen, CallbackInfo ci)
    {
        MinecraftClient self = (MinecraftClient) (Object) this;

        if (self.currentScreen instanceof UIScreen && !(screen instanceof UIScreen))
        {
            LightRegistry.clearAllPersisted();
        }
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    public void wandAttack(CallbackInfoReturnable<Boolean> cir)
    {
        if (PovPlaybackInput.isPlaybackActive() || PreviewSnap.blocksInteractions() || StructureWand.onAttack())
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    public void wandUse(CallbackInfo ci)
    {
        if (PovPlaybackInput.isPlaybackActive() || PreviewSnap.blocksInteractions() || StructureWand.onUse())
        {
            ci.cancel();
        }
    }
}
