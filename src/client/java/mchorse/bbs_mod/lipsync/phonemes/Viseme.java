package mchorse.bbs_mod.lipsync.phonemes;

import mchorse.bbs_mod.utils.colors.Color;

/**
 * Mouth shapes animated by lip sync, doubling as pose names and keyframe color markers.
 */
public enum Viseme
{
    IDLE("idle", 0x8A94A6),
    B("b", 0xFF5C7A),
    D("d", 0xFFB547),
    EE("ee", 0xF2DA4B),
    A("a", 0x4CD07D),
    O("o", 0x3FC1E0),
    U("u", 0x4F8DFF),
    F("f", 0xB77CFF),
    L("l", 0xFF7AD9);

    private static final Viseme[][] FALLBACKS = new Viseme[values().length][];

    public final String id;
    public final int rgb;

    static
    {
        FALLBACKS[IDLE.ordinal()] = new Viseme[] {};
        FALLBACKS[B.ordinal()] = new Viseme[] {IDLE};
        FALLBACKS[D.ordinal()] = new Viseme[] {EE, A};
        FALLBACKS[EE.ordinal()] = new Viseme[] {D, A};
        FALLBACKS[A.ordinal()] = new Viseme[] {O, EE};
        FALLBACKS[O.ordinal()] = new Viseme[] {U, A};
        FALLBACKS[U.ordinal()] = new Viseme[] {O, A};
        FALLBACKS[F.ordinal()] = new Viseme[] {D, B};
        FALLBACKS[L.ordinal()] = new Viseme[] {A, D};
    }


    public static Viseme byId(String id)
    {
        for (Viseme viseme : values())
        {
            if (viseme.id.equalsIgnoreCase(id))
            {
                return viseme;
            }
        }

        return null;
    }


    /**
     * Checks whether a keyframe color matches any viseme marker within float serialization tolerance.
     */
    public static boolean isOwnColor(Color color)
    {
        if (color == null)
        {
            return false;
        }

        int rgb = color.getRGBColor();

        for (Viseme viseme : values())
        {
            if (close(rgb, viseme.rgb))
            {
                return true;
            }
        }

        return false;
    }


    private static boolean close(int a, int b)
    {
        return Math.abs(((a >> 16) & 0xff) - ((b >> 16) & 0xff)) <= 3
            && Math.abs(((a >> 8) & 0xff) - ((b >> 8) & 0xff)) <= 3
            && Math.abs((a & 0xff) - (b & 0xff)) <= 3;
    }


    Viseme(String id, int rgb)
    {
        this.id = id;
        this.rgb = rgb;
    }


    public Viseme[] fallbacks()
    {
        return FALLBACKS[this.ordinal()];
    }


    public boolean isClosure()
    {
        return this == B || this == F;
    }


    public boolean isWeak()
    {
        return this == D || this == L;
    }
}
