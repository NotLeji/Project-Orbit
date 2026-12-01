package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.l10n.keys.IKey;

/**
 * User-facing lip-sync exception carrying a localized message key.
 */
public class LipSyncException extends Exception
{
    public final IKey message;


    public LipSyncException(IKey message, Throwable cause)
    {
        super(message.get(), cause);

        this.message = message;
    }
}
