package mchorse.bbs_mod.utils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Standalone sanity checks; run main with the test runtime classpath. */
public class BBSLogTest
{
    public static void main(String[] args) throws IOException, InterruptedException
    {
        testFormatAndEscaping();
        testRedaction();
        testOnceAndClear();
        testErrorThrowable();
        testRingBufferCapAndReport();
        testConcurrency();

        System.out.println("BBSLogTest passed");
    }


    private static void testFormatAndEscaping()
    {
        BBSLog.reset();

        String line = BBSLog.format("pov", "record_start", null, "actor", "steve", "tick", 12, "note", "a\nb\r\tc");

        check(line.startsWith("[BBS:POV][RECORD_START]"), "Subsystem and event must be uppercased and bracketed");
        check(line.contains("actor=steve"), "String key-value pair must be formatted directly");
        check(line.contains("tick=12"), "Numeric key-value pair must be formatted directly");
        check(!line.contains("\n") && !line.contains("\r"), "Formatted line must not contain raw newlines");
        check(line.contains("note=a\\nb\\r\\tc"), "Control whitespace must be escaped");

        String odd = BBSLog.format("ui", "drop", null, "count", 1, "trailing");

        check(odd.contains("extra=trailing"), "Odd varargs tail must be emitted under extra key");

        String quoted = BBSLog.format("vfx", "msg", null, "text", "hello world", "empty", "");

        check(quoted.contains("text=\"hello world\""), "Values with spaces must be quoted");
        check(quoted.contains("empty=\"\""), "Empty values must be quoted");

        String longText = BBSLog.sanitizeValue("x".repeat(400));

        check(longText.length() == 256 && longText.endsWith("..."), "Long values must be truncated with ellipsis");
    }


    private static void testRedaction()
    {
        String home = System.getProperty("user.home", "");

        if (home.length() >= 3)
        {
            String redacted = BBSLog.sanitizeValue(home + "/game/latest.log");

            check(!redacted.contains(home), "User home path must be redacted");
            check(redacted.startsWith("~"), "User home path must be replaced with tilde");
        }
    }


    private static void testOnceAndClear()
    {
        BBSLog.reset();

        check(BBSLog.once("render:1", "vfx", "init", "mode", "vao"), "First once call must log");
        check(!BBSLog.once("render:1", "vfx", "init", "mode", "vao"), "Repeated once call must be suppressed");
        check(BBSLog.warnOnce("shader:1", "lezylight", "fallback", "reason", "missing"), "First warnOnce call must log");
        check(!BBSLog.warnOnce("shader:1", "lezylight", "fallback", "reason", "missing"), "Repeated warnOnce call must be suppressed");
        check(BBSLog.getBufferedCount() == 2, "Only non-suppressed calls must enter ring buffer");

        BBSLog.clearOnce("render:");
        check(BBSLog.once("render:1", "vfx", "init", "mode", "cpu"), "Cleared prefix must allow re-logging");
        check(!BBSLog.warnOnce("shader:1", "lezylight", "fallback", "reason", "still"), "Unrelated prefix must stay suppressed");

        BBSLog.clearOnce(null);
        check(BBSLog.warnOnce("shader:1", "lezylight", "fallback", "reason", "reset"), "Null prefix must clear all keys");

        BBSLog.reset();

        for (int i = 0; i < BBSLog.MAX_ONCE_KEYS + 50; i++)
        {
            BBSLog.once("k:" + i, "test", "ev", "i", i);
        }

        check(BBSLog.once("k:0", "test", "ev", "i", 0), "Oldest dedupe key must be evicted past MAX_ONCE_KEYS");
    }


    private static void testErrorThrowable()
    {
        BBSLog.reset();

        IllegalStateException error = new IllegalStateException("boom\nline2");

        BBSLog.error("mcp", "tool_fail", error, "tool", "bbs_film");

        String dump = BBSLog.dumpRecent();
        String[] lines = dump.split("\n");

        check(lines.length == 3, "Report must contain header, env line, and one single-line error entry");
        check(lines[2].contains("[BBS:MCP][TOOL_FAIL]"), "Error line must contain structured tag");
        check(lines[2].contains("err=IllegalStateException"), "Error line must include exception class");
        check(lines[2].contains("errMsg=boom\\nline2"), "Error message newlines must be escaped");
    }


    private static void testRingBufferCapAndReport() throws IOException
    {
        BBSLog.reset();
        BBSLog.setContext("mc", "1.21.1");
        BBSLog.setContext("iris", "false");

        int total = BBSLog.MAX_ENTRIES + 88;

        for (int i = 0; i < total; i++)
        {
            BBSLog.info("test", "tick", "n", i);
        }

        check(BBSLog.getBufferedCount() == BBSLog.MAX_ENTRIES, "Ring buffer must stay capped at MAX_ENTRIES");

        String dump = BBSLog.dumpRecent();

        check(dump.contains("# BBS Diagnostic Report"), "Dump must include report title");
        check(dump.contains("[BBS:ENV]"), "Dump must include environment header");
        check(dump.contains("mc=1.21.1") && dump.contains("iris=false"), "Dump must include context metadata");
        check(!dump.contains(" n=0\n"), "Oldest entries must be evicted from ring buffer");
        check(dump.contains(" n=" + (total - 1)), "Newest entry must remain in ring buffer");

        Path tempDir = Files.createTempDirectory("bbslog-test-");
        File reportFile = tempDir.resolve("nested/report.log").toFile();

        try
        {
            BBSLog.writeReport(reportFile);

            String saved = Files.readString(reportFile.toPath(), StandardCharsets.UTF_8);

            check(reportFile.isFile(), "writeReport must create report file and parent directories");
            check(saved.equals(dump), "Saved report must match dumpRecent output");
        }
        finally
        {
            Files.deleteIfExists(reportFile.toPath());
            Files.deleteIfExists(reportFile.getParentFile().toPath());
            Files.deleteIfExists(tempDir);
        }
    }


    private static void testConcurrency() throws InterruptedException
    {
        BBSLog.reset();

        List<Thread> threads = new ArrayList<>();
        Throwable[] failure = new Throwable[1];

        for (int t = 0; t < 4; t++)
        {
            final int id = t;
            Thread thread = new Thread(() ->
            {
                try
                {
                    for (int i = 0; i < 100; i++)
                    {
                        BBSLog.info("conc", "hit", "t", id, "i", i);
                        BBSLog.once("shared:" + (i % 5), "conc", "once", "k", i % 5);
                    }
                }
                catch (Throwable ex)
                {
                    failure[0] = ex;
                }
            });

            threads.add(thread);
            thread.start();
        }

        for (Thread thread : threads)
        {
            thread.join();
        }

        check(failure[0] == null, "Concurrent logging must not throw: " + failure[0]);
        check(BBSLog.getBufferedCount() == 405, "400 info + 5 unique once calls must equal 405 entries");
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
