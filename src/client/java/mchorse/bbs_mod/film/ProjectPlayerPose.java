package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.EntityState;
import net.minecraft.entity.EntityPose;

import java.util.List;
import java.util.Map;

/** The recorded pose of a player currently driven by a world film, including a paused film. */
public record ProjectPlayerPose(boolean sneaking, EntityPose pose)
{
    /**
     * Resolve ownership afresh so stopping, seeking or replacing a film cannot leave an override
     * behind. Frozen editor frames have no actors and must not hide a playing controller of the
     * same film. The last applicable replay wins, just as in BaseFilmController.updateEndWorld.
     */
    public static ProjectPlayerPose get(int entityId)
    {
        Projects films = BBSModClient.getFilms();

        if (films == null)
        {
            return null;
        }

        List<BaseProjectController> controllers = films.getControllers();

        for (int c = controllers.size() - 1; c >= 0; c--)
        {
            BaseProjectController controller = controllers.get(c);
            Map<String, Integer> actors = controller.getActors();

            if (actors == null || !actors.containsValue(entityId))
            {
                continue;
            }

            List<Character> replays = controller.film.replays.getList();

            for (int i = replays.size() - 1; i >= 0; i--)
            {
                Character replay = replays.get(i);
                Integer actorId = actors.get(replay.getId());

                if (actorId == null || actorId != entityId || i == controller.exception
                    || !replay.enabled.get() || !controller.getEntities().containsKey(replay.getId()))
                {
                    continue;
                }

                int tick = replay.getTick(controller.getTick());
                boolean sneaking = EntityState.isOn(replay.keyframes.state(EntityState.SNEAKING).interpolate(tick));
                boolean swimming = EntityState.isOn(replay.keyframes.state(EntityState.SWIMMING).interpolate(tick));
                boolean gliding = EntityState.isOn(replay.keyframes.state(EntityState.GLIDING).interpolate(tick));

                return new ProjectPlayerPose(sneaking, EntityState.pose(gliding, swimming, sneaking));
            }
        }

        return null;
    }
}
