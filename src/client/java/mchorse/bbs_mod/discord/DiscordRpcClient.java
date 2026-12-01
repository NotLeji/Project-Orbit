package mchorse.bbs_mod.discord;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.UUID;

/**
 * Background worker that maintains a Discord Rich Presence IPC connection
 * and pushes debounced activity updates without blocking the game thread.
 */
public class DiscordRpcClient
{
    private static final long DEBOUNCE_MS = 2000L;
    private static final long MIN_RECONNECT_MS = 15000L;
    private static final long MAX_RECONNECT_MS = 60000L;
    private static final long WORKER_POLL_MS = 500L;

    private final String clientId;
    private final Object lock = new Object();

    private Thread workerThread;
    private DiscordIpcTransport transport;
    private volatile boolean running;

    private DiscordPresenceState pendingState;
    private DiscordPresenceState lastSentState;
    private long pendingSinceMs;
    private long nextConnectAttemptMs;
    private long reconnectDelayMs = MIN_RECONNECT_MS;


    public DiscordRpcClient(String clientId)
    {
        this.clientId = clientId;
    }


    /**
     * Start the background Discord RPC worker thread if not already running.
     */
    public void start()
    {
        synchronized (this.lock)
        {
            if (this.running)
            {
                return;
            }

            this.running = true;
            this.nextConnectAttemptMs = 0L;
            this.reconnectDelayMs = MIN_RECONNECT_MS;
            this.lastSentState = null;

            this.workerThread = new Thread(this::runLoop, "BBS-Discord-RPC");
            this.workerThread.setDaemon(true);
            this.workerThread.start();
        }
    }


    /**
     * Queue a new desired presence state. Rapid consecutive changes are debounced.
     */
    public void updatePresence(DiscordPresenceState state)
    {
        if (state == null)
        {
            return;
        }

        synchronized (this.lock)
        {
            if (state.sameDisplayAs(this.pendingState))
            {
                return;
            }

            if (this.pendingState == null && state.sameDisplayAs(this.lastSentState))
            {
                return;
            }

            this.pendingState = state;
            this.pendingSinceMs = System.currentTimeMillis();
            this.lock.notifyAll();
        }
    }


    /**
     * Stop the worker thread, send a CLOSE frame if connected, and release IPC resources.
     */
    public void stop()
    {
        Thread threadToJoin;

        synchronized (this.lock)
        {
            if (!this.running)
            {
                return;
            }

            this.running = false;
            this.pendingState = null;
            this.lastSentState = null;
            threadToJoin = this.workerThread;
            this.workerThread = null;
            this.lock.notifyAll();
        }

        if (this.transport != null)
        {
            this.closeTransportQuietly();
        }

        if (threadToJoin != null)
        {
            threadToJoin.interrupt();

            try
            {
                threadToJoin.join(1500L);
            }
            catch (InterruptedException ignored)
            {
                Thread.currentThread().interrupt();
            }
        }
    }


    public boolean isRunning()
    {
        return this.running;
    }


    private void runLoop()
    {
        while (this.running)
        {
            try
            {
                if (this.transport == null || !this.transport.isConnected())
                {
                    if (!this.tryConnectIfDue())
                    {
                        this.waitQuietly(WORKER_POLL_MS);

                        continue;
                    }
                }

                DiscordPresenceState toSend = this.takeReadyState();

                if (toSend != null)
                {
                    this.sendActivity(toSend);
                }
                else
                {
                    this.waitQuietly(WORKER_POLL_MS);
                }
            }
            catch (IOException e)
            {
                this.handleDisconnect();
            }
            catch (Exception e)
            {
                this.handleDisconnect();
            }
        }

        this.closeTransportQuietly();
    }


    private boolean tryConnectIfDue() throws IOException
    {
        long now = System.currentTimeMillis();

        if (now < this.nextConnectAttemptMs)
        {
            return false;
        }

        DiscordIpcTransport candidate = new DiscordIpcTransport();

        if (!candidate.connect())
        {
            this.scheduleReconnect();

            return false;
        }

        JsonObject handshake = new JsonObject();

        handshake.addProperty("v", 1);
        handshake.addProperty("client_id", this.clientId);

        try
        {
            candidate.writeFrame(DiscordIpcTransport.OP_HANDSHAKE, handshake.toString());

            DiscordIpcTransport.Frame reply = candidate.readFrame();

            if (reply.opcode() == DiscordIpcTransport.OP_CLOSE)
            {
                candidate.close();
                this.scheduleReconnect();

                return false;
            }
        }
        catch (IOException e)
        {
            candidate.close();
            this.scheduleReconnect();

            return false;
        }

        this.transport = candidate;
        this.reconnectDelayMs = MIN_RECONNECT_MS;
        this.nextConnectAttemptMs = 0L;

        synchronized (this.lock)
        {
            if (this.pendingState == null && this.lastSentState != null)
            {
                this.pendingState = this.lastSentState;
                this.pendingSinceMs = 0L;
            }

            this.lastSentState = null;
        }

        return true;
    }


    private DiscordPresenceState takeReadyState()
    {
        synchronized (this.lock)
        {
            if (this.pendingState == null)
            {
                return null;
            }

            long now = System.currentTimeMillis();

            /* Send immediately on first presence after connect; debounce rapid UI switches */
            if (this.lastSentState != null && now - this.pendingSinceMs < DEBOUNCE_MS)
            {
                return null;
            }

            DiscordPresenceState state = this.pendingState;

            this.pendingState = null;

            return state;
        }
    }


    private void sendActivity(DiscordPresenceState state) throws IOException
    {
        if (this.transport == null || !this.transport.isConnected())
        {
            return;
        }

        long pid = ProcessHandle.current().pid();
        String nonce = UUID.randomUUID().toString();
        JsonObject payload = state.toSetActivityPayload(pid, nonce);

        this.transport.writeFrame(DiscordIpcTransport.OP_FRAME, payload.toString());

        DiscordIpcTransport.Frame reply = this.transport.readFrame();

        if (reply.opcode() == DiscordIpcTransport.OP_PING)
        {
            this.transport.writeFrame(DiscordIpcTransport.OP_PONG, reply.payload());
        }
        else if (reply.opcode() == DiscordIpcTransport.OP_CLOSE)
        {
            throw new IOException("Discord closed IPC connection");
        }

        synchronized (this.lock)
        {
            this.lastSentState = state;
        }
    }


    private void handleDisconnect()
    {
        this.closeTransportQuietly();
        this.scheduleReconnect();
    }


    private void scheduleReconnect()
    {
        this.nextConnectAttemptMs = System.currentTimeMillis() + this.reconnectDelayMs;
        this.reconnectDelayMs = Math.min(MAX_RECONNECT_MS, this.reconnectDelayMs * 2L);
    }


    private void closeTransportQuietly()
    {
        DiscordIpcTransport current = this.transport;

        this.transport = null;

        if (current != null)
        {
            try
            {
                if (current.isConnected())
                {
                    current.writeFrame(DiscordIpcTransport.OP_CLOSE, "{}");
                }
            }
            catch (IOException ignored)
            {
                /* Ignore shutdown write errors */
            }

            current.close();
        }
    }


    private void waitQuietly(long millis)
    {
        synchronized (this.lock)
        {
            if (!this.running)
            {
                return;
            }

            try
            {
                this.lock.wait(millis);
            }
            catch (InterruptedException ignored)
            {
                Thread.currentThread().interrupt();
            }
        }
    }
}
