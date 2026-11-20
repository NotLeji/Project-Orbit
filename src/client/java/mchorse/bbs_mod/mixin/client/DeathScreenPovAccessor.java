package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes death screen message and death-timer ticks for {@code MenuRecorder}.
 */
@Mixin(DeathScreen.class)
public interface DeathScreenPovAccessor
{
    @Accessor("message")
    public Text bbs$getMessage();

    @Accessor("ticksSinceDeath")
    public int bbs$getTicksSinceDeath();
}
