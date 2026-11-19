package mchorse.bbs_mod.lezylight;

import java.util.UUID;

/**
 * Stable identity of an authored lamp, preventing identity-churn flicker when BBS recreates form
 * instances on edits, drags, or pause refreshes.
 */
public final class LampKey
{
    private final Object host;
    private final String formId;
    private final int hash;


    /**
     * Actor/entity lamp anchored by the Minecraft entity's UUID (value equality across recreations).
     */
    public static LampKey ofUuid(UUID uuid, String formId)
    {
        return new LampKey(uuid, formId);
    }


    /**
     * Lamp on another IEntity implementation anchored by wrapper identity.
     */
    public static LampKey ofEntity(Object wrapper, String formId)
    {
        return new LampKey(wrapper, formId);
    }


    /**
     * Anonymous lamp (no host in context) anchored by the form instance.
     */
    public static LampKey ofForm(Object form, String formId)
    {
        return new LampKey(form, formId);
    }


    private LampKey(Object host, String formId)
    {
        this.host = host;
        this.formId = formId;
        this.hash = 31 * host.hashCode() + formId.hashCode();
    }


    /**
     * Whether the host uses value-identity UUID (survives form and wrapper recreation).
     */
    public boolean stableHost()
    {
        return this.host instanceof UUID;
    }


    @Override
    public boolean equals(Object other)
    {
        return other instanceof LampKey key
            && key.formId.equals(this.formId)
            && key.host.equals(this.host);
    }


    @Override
    public int hashCode()
    {
        return this.hash;
    }


    @Override
    public String toString()
    {
        return "LampKey[" + this.host.getClass().getSimpleName() + "#" + this.formId + "]";
    }
}
