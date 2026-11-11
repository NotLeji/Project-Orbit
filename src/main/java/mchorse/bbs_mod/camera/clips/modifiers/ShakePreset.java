package mchorse.bbs_mod.camera.clips.modifiers;

/**
 * Procedural camera shake presets.
 */
public enum ShakePreset
{
    GENTLE("Gentle"),
    ACTION("Action"),
    EXPLOSION("Explosion"),
    EARTHQUAKE("Earthquake"),
    ENGINE("Engine");

    private final String label;


    ShakePreset(String label)
    {
        this.label = label;
    }


    public String getLabel()
    {
        return this.label;
    }
}
