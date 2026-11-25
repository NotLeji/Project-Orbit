package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.SleepManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(SleepManager.class)
public class SleepManagerMixin
{
    @ModifyVariable(method = {"update", "canResetTime"}, at = @At("HEAD"), argsOnly = true)
    private List<ServerPlayerEntity> bbs$excludeAiAgents(List<ServerPlayerEntity> players)
    {
        return McpAgentManager.filterNonAgentPlayers(players);
    }
}
