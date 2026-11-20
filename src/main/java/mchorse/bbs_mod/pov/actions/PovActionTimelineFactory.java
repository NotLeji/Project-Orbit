package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Registers all POV action clip types onto {@link RecordedPovActions#FACTORY}.
 */
public final class PovActionTimelineFactory
{
    private static boolean initialized;


    /**
     * Registers all POV action clips onto {@link RecordedPovActions#FACTORY} idempotently.
     */
    public static void setup()
    {
        if (initialized)
        {
            return;
        }

        initialized = true;

        RecordedPovActions.FACTORY
            .register(Link.bbs("gui"), GuiPovActionClip.class, new ClipFactoryData(Icons.LAYOUT, 0x55ffaa))
            .register(Link.bbs("chat"), ChatPovActionClip.class, new ClipFactoryData(Icons.BUBBLE, Colors.YELLOW))
            .register(Link.bbs("boss_bar"), BossBarPovActionClip.class, new ClipFactoryData(Icons.EXCLAMATION, Colors.MAGENTA))
            .register(Link.bbs("toast"), ToastPovActionClip.class, new ClipFactoryData(Icons.FIVE_STAR, Colors.GREEN))
            .register(Link.bbs("status_effects"), StatusEffectsPovActionClip.class, new ClipFactoryData(Icons.HEART_ALT, Colors.CYAN))
            .register(Link.bbs("screen_effect"), ScreenEffectPovActionClip.class, new ClipFactoryData(Icons.FADING, 0xff5555))
            .register(Link.bbs("view_particle"), ViewParticlePovActionClip.class, new ClipFactoryData(Icons.SPHERE, 0x77ccff))
            .register(Link.bbs("particle_effect"), ParticleEffectPovActionClip.class, new ClipFactoryData(Icons.PARTICLE, 0x55aaff))
            .register(Link.bbs("menu"), MenuPovActionClip.class, new ClipFactoryData(Icons.PROPERTIES, Colors.ORANGE))
            .register(Link.bbs("camera_shake"), CameraShakePovActionClip.class, new ClipFactoryData(Icons.EXCHANGE, Colors.RED));
    }


    private PovActionTimelineFactory()
    {}
}
