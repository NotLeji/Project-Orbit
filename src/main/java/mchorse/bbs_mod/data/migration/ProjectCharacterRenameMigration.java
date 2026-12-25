package mchorse.bbs_mod.data.migration;

import mchorse.bbs_mod.data.types.MapType;

/**
 * Format 2 &rarr; 3: rename project/character schema keys idempotently while keeping
 * existing target keys intact so re-running never overwrites migrated data.
 */
public class ProjectCharacterRenameMigration implements IDataMigration
{
    @Override
    public int getVersion()
    {
        return 2;
    }

    @Override
    public void migrate(MapType data)
    {
        if (data == null)
        {
            return;
        }

        renameKey(data, "replays", "characters");
        renameKey(data, "replay_categories", "character_categories");
        renameKey(data, "film_type", "project_type");
    }

    private static void renameKey(MapType data, String legacyKey, String targetKey)
    {
        if (data.has(legacyKey))
        {
            if (!data.has(targetKey))
            {
                data.put(targetKey, data.get(legacyKey));
            }

            data.remove(legacyKey);
        }
    }
}
