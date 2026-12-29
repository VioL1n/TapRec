package cn.local.quickrecorder;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayDeque;

/**
 * Discover only the system's two wireless debugging services. Ignore devices
 * on the same LAN. Even a valid result contributes a port, never a destination.
 */
@SuppressWarnings("deprecation")
final class LocalDiscovery {
    interface Listener { void found(boolean pairing, int port); }

    private final NsdManager manager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
    private final Search connect = new Search(false);
    private final Search pair = new Search(true);
    private boolean closed, resolving;

    LocalDiscovery(Context context, Listener listener) {
        manager = context.getSystemService(NsdManager.class);
        this.listener = listener;
    }

    void start(boolean pairing) {
        connect.start();
        if (pairing) pair.start();
    }
    void close() {
        closed = true;
        pending.clear();
        connect.stop();
        pair.stop();
    }

    private static boolean local(InetAddress host) {
        if (host == null || host.isAnyLocalAddress() || host.isMulticastAddress()) return false;
        try { return host.isLoopbackAddress() || NetworkInterface.getByInetAddress(host) != null; }
        catch (SocketException | SecurityException e) { return false; }
    }
    private static boolean onDevice(NsdServiceInfo info) {
        if (Build.VERSION.SDK_INT >= 34) {
            for (InetAddress address : info.getHostAddresses()) if (local(address)) return true;
        }
        return local(info.getHost());
    }

    private void next() {
        if (closed || resolving || pending.isEmpty()) return;
        resolving = true;
        pending.removeFirst().run();
    }

    private final class Search implements NsdManager.DiscoveryListener {
        final boolean pairing;
        boolean started;
        String current;
        Search(boolean pairing) { this.pairing = pairing; }
        void start() {
            String type = pairing ? "_adb-tls-pairing._tcp" : "_adb-tls-connect._tcp";
            try {
                if (manager != null) manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, this);
            } catch (RuntimeException ignored) { /* Manual entry remains available. */ }
        }
        void stop() {
            if (started) {
                started = false;
                try { manager.stopServiceDiscovery(this); } catch (RuntimeException ignored) { }
            }
        }
        @Override public void onDiscoveryStarted(String type) {
            main.post(() -> { started = true; if (closed) stop(); });
        }
        @Override public void onServiceLost(NsdServiceInfo info) {
            main.post(() -> {
                if (!closed && current != null && current.equals(info.getServiceName())) {
                    current = null;
                    listener.found(pairing, 0);
                }
            });
        }
        @Override public void onServiceFound(NsdServiceInfo info) {
            main.post(() -> {
                if (closed || pending.size() >= 16) return;
                pending.add(() -> resolve(info));
                next();
            });
        }
        private void resolve(NsdServiceInfo service) {
            try {
                manager.resolveService(service, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo info, int error) {
                        main.post(() -> { resolving = false; next(); });
                    }
                    @Override public void onServiceResolved(NsdServiceInfo info) {
                        main.post(() -> {
                            resolving = false;
                            if (!closed && PairingInput.portValid(info.getPort()) && onDevice(info)) {
                                current = info.getServiceName();
                                listener.found(pairing, info.getPort());
                            }
                            next();
                        });
                    }
                });
            } catch (RuntimeException ignored) {
                resolving = false;
                next();
            }
        }
        @Override public void onDiscoveryStopped(String type) { }
        @Override public void onStartDiscoveryFailed(String type, int error) { }
        @Override public void onStopDiscoveryFailed(String type, int error) { }
    }
}
