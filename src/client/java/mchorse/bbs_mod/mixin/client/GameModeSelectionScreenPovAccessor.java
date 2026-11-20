package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.recording.GuiRecorder;
import net.minecraft.client.gui.screen.GameModeSelectionScreen;
import net.minecraft.world.GameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/**
 * Exposes selected and previous game mode indices on {@link GameModeSelectionScreen}.
 */
@Mixin(GameModeSelectionScreen.class)
public abstract class GameModeSelectionScreenPovAccessor implements GuiRecorder.GameModeAccess
{
    @Shadow
    private List<GameModeSelectionScreen.ButtonWidget> gameModeButtons;


    @Invoker("getPreviousGameMode")
    public abstract GameMode bbs$getPreviousGameMode();


    @Override
    public int bbs$getSelectedIndex()
    {
        if (this.gameModeButtons != null)
        {
            for (int i = 0; i < this.gameModeButtons.size(); i++)
            {
                if (this.gameModeButtons.get(i).isSelected())
                {
                    return i;
                }
            }
        }

        return 0;
    }


    @Override
    public int bbs$getPreviousIndex()
    {
        GameMode prev = this.bbs$getPreviousGameMode();

        if (prev == null)
        {
            return 0;
        }

        return switch (prev)
        {
            case CREATIVE -> 0;
            case SURVIVAL -> 1;
            case ADVENTURE -> 2;
            case SPECTATOR -> 3;
        };
    }
}
