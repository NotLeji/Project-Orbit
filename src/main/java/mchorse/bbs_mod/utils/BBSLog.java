package mchorse.bbs_mod.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lean, thread-safe structured diagnostic logger backed by SLF4J ({@code bbs.diag})
 * with a bounded in-memory ring buffer and once-per-key deduplication.
 *
 * <p>Format: {@code [BBS:<SUBSYSTEM>][<EVENT>] key=val key2=val2}
 */
public final class BBSLog
{
    public static final int MAX_ENTRIES = 512;
    public static final int MAX_ONCE_KEYS = 2048;
    private static final int MAX_VALUE_LENGTH = 256;

    private static final Logger LOGGER = LoggerFactory.getLogger("bbs.diag");
    private static final Object BUFFER_LOCK = new Object();
    private static final Object ONCE_LOCK = new Object();
    private static final Deque<String> BUFFER = new ArrayDeque<>(MAX_ENTRIES);
    private static final Map<String, String> CONTEXT = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Set<String> ONCE_KEYS = Collections.newSetFromMap(new LinkedHashMap<String, Boolean>(64, 0.75F, false)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest)
        {
            return this.size() > MAX_ONCE_KEYS;
        }
    });
    private static final String USER_HOME = readUserHome();


    /**
     * Records a key-value pair included in diagnostic report headers
     * (for example {@code mc}, {@code bbs}, {@code iris}, {@code pack}).
     */
    public static void setContext(String key, Object value)
    {
        String safeKey = sanitizeToken(key, "unknown");

        if (value == null)
        {
            CONTEXT.remove(safeKey);
            return;
        }

        CONTEXT.put(safeKey, sanitizeValue(value));
    }


    /**
     * Logs a structured INFO diagnostic event.
     */
    public static void info(String subsystem, String event, Object... kv)
    {
        String line = format(subsystem, event, null, kv);

        record("INFO", line);
        LOGGER.info(line);
    }


    /**
     * Logs a structured WARN diagnostic event.
     */
    public static void warn(String subsystem, String event, Object... kv)
    {
        String line = format(subsystem, event, null, kv);

        record("WARN", line);
        LOGGER.warn(line);
    }


    /**
     * Logs a structured ERROR diagnostic event without a throwable.
     */
    public static void error(String subsystem, String event, Object... kv)
    {
        String line = format(subsystem, event, null, kv);

        record("ERROR", line);
        LOGGER.error(line);
    }


    /**
     * Logs a structured ERROR diagnostic event with an optional throwable.
     * The ring buffer stores a single line; SLF4J receives the full stack trace.
     */
    public static void error(String subsystem, String event, Throwable error, Object... kv)
    {
        String line = format(subsystem, event, error, kv);

        record("ERROR", line);

        if (error != null)
        {
            LOGGER.error(line, error);
        }
        else
        {
            LOGGER.error(line);
        }
    }


    /**
     * Logs a structured INFO diagnostic event at most once per {@code dedupeKey}
     * until evicted or cleared via {@link #clearOnce(String)}.
     */
    public static boolean once(String dedupeKey, String subsystem, String event, Object... kv)
    {
        if (!claimOnce(dedupeKey))
        {
            return false;
        }

        info(subsystem, event, kv);

        return true;
    }


    /**
     * Logs a structured WARN diagnostic event at most once per {@code dedupeKey}
     * until evicted or cleared via {@link #clearOnce(String)}.
     */
    public static boolean warnOnce(String dedupeKey, String subsystem, String event, Object... kv)
    {
        if (!claimOnce(dedupeKey))
        {
            return false;
        }

        warn(subsystem, event, kv);

        return true;
    }


    /**
     * Removes deduplication keys starting with {@code prefix}.
     * Passing {@code null} or an empty string clears all tracked keys.
     */
    public static void clearOnce(String prefix)
    {
        synchronized (ONCE_LOCK)
        {
            if (prefix == null || prefix.isEmpty())
            {
                ONCE_KEYS.clear();
            }
            else
            {
                ONCE_KEYS.removeIf((key) -> key.startsWith(prefix));
            }
        }
    }


    /**
     * Formats the startup environment header plus all buffered diagnostic entries.
     */
    public static String dumpRecent()
    {
        List<String> snapshot;
        StringBuilder builder = new StringBuilder();

        synchronized (BUFFER_LOCK)
        {
            snapshot = new ArrayList<>(BUFFER);
        }

        builder.append("# BBS Diagnostic Report\n");
        builder.append(buildEnvHeader(snapshot.size())).append('\n');

        for (String entry : snapshot)
        {
            builder.append(entry).append('\n');
        }

        return builder.toString();
    }


    /**
     * Writes {@link #dumpRecent()} to {@code file} using UTF-8, creating parent directories if needed.
     */
    public static void writeReport(File file) throws IOException
    {
        File parent = file.getParentFile();

        if (parent != null && !parent.exists())
        {
            parent.mkdirs();
        }

        Files.writeString(file.toPath(), dumpRecent(), StandardCharsets.UTF_8);
    }


    static String format(String subsystem, String event, Throwable error, Object... kv)
    {
        String sub = sanitizeToken(subsystem, "GENERAL").toUpperCase(Locale.ROOT);
        String evt = sanitizeToken(event, "EVENT").toUpperCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder();

        builder.append("[BBS:").append(sub).append("][").append(evt).append(']');

        if (kv != null)
        {
            for (int i = 0; i < kv.length; i += 2)
            {
                if (i + 1 < kv.length)
                {
                    appendPair(builder, String.valueOf(kv[i]), kv[i + 1]);
                }
                else
                {
                    appendPair(builder, "extra", kv[i]);
                }
            }
        }

        if (error != null)
        {
            appendPair(builder, "err", error.getClass().getSimpleName());
            appendPair(builder, "errMsg", error.getMessage());
        }

        return builder.toString();
    }


    static String sanitizeValue(Object value)
    {
        String text = value == null ? "null" : String.valueOf(value);

        text = redactHome(text);
        text = text.replace("\\", "\\\\")
            .replace("\r", "\\r")
            .replace("\n", "\\n")
            .replace("\t", "\\t");

        if (text.length() > MAX_VALUE_LENGTH)
        {
            text = text.substring(0, MAX_VALUE_LENGTH - 3) + "...";
        }

        if (text.isEmpty() || needsQuotes(text))
        {
            return "\"" + text.replace("\"", "\\\"") + "\"";
        }

        return text;
    }


    static int getBufferedCount()
    {
        synchronized (BUFFER_LOCK)
        {
            return BUFFER.size();
        }
    }


    static void reset()
    {
        synchronized (BUFFER_LOCK)
        {
            BUFFER.clear();
        }

        synchronized (ONCE_LOCK)
        {
            ONCE_KEYS.clear();
        }

        CONTEXT.clear();
    }


    private static void appendPair(StringBuilder builder, String key, Object value)
    {
        builder.append(' ').append(sanitizeToken(key, "key")).append('=').append(sanitizeValue(value));
    }


    private static boolean claimOnce(String dedupeKey)
    {
        String key = dedupeKey == null ? "" : dedupeKey;

        synchronized (ONCE_LOCK)
        {
            return ONCE_KEYS.add(key);
        }
    }


    private static void record(String level, String line)
    {
        String entry = Instant.now() + " " + level + " " + line;

        synchronized (BUFFER_LOCK)
        {
            if (BUFFER.size() >= MAX_ENTRIES)
            {
                BUFFER.removeFirst();
            }

            BUFFER.addLast(entry);
        }
    }


    private static String buildEnvHeader(int entryCount)
    {
        Runtime runtime = Runtime.getRuntime();
        StringBuilder builder = new StringBuilder();
        long maxMemMb = runtime.maxMemory() / (1024L * 1024L);

        builder.append("[BBS:ENV]");
        appendPair(builder, "os", System.getProperty("os.name", "unknown"));
        appendPair(builder, "arch", System.getProperty("os.arch", "unknown"));
        appendPair(builder, "java", System.getProperty("java.version", "unknown"));
        appendPair(builder, "maxMemMb", maxMemMb);
        appendPair(builder, "entries", entryCount + "/" + MAX_ENTRIES);

        synchronized (CONTEXT)
        {
            for (Map.Entry<String, String> entry : CONTEXT.entrySet())
            {
                builder.append(' ').append(entry.getKey()).append('=').append(entry.getValue());
            }
        }

        return builder.toString();
    }


    private static String sanitizeToken(String raw, String fallback)
    {
        if (raw == null || raw.isEmpty())
        {
            return fallback;
        }

        StringBuilder builder = new StringBuilder(raw.length());

        for (int i = 0; i < raw.length(); i++)
        {
            char c = raw.charAt(i);

            if (c <= ' ' || c == '=' || c == '[' || c == ']')
            {
                builder.append('_');
            }
            else
            {
                builder.append(c);
            }
        }

        return builder.toString();
    }


    private static String readUserHome()
    {
        String home = System.getProperty("user.home", "");

        if (home.length() < 3)
        {
            return "";
        }

        while (home.length() > 3 && (home.endsWith("/") || home.endsWith("\\")))
        {
            home = home.substring(0, home.length() - 1);
        }

        return home;
    }


    private static String redactHome(String text)
    {
        if (USER_HOME.isEmpty())
        {
            return text;
        }

        String result = text.replace(USER_HOME, "~");
        String altHome = USER_HOME.replace('\\', '/');

        if (!altHome.equals(USER_HOME))
        {
            result = result.replace(altHome, "~");
        }

        return result;
    }


    private static boolean needsQuotes(String text)
    {
        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (c == ' ' || c == '"')
            {
                return true;
            }
        }

        return false;
    }


    private BBSLog()
    {}
}
