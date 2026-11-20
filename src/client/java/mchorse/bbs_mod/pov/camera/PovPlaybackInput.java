package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.ui.framework.UIScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameModeSelectionScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import org.lwjgl.glfw.GLFW;

/**
 * Blocks live player keyboard, character, attack, item-use, and vanilla screen input during POV playback
 * while leaving {@code keyPlayFilm}, {@code keyRecordVideo} (F4), and {@code togglePerspectiveKey} (F5) active.
 */
public class PovPlaybackInput
{
    public static boolean isPlaybackActive()
    {
        return BBSModClient.getFilms().getRecorder() == null && PovPlaybackContext.getActive() != null;
    }


    public static boolean isInputLocked()
    {
        if (!isPlaybackActive())
        {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        return mc != null && !(mc.currentScreen instanceof UIScreen);
    }


    public static boolean shouldCancelKey(int key, int scancode, int action)
    {
        if (!isInputLocked() || action == GLFW.GLFW_RELEASE)
        {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        KeyBinding playKey = BBSModClient.getKeyPlayFilm();
        KeyBinding recordVideoKey = BBSModClient.getKeyRecordVideo();
        KeyBinding perspectiveKey = mc != null && mc.options != null ? mc.options.togglePerspectiveKey : null;

        return !matches(playKey, key, scancode)
            && !matches(recordVideoKey, key, scancode)
            && !matches(perspectiveKey, key, scancode);
    }


    public static void tick(MinecraftClient mc)
    {
        if (mc == null || !isPlaybackActive())
        {
            return;
        }

        Screen screen = mc.currentScreen;

        if (screen instanceof HandledScreen<?> || screen instanceof BookScreen || screen instanceof GameModeSelectionScreen)
        {
            if (mc.player != null && screen instanceof HandledScreen<?>)
            {
                mc.player.closeHandledScreen();
            }
            else
            {
                mc.setScreen(null);
            }
        }
    }


    private static boolean matches(KeyBinding binding, int key, int scancode)
    {
        return binding != null && binding.matchesKey(key, scancode);
    }
}
