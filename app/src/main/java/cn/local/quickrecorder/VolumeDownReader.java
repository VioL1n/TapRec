package cn.local.quickrecorder;

import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Runs from this installed APK, as the user's authorized shell. No command API. */
public final class VolumeDownReader {
    public static void main(String[] args) {
        if (args.length != 0 || Process.myUid() != Process.SHELL_UID) return;
        try (OutputStream start = new FileOutputStream(FileDescriptor.out)) {
            FileDescriptor button;
            try {
                if (!Process.is64Bit()) throw new IOException();
                String node = VolumeInput.findDevice(capabilities());
                if (node == null || !VolumeInput.dedicated(capabilities(node))) throw new IOException();
                button = Os.open(node, OsConstants.O_RDONLY | OsConstants.O_CLOEXEC
                        | OsConstants.O_NOFOLLOW, 0);
            } catch (Exception unavailable) {
                RelayProtocol.unsupported(start);
                return;
            }
            try (Socket peer = RelayProtocol.accept(start);
                 ParcelFileDescriptor watch = ParcelFileDescriptor.fromSocket(peer)) {
                transfer(button, watch.getFileDescriptor(), new DataOutputStream(peer.getOutputStream()));
            } finally { Os.close(button); }
        } catch (Exception ignored) {
            // Disconnection is signalled by EOF. Never log tickets, input or device descriptions.
        }
    }

    private static String capabilities(String... nodes) throws Exception {
        ProcessBuilder query = new ProcessBuilder("/system/bin/getevent", "-pl");
        if (nodes.length == 1) query.command().add(nodes[0]);
        java.lang.Process probe = query.redirectErrorStream(true).start();
        byte[] buffer = new byte[128 * 1024];
        int total = 0;
        try (InputStream in = probe.getInputStream()) {
            while (total < buffer.length) {
                int n = in.read(buffer, total, buffer.length - total);
                if (n == -1) break;
                total += n;
            }
            if (total == buffer.length || !probe.waitFor(2, TimeUnit.SECONDS) || probe.exitValue() != 0)
                throw new IOException("Input capabilities unavailable");
            return new String(buffer, 0, total, StandardCharsets.UTF_8);
        } finally { probe.destroy(); }
    }

    private static StructPollfd watch(FileDescriptor fd) {
        StructPollfd p = new StructPollfd();
        p.fd = fd;
        p.events = (short) OsConstants.POLLIN;
        return p;
    }

    private static void transfer(FileDescriptor button, FileDescriptor peer, DataOutputStream out)
            throws IOException, ErrnoException {
        StructPollfd[] poll = {watch(button), watch(peer)};
        byte[] event = new byte[VolumeInput.EVENT_SIZE];
        VolumeInput input = new VolumeInput();
        // No wake lock or timer. Closing the app end releases the device immediately.
        while (true) {
            try { Os.poll(poll, -1); }
            catch (ErrnoException e) {
                if (e.errno == OsConstants.EINTR) continue;
                throw e;
            }
            if (poll[1].revents != 0) return;
            if (poll[0].revents != OsConstants.POLLIN ||
                    Os.read(button, event, 0, event.length) != event.length) return;
            int action = input.decode(event);
            if (action < 0) continue;
            long time = VolumeInput.elapsedTime(input.time(), System.currentTimeMillis(),
                    SystemClock.uptimeMillis(), SystemClock.elapsedRealtime());
            out.writeByte(time < 0 ? VolumeInput.CANCEL : action);
            out.writeLong(time);
        }
    }
}
