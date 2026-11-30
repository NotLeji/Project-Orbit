package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.settings.values.core.ValueStableList;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.factory.MapFactory;

public class Replays extends ValueStableList<Replay>
{
    private MapFactory<Clip, ClipFactoryData> actionFactory;
    private boolean customActionFactory;


    public Replays(String id)
    {
        super(id);
    }


    public Replays(String id, MapFactory<Clip, ClipFactoryData> actionFactory)
    {
        super(id);

        this.actionFactory = actionFactory;
        this.customActionFactory = true;
    }


    public Replay addReplay()
    {
        Replay replay = this.customActionFactory ? new Replay("", this.actionFactory) : new Replay("");

        this.preNotify();
        this.add(replay);
        this.postNotify();

        return replay;
    }

    public Replay getById(String id)
    {
        return (Replay) this.get(id);
    }

    public void remove(Replay replay)
    {
        int index = CollectionUtils.getIndex(this.list, replay);

        if (CollectionUtils.inRange(this.list, index))
        {
            this.preNotify();
            this.list.remove(index);
            this.postNotify();
        }
    }

    @Override
    protected Replay create(String id)
    {
        return this.customActionFactory ? new Replay(id, this.actionFactory) : new Replay(id);
    }
}
