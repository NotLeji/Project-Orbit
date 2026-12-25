package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.settings.values.core.ValueStableList;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.factory.MapFactory;

public class Characters extends ValueStableList<Character>
{
    private MapFactory<Clip, ClipFactoryData> actionFactory;
    private boolean customActionFactory;


    public Characters(String id)
    {
        super(id);
    }


    public Characters(String id, MapFactory<Clip, ClipFactoryData> actionFactory)
    {
        super(id);

        this.actionFactory = actionFactory;
        this.customActionFactory = true;
    }


    public Character addReplay()
    {
        Character replay = this.customActionFactory ? new Character("", this.actionFactory) : new Character("");

        this.preNotify();
        this.add(replay);
        this.postNotify();

        return replay;
    }

    public Character getById(String id)
    {
        return (Character) this.get(id);
    }

    public void remove(Character replay)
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
    protected Character create(String id)
    {
        return this.customActionFactory ? new Character(id, this.actionFactory) : new Character(id);
    }
}
