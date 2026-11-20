package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.gui.hud.ClientBossBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

/**
 * Exposes active client boss bars on {@link BossBarHud} for {@code BossBarRecorder}.
 */
@Mixin(BossBarHud.class)
public interface BossBarHudPovAccessor
{
    @Accessor("bossBars")
    public Map<UUID, ClientBossBar> bbs$getBossBars();
}
