package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;

import java.util.HashMap;
import java.util.Map;

/**
 * In-process deep-copy clipboard mirror paired with {@link Window} clipboard calls. Prevents
 * multi-MB payloads (such as large replays) from truncating on GLFW/X11/Wayland and keeps copied
 * data intact across switching films.
 */
public final class BBSClipboard
{
    private static final Map<String, MapType> MIRROR = new HashMap<>();


    /**
     * Store a deep copy of {@code data} under {@code key} in the in-process mirror and mirror it
     * to the OS clipboard when a window is available.
     */
    public static void put(String key, MapType data)
    {
        if (key == null || data == null)
        {
            return;
        }

        MapType copy = (MapType) data.copy();

        copy.putBool(key, true);
        MIRROR.put(key, copy);

        try
        {
            Window.setClipboard((MapType) copy.copy(), key);
        }
        catch (Throwable ignored)
        {
            /* Headless tests or platform clipboards that reject large payloads still use MIRROR. */
        }
    }


    /**
     * Retrieve a deep copy of the clipboard entry stored under {@code key}, falling back to the
     * OS clipboard if the in-process mirror does not have it.
     */
    public static MapType get(String key)
    {
        if (key == null)
        {
            return null;
        }

        MapType cached = MIRROR.get(key);

        if (cached != null)
        {
            return (MapType) cached.copy();
        }

        try
        {
            MapType osData = Window.getClipboardMap(key);

            if (osData != null)
            {
                return (MapType) osData.copy();
            }
        }
        catch (Throwable ignored)
        {
            /* Headless environment without GLFW. */
        }

        return null;
    }


    /**
     * Return the first available clipboard payload matching any of {@code keys}, in priority order.
     */
    public static MapType getAny(String... keys)
    {
        if (keys == null)
        {
            return null;
        }

        for (String key : keys)
        {
            MapType data = get(key);

            if (data != null)
            {
                return data;
            }
        }

        return null;
    }


    public static boolean has(String key)
    {
        return get(key) != null;
    }


    public static boolean hasAny(String... keys)
    {
        return getAny(keys) != null;
    }


    public static void clear()
    {
        MIRROR.clear();
    }


    private BBSClipboard()
    {}
}
