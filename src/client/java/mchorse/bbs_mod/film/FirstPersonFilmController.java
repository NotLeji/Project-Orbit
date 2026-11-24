package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.pov.camera.PovFirstPersonModel;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

public class FirstPersonFilmController extends WorldFilmController
{
    public FirstPersonFilmController(Film film)
    {
        super(film);
    }

    @Override
    protected void renderEntity(WorldRenderContext context, Replay replay, IEntity entity)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            super.renderEntity(context, replay, entity);

            return;
        }

        if (PovFirstPersonModel.isPlaybackHiddenOrFirstPerson(replay))
        {
            PovPlaybackContext playback = PovPlaybackContext.getActive();
            float transition = this.getTransition(entity, context.tickCounter().getTickDelta(false));
            float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, transition);
            float exactTick = replay.getTick(cursor);
            float clipRelTick = playback.povClip == null ? 0F : cursor - playback.povClip.tick.get();

            if (PovFirstPersonModel.isFirstPersonModelActive(playback.povClip, clipRelTick, replay, exactTick))
            {
                try (PovFirstPersonModel.Scope ignored = PovFirstPersonModel.suppressHead(entity.getForm()))
                {
                    super.renderEntity(context, replay, entity);
                }
            }
            else if ((playback.povClip == null || playback.povClip.isHandsActive(clipRelTick))
                && !PovHudRenderer.isSpectatorMode(playback.povClip, clipRelTick, replay, exactTick))
            {
                boolean cameraShake = playback.povClip == null || playback.povClip.cameraShake.get();

                PovHandRenderer.renderWorldSpace(context, replay, entity, exactTick, transition, playback.controller.paused, cameraShake);
            }

            return;
        }

        if (replay.fp.get())
        {
            return;
        }

        super.renderEntity(context, replay, entity);
    }
}