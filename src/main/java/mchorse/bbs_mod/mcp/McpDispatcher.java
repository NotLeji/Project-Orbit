package mchorse.bbs_mod.mcp;

import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.server.MinecraftServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Dispatches MCP tool work onto the Minecraft server or client main thread with a bounded timeout.
 */
public class McpDispatcher
{
    public static final long DEFAULT_TIMEOUT_MS = 5000L;

    private static final AtomicReference<Executor> serverExecutor = new AtomicReference<>();
    private static final AtomicReference<Executor> clientExecutor = new AtomicReference<>();
    private static final AtomicReference<MinecraftServer> serverRef = new AtomicReference<>();
    private static final AtomicReference<BooleanSupplier> clientThreadCheck = new AtomicReference<>();


    public static void setServer(MinecraftServer server)
    {
        serverRef.set(server);
        serverExecutor.set(server);
    }


    public static MinecraftServer getServer()
    {
        return serverRef.get();
    }


    public static void setClientExecutor(Executor executor)
    {
        clientExecutor.set(executor);
    }


    public static void setClientThreadCheck(BooleanSupplier check)
    {
        clientThreadCheck.set(check);
    }


    private static boolean isOnClientThread()
    {
        BooleanSupplier check = clientThreadCheck.get();

        return check != null && check.getAsBoolean();
    }


    private static boolean isOnServerThread()
    {
        MinecraftServer server = serverRef.get();

        return server != null && server.isOnThread();
    }


    public static <T> T runOnMain(Supplier<T> task)
    {
        Executor client = clientExecutor.get();

        if (client != null)
        {
            return isOnClientThread() ? task.get() : runWithTimeout(client, task, DEFAULT_TIMEOUT_MS);
        }

        Executor server = serverExecutor.get();

        if (server != null)
        {
            return isOnServerThread() ? task.get() : runWithTimeout(server, task, DEFAULT_TIMEOUT_MS);
        }

        return task.get();
    }


    public static <T> T runOnServer(Supplier<T> task)
    {
        Executor executor = serverExecutor.get();

        if (executor == null)
        {
            throw new IllegalStateException("Minecraft server is not running");
        }

        return isOnServerThread() ? task.get() : runWithTimeout(executor, task, DEFAULT_TIMEOUT_MS);
    }


    public static <T> T runOnClient(Supplier<T> task)
    {
        Executor executor = clientExecutor.get();

        if (executor == null)
        {
            throw new IllegalStateException("Minecraft client is not available");
        }

        return isOnClientThread() ? task.get() : runWithTimeout(executor, task, DEFAULT_TIMEOUT_MS);
    }


    public static <T> T runWithTimeout(Executor executor, Supplier<T> task, long timeoutMs)
    {
        if (executor == null)
        {
            throw new IllegalStateException("Target thread executor is not available");
        }

        CompletableFuture<T> future = CompletableFuture.supplyAsync(task, executor);

        try
        {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        }
        catch (TimeoutException e)
        {
            future.cancel(true);
            BBSLog.error("MCP", "DISPATCH_TIMEOUT", e, "timeoutMs", timeoutMs);
            throw new McpDispatchTimeoutException("Main-thread dispatch timed out after " + timeoutMs + " ms");
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            BBSLog.warn("MCP", "DISPATCH_ERR", "timeoutMs", timeoutMs, "err", e.getClass().getSimpleName(), "errMsg", e.getMessage());
            throw new RuntimeException("Main-thread dispatch interrupted", e);
        }
        catch (ExecutionException e)
        {
            Throwable cause = e.getCause();

            BBSLog.error("MCP", "DISPATCH_ERR", cause != null ? cause : e, "timeoutMs", timeoutMs);

            if (cause instanceof RuntimeException runtime)
            {
                throw runtime;
            }

            throw new RuntimeException(cause != null ? cause.getMessage() : "Main-thread execution failed", cause);
        }
    }


    /**
     * Thrown when main-thread execution exceeds the configured timeout.
     */
    public static class McpDispatchTimeoutException extends RuntimeException
    {
        public McpDispatchTimeoutException(String message)
        {
            super(message);
        }
    }
}
