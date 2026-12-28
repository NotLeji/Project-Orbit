package mchorse.bbs_mod.mixin.client;

import net.minecraft.block.WoodType;
import net.minecraft.client.gui.screen.ingame.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes live sign text lines, active row, wood type, side, and open ticks on {@link AbstractSignEditScreen}.
 */
@Mixin(AbstractSignEditScreen.class)
public interface AbstractSignEditScreenPovAccessor
{
    @Accessor("messages")
    public String[] bbs$getMessages();

    @Accessor("currentRow")
    public int bbs$getCurrentRow();

    @Accessor("signType")
    public WoodType bbs$getSignType();

    @Accessor("front")
    public boolean bbs$isFront();

    @Accessor("ticksSinceOpened")
    public int bbs$getTicksSinceOpened();
}
