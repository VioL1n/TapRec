package cn.local.quickrecorder;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * A short, single-use rendezvous on IPv4 loopback. The two independent tickets
 * travel through the authorized ADB stream, never command lines or preferences.
 * Once connected the only traffic is fixed-size volume-down events.
 */
final class RelayProtocol {
    private static final int MAGIC = 0x51525632;
    private static final int TICKET = 32;
    private static final int HEADER = 4 + 2 + TICKET * 2;
    private static final int TIMEOUT = 5000;
    static final String LOCAL = "127.0.0.1";

    static final class UnsupportedDevice extends IOException { }

    static void unsupported(OutputStream start) throws IOException {
        start.write(ByteBuffer.allocate(HEADER).putInt(MAGIC).array());
        start.flush();
    }

    static Socket accept(OutputStream start) throws IOException {
        byte[] client = new byte[TICKET], server = new byte[TICKET];
        byte[] header = new byte[HEADER];
        SecureRandom random = new SecureRandom();
        random.nextBytes(client);
        random.nextBytes(server);
        try (ServerSocket listener = new ServerSocket(0, 1, InetAddress.getByName(LOCAL))) {
            listener.setSoTimeout(TIMEOUT);
            ByteBuffer.wrap(header).putInt(MAGIC).putShort((short)listener.getLocalPort())
                    .put(client).put(server);
            start.write(header);
            start.flush();
            Socket socket = listener.accept();
            try {
                socket.setSoTimeout(TIMEOUT);
                socket.setTcpNoDelay(true);
                verify(socket, client);
                socket.getOutputStream().write(server);
                socket.setSoTimeout(0);
                return socket;
            } catch (IOException | RuntimeException e) {
                socket.close();
                throw e;
            }
        } finally {
            clear(header, client, server);
        }
    }

    static Socket connect(InputStream start) throws IOException {
        byte[] header = new byte[HEADER], client = new byte[TICKET], server = new byte[TICKET];
        Socket socket = new Socket();
        try {
            new DataInputStream(start).readFully(header);
            ByteBuffer packet = ByteBuffer.wrap(header);
            if (packet.getInt() != MAGIC) throw new IOException("Reader unavailable");
            int port = packet.getShort() & 0xffff;
            if (port == 0) throw new UnsupportedDevice();
            packet.get(client).get(server);
            socket.connect(new InetSocketAddress(LOCAL, port), TIMEOUT);
            socket.setSoTimeout(TIMEOUT);
            socket.setTcpNoDelay(true);
            socket.getOutputStream().write(client);
            verify(socket, server);
            socket.setSoTimeout(0);
            return socket;
        } catch (IOException | RuntimeException e) {
            socket.close();
            throw e;
        } finally {
            clear(header, client, server);
        }
    }

    private static void verify(Socket socket, byte[] expected) throws IOException {
        byte[] actual = new byte[TICKET];
        try {
            new DataInputStream(socket.getInputStream()).readFully(actual);
            if (!MessageDigest.isEqual(actual, expected)) throw new IOException("Wrong session");
        } finally { clear(actual); }
    }

    private static void clear(byte[]... arrays) {
        for (byte[] bytes : arrays) Arrays.fill(bytes, (byte)0);
    }
}
