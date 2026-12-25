package mchorse.bbs_mod.mcp.workspace;

import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.LookTrack;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import java.util.Map;

/**
 * Isolated client film controller for the AI workspace; renders only inside offscreen AI vision passes.
 */
public class McpProjectController extends BaseProjectController
{
    private int cursorTick;
    private float subTickTransition;


    public static float evaluateReplayTick(int tick, float subTick)
    {
        return tick + subTick;
    }


    public McpProjectController(Project film)
    {
        super(film);

        this.paused = true;
        this.createEntities();
        this.updateEntities(0);
    }


    @Override
    public Map<String, Integer> getActors()
    {
        return null;
    }


    @Override
    public int getTick()
    {
        return this.cursorTick;
    }


    public float getSubTickTransition()
    {
        return this.subTickTransition;
    }


    public void setPaused(boolean paused)
    {
        this.paused = paused;
    }


    public void seek(int tick, float subTick)
    {
        this.cursorTick = Math.max(0, tick);
        this.subTickTransition = Math.max(0F, Math.min(1F, subTick));
        this.updateEntities(this.cursorTick);
    }


    @Override
    protected boolean canUpdate(int i, Character replay, IEntity entity, UpdateMode updateMode)
    {
        return i != this.exception;
    }


    @Override
    protected void applyReplay(Character replay, int ticks, IEntity entity)
    {
        super.applyReplay(replay, ticks, entity);

        if (this.paused && this.subTickTransition > 0F)
        {
            float evalTick = evaluateReplayTick(ticks, this.subTickTransition);
            replay.keyframes.apply(evalTick, entity);
            LookTrack.applyLiveLookAt(replay, this.replays(), this.getTick(), entity, null);
        }

        if (this.paused)
        {
            entity.setPrevX(entity.getX());
            entity.setPrevY(entity.getY());
            entity.setPrevZ(entity.getZ());
            entity.setPrevYaw(entity.getYaw());
            entity.setPrevHeadYaw(entity.getHeadYaw());
            entity.setPrevBodyYaw(entity.getBodyYaw());
            entity.setPrevPitch(entity.getPitch());
        }
    }


    @Override
    protected float getTransition(IEntity entity, float transition)
    {
        return this.paused ? this.subTickTransition : transition;
    }


    @Override
    public boolean protectsFromEvaluationBudget(Character replay, IEntity entity)
    {
        return true;
    }


    @Override
    public void render(WorldRenderContext context)
    {
        if (!McpVisionRenderer.isRendering())
        {
            return;
        }

        float transition = this.paused ? this.subTickTransition : context.tickCounter().getTickDelta(false);
        this.startRenderFrame(transition);
        super.render(context);
    }
}
