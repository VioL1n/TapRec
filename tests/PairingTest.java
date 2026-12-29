package cn.local.quickrecorder;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;

public class PairingTest {
    static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); }
    static void rejects(String value, int port) {
        check(PairingInput.parse(value, port) == null, "reject " + value);
    }
    public static void main(String[] args) throws Exception {
        PairingInput pair = PairingInput.parse("012345", 45123);
        check(pair != null && pair.port == 45123 && pair.code.equals("012345"), "leading zero");
        check(PairingInput.parse("32159：001111", 0).port == 32159, "explicit port");
        check(PairingInput.parse("  40122  000000 ", 35001).port == 40122, "manual override");
        for (String bad : new String[]{"1234", "1234567", "A12345", "80:123456", "65536:123456",
                "192.0.2.1:57892 123456", "42123;ls 123456", "42123 123456 123456", "12345\nid", ""}) rejects(bad, 30001);
        rejects("012345", 0);
        check(PairingInput.parsePort("65535") == 65535, "port upper bound");
        check(PairingInput.parsePort("1023") == 0, "restricted port");

        ByteArrayOutputStream unsupported = new ByteArrayOutputStream();
        RelayProtocol.unsupported(unsupported);
        try (Socket unused = RelayProtocol.connect(new ByteArrayInputStream(unsupported.toByteArray()))) {
            throw new AssertionError("expected unsupported");
        } catch (RelayProtocol.UnsupportedDevice expected) { }
        try (Socket unused = RelayProtocol.connect(new ByteArrayInputStream(new byte[4]))) {
            throw new AssertionError("expected EOF");
        } catch (EOFException expected) { }
        ExecutorService pool = Executors.newCachedThreadPool();
        try {
            for (boolean valid : new boolean[]{true, false}) {
                PipedInputStream app = new PipedInputStream();
                PipedOutputStream shell = new PipedOutputStream(app);
                Future<Boolean> service = pool.submit(() -> {
                    try (Socket peer = RelayProtocol.accept(shell)) {
                        check(peer.getInetAddress().isLoopbackAddress(), "local only");
                        new DataOutputStream(peer.getOutputStream()).writeLong(12345);
                        return peer.getInputStream().read() == -1;
                    } catch (IOException e) { return false; }
                });
                if (valid) {
                    try (Socket relay = RelayProtocol.connect(app)) {
                        check(relay.getInetAddress().isLoopbackAddress(), "relay loopback");
                        check(new DataInputStream(relay.getInputStream()).readLong() == 12345, "data");
                    }
                } else {
                    byte[] header = new byte[70];
                    new DataInputStream(app).readFully(header);
                    int port = ByteBuffer.wrap(header).getShort(4) & 0xffff;
                    try (Socket rejected = new Socket(RelayProtocol.LOCAL, port)) {
                        rejected.setSoTimeout(3000);
                        header[6] ^= 1;
                        rejected.getOutputStream().write(header, 6, 32);
                        check(rejected.getInputStream().read() == -1, "reject wrong ticket");
                    }
                }
                check(service.get(5, TimeUnit.SECONDS) == valid, "session lifecycle");
                app.close(); shell.close();
            }
        } finally { pool.shutdownNow(); }
        System.out.println("PASS: local pairing input, ticket verification, one-shot relay, disconnect and malformed frames");
    }
}
