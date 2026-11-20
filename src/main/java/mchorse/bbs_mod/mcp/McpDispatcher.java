package mchorse.bbs_mod.mcp;

import net.minecraft.server.MinecraftServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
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


    public static <T> T runOnMain(Supplier<T> task)
    {
        Executor client = clientExecutor.get();

        if (client != null)
        {
            return runWithTimeout(client, task, DEFAULT_TIMEOUT_MS);
        }

        Executor server = serverExecutor.get();

        if (server != null)
        {
            return runWithTimeout(server, task, DEFAULT_TIMEOUT_MS);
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

        return runWithTimeout(executor, task, DEFAULT_TIMEOUT_MS);
    }


    public static <T> T runOnClient(Supplier<T> task)
    {
        Executor executor = clientExecutor.get();

        if (executor == null)
        {
            throw new IllegalStateException("Minecraft client is not available");
        }

        return runWithTimeout(executor, task, DEFAULT_TIMEOUT_MS);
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
            throw new McpDispatchTimeoutException("Main-thread dispatch timed out after " + timeoutMs + " ms");
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Main-thread dispatch interrupted", e);
        }
        catch (ExecutionException e)
        {
            Throwable cause = e.getCause();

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
