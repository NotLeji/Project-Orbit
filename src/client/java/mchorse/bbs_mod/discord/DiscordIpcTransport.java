package mchorse.bbs_mod.discord;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure Java 21 cross-platform local IPC transport for Discord Rich Presence.
 * Uses Unix domain sockets on Linux/macOS and named pipes on Windows.
 */
public class DiscordIpcTransport implements Closeable
{
    public static final int OP_HANDSHAKE = 0;
    public static final int OP_FRAME = 1;
    public static final int OP_CLOSE = 2;
    public static final int OP_PING = 3;
    public static final int OP_PONG = 4;

    private static final int MAX_PIPE_INDEX = 10;
    private static final int MAX_FRAME_BYTES = 1024 * 1024;

    private SocketChannel unixChannel;
    private RandomAccessFile windowsPipe;


    /**
     * Encode an opcode and UTF-8 JSON string into a Discord IPC framed byte array.
     */
    public static byte[] encodeFrame(int opcode, String json)
    {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN);

        buffer.putInt(opcode);
        buffer.putInt(payload.length);
        buffer.put(payload);

        return buffer.array();
    }


    /**
     * Decode an 8-byte little-endian Discord IPC frame header into [opcode, length].
     */
    public static int[] decodeHeader(byte[] header)
    {
        if (header == null || header.length < 8)
        {
            throw new IllegalArgumentException("Discord IPC header requires 8 bytes");
        }

        ByteBuffer buffer = ByteBuffer.wrap(header, 0, 8).order(ByteOrder.LITTLE_ENDIAN);

        return new int[]{buffer.getInt(), buffer.getInt()};
    }


    /**
     * Collect candidate directories containing Discord Unix IPC sockets.
     */
    public static List<Path> collectUnixSocketDirs()
    {
        Set<Path> dirs = new LinkedHashSet<>();

        addEnvDir(dirs, System.getenv("XDG_RUNTIME_DIR"));
        addEnvDir(dirs, System.getenv("TMPDIR"));
        addEnvDir(dirs, System.getenv("TMP"));
        addEnvDir(dirs, System.getenv("TEMP"));
        dirs.add(Path.of("/tmp"));

        List<Path> expanded = new ArrayList<>();

        for (Path dir : dirs)
        {
            expanded.add(dir);
            expanded.add(dir.resolve("app/com.discordapp.Discord"));
            expanded.add(dir.resolve("app/com.discordapp.DiscordCanary"));
            expanded.add(dir.resolve("app/com.discordapp.DiscordPTB"));
            expanded.add(dir.resolve("snap.discord"));
        }

        return expanded;
    }


    private static void addEnvDir(Set<Path> dirs, String value)
    {
        if (value != null && !value.isEmpty())
        {
            dirs.add(Path.of(value));
        }
    }


    private static boolean isWindows()
    {
        String os = System.getProperty("os.name", "");

        return os.toLowerCase(Locale.ROOT).contains("win");
    }


    /**
     * Attempt to connect to a running local Discord IPC endpoint.
     */
    public boolean connect()
    {
        this.close();

        if (isWindows())
        {
            return this.connectWindows();
        }

        return this.connectUnix();
    }


    private boolean connectWindows()
    {
        for (int i = 0; i < MAX_PIPE_INDEX; i++)
        {
            String pipeName = "\\\\.\\pipe\\discord-ipc-" + i;

            try
            {
                this.windowsPipe = new RandomAccessFile(pipeName, "rw");

                return true;
            }
            catch (IOException ignored)
            {
                /* Try next IPC pipe index */
            }
        }

        return false;
    }


    private boolean connectUnix()
    {
        List<Path> dirs = collectUnixSocketDirs();

        for (Path dir : dirs)
        {
            if (!Files.isDirectory(dir))
            {
                continue;
            }

            for (int i = 0; i < MAX_PIPE_INDEX; i++)
            {
                Path socketPath = dir.resolve("discord-ipc-" + i);

                if (!Files.exists(socketPath))
                {
                    continue;
                }

                try
                {
                    SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);

                    channel.configureBlocking(true);
                    channel.connect(UnixDomainSocketAddress.of(socketPath));
                    this.unixChannel = channel;

                    return true;
                }
                catch (IOException ignored)
                {
                    /* Try next candidate socket */
                }
            }
        }

        return false;
    }


    public boolean isConnected()
    {
        if (this.unixChannel != null)
        {
            return this.unixChannel.isOpen() && this.unixChannel.isConnected();
        }

        return this.windowsPipe != null;
    }


    /**
     * Write a framed JSON packet to Discord.
     */
    public void writeFrame(int opcode, String json) throws IOException
    {
        byte[] frame = encodeFrame(opcode, json);

        if (this.unixChannel != null)
        {
            ByteBuffer buffer = ByteBuffer.wrap(frame);

            while (buffer.hasRemaining())
            {
                this.unixChannel.write(buffer);
            }
        }
        else if (this.windowsPipe != null)
        {
            this.windowsPipe.write(frame);
        }
        else
        {
            throw new IOException("Discord IPC transport is not connected");
        }
    }


    /**
     * Read one framed response packet from Discord.
     */
    public Frame readFrame() throws IOException
    {
        byte[] headerBytes = this.readExact(8);
        int[] header = decodeHeader(headerBytes);
        int opcode = header[0];
        int length = header[1];

        if (length < 0 || length > MAX_FRAME_BYTES)
        {
            throw new IOException("Invalid Discord IPC frame length: " + length);
        }

        byte[] bodyBytes = this.readExact(length);

        return new Frame(opcode, new String(bodyBytes, StandardCharsets.UTF_8));
    }


    private byte[] readExact(int length) throws IOException
    {
        byte[] data = new byte[length];

        if (length == 0)
        {
            return data;
        }

        if (this.unixChannel != null)
        {
            ByteBuffer buffer = ByteBuffer.wrap(data);

            while (buffer.hasRemaining())
            {
                int read = this.unixChannel.read(buffer);

                if (read < 0)
                {
                    throw new EOFException("Discord IPC socket closed");
                }
            }

            return data;
        }

        if (this.windowsPipe != null)
        {
            this.windowsPipe.readFully(data);

            return data;
        }

        throw new IOException("Discord IPC transport is not connected");
    }


    @Override
    public void close()
    {
        if (this.unixChannel != null)
        {
            try
            {
                this.unixChannel.close();
            }
            catch (IOException ignored)
            {
                /* Ignore close error */
            }

            this.unixChannel = null;
        }

        if (this.windowsPipe != null)
        {
            try
            {
                this.windowsPipe.close();
            }
            catch (IOException ignored)
            {
                /* Ignore close error */
            }

            this.windowsPipe = null;
        }
    }


    /**
     * Decoded Discord IPC frame.
     */
    public record Frame(int opcode, String payload)
    {}
}
