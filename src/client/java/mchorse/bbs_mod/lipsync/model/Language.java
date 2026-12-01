package mchorse.bbs_mod.lipsync.model;

import mchorse.bbs_mod.lipsync.LipSyncKeys;

import java.util.List;

/**
 * A speech language definition loaded from {@code lipsync/languages.json}.
 */
public record Language(String code, String name, List<String> game, String letters)
{
    public static final String AUTO_CODE = "auto";


    public boolean isAuto()
    {
        return AUTO_CODE.equalsIgnoreCase(this.code);
    }


    /**
     * Returns display text for pickers, e.g. {@code Bahasa Indonesia (id)} or localized Auto-detect.
     */
    public String label()
    {
        if (this.isAuto())
        {
            String translated = LipSyncKeys.CONFIG_LANGUAGE_AUTO.get();

            if (translated != null && !translated.equals("lipsync.config.speech.language.auto"))
            {
                return translated + " (" + this.code + ")";
            }
        }

        return this.name + " (" + this.code + ")";
    }


    @Override
    public String toString()
    {
        return this.code;
    }
}
