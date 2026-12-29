package cn.local.quickrecorder;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.net.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import java.io.*;
import java.net.Socket;
import java.util.UUID;

/** One activation session, owned by the enabled accessibility service. State changes run on main. */
final class WirelessActivation {
    enum Stage { IDLE, PAIR_PROMPT, PAIRING, SEARCH, CONNECTING, ACTIVE }
    static WirelessActivation current;
    private final VolumeKeyService keys;
    private final Context app;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ConnectivityManager networks;
    private final ConnectivityManager.NetworkCallback wifi = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network network) { scheduleReconnect(); }
    };
    private final ContentObserver wireless = new ContentObserver(main) {
        @Override public void onChange(boolean selfChange) { scheduleReconnect(); }
    };
    private final Runnable reconnect = () -> {
        if (current == this && stage() == Stage.IDLE && paired()) search(false);
    };
    private final Runnable expire = this::timeout;
    private boolean watchingWifi, observing, interactiveRequest;
    private Stage stage = Stage.IDLE;
    private String message = "普通模式可用。首次使用增强功能，请在手机上配对。";
    private String replyAction;
    private int pairPort, connectPort;
    private LocalDiscovery discovery;
    private Thread worker;
    private Socket peer;
    private volatile int generation;

    WirelessActivation(VolumeKeyService keys) {
        this.keys = keys;
        app = keys.getApplicationContext();
        prefs = app.getSharedPreferences("state", 0);
        networks = app.getSystemService(ConnectivityManager.class);
    }

    void start() {
        if (current != null) current.close();
        current = this;
        PairingReceiver.clear(app);
        if (paired()) {
            watchRecovery();
            search(false);
        }
    }

    Stage stage() { return stage; }
    String message() { return message; }
    boolean paired() { return prefs.getBoolean("pairedLocal", false); }

    // No changes to developer settings. Try once when the OS makes activation possible.
    private void watchRecovery() {
        if (!watchingWifi && networks != null) try {
            networks.registerNetworkCallback(new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifi, main);
            watchingWifi = true;
        } catch (RuntimeException ignored) { }
        if (!observing) try {
            app.getContentResolver().registerContentObserver(Settings.Global.getUriFor("adb_wifi_enabled"),
                    false, wireless);
            observing = true;
        } catch (RuntimeException ignored) { }
    }

    private void scheduleReconnect() {
        if (current != this || stage != Stage.IDLE || !paired()) return;
        main.removeCallbacks(reconnect);
        main.postDelayed(reconnect, 1800);
    }

    void beginPair() {
        if (current != this || (stage != Stage.IDLE && stage != Stage.SEARCH)) return;
        resetAttempt();
        interactiveRequest = true;
        stage = Stage.PAIR_PROMPT;
        prompt();
        discover(true);
        main.postDelayed(expire, 120_000);
    }

    private void prompt() {
        replyAction = "cn.local.quickrecorder.PAIR." + UUID.randomUUID();
        boolean posted = PairingReceiver.prompt(app, replyAction, pairPort);
        message = !posted ? "配对通知不可用，请开启通知或用分屏手动配对。"
                : pairPort == 0 ? "等待系统配对弹窗。打开后下拉通知，点「输入配对码」。"
                : "已找到本机配对端口 " + pairPort + "，请在配对通知里输入六位码。";
    }

    void reply(String action, CharSequence text) {
        if (current != this || stage != Stage.PAIR_PROMPT || replyAction == null || !replyAction.equals(action)) return;
        PairingInput input = PairingInput.parse(text, pairPort);
        if (input == null) {
            prompt();
            android.widget.Toast.makeText(app, "请按「配对端口 空格 六位码」回复", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        pair(input);
    }

    void pair(PairingInput input) {
        if (current != this || (stage != Stage.IDLE && stage != Stage.PAIR_PROMPT && stage != Stage.SEARCH)) return;
        if (stage != Stage.PAIR_PROMPT) resetAttempt();
        interactiveRequest = true;
        main.removeCallbacks(expire);
        replyAction = null;
        stage = Stage.PAIRING;
        message = "正在与本机配对…";
        PairingReceiver.result(app, message);
        final int ticket = generation;
        main.postDelayed(expire, 20_000);
        worker = background(() -> {
            try {
                LocalAdb.pair(input.port, input.code);
                main.post(() -> {
                    if (ticket != generation || current != this) return;
                    prefs.edit().putBoolean("pairedLocal", true).apply();
                    watchRecovery();
                    PairingReceiver.result(app, "配对成功，正在连接本机…");
                    if (connectPort != 0) open(connectPort, true);
                    else search(true);
                });
            } catch (Exception | LinkageError e) {
                postFailure(ticket, "配对失败。请保持系统配对弹窗打开，使用新的配对端口和六位码。", e);
            }
        });
    }

    void search(boolean manual) {
        if (current != this || !paired() || stage == Stage.ACTIVE || stage == Stage.CONNECTING) return;
        resetAttempt();
        interactiveRequest = manual;
        stage = Stage.SEARCH;
        message = "正在查找本机无线调试。请确认 Wi-Fi 已连接，且无线调试已打开。";
        discover(false);
        main.postDelayed(expire, 15_000);
    }

    private void discover(boolean pairing) {
        int ticket = generation;
        discovery = new LocalDiscovery(app, (isPair, port) -> {
            if (ticket != generation || current != this) return;
            if (isPair) {
                if (stage == Stage.PAIR_PROMPT && pairPort != port) {
                    pairPort = port;
                    prompt();
                }
                return;
            }
            connectPort = port;
            if (port != 0 && stage == Stage.SEARCH) open(port, interactiveRequest);
        });
        discovery.start(pairing);
    }

    void open(int port, boolean manual) {
        if (current != this || !paired() || !PairingInput.portValid(port) ||
                stage == Stage.ACTIVE || stage == Stage.CONNECTING) return;
        resetAttempt();
        interactiveRequest = manual;
        stage = Stage.CONNECTING;
        message = "正在验证本机的音量下键设备…";
        int ticket = generation;
        main.postDelayed(expire, 15_000);
        worker = background(() -> {
            try {
                Socket socket = LocalAdb.activate(port, app.getApplicationInfo().sourceDir);
                main.post(() -> {
                    if (ticket != generation || current != this) { closeSocket(socket); return; }
                    main.removeCallbacks(expire);
                    peer = socket;
                    stage = Stage.ACTIVE;
                    message = "完全熄屏增强已连接。现在可以关闭无线调试。";
                    keys.onEnhancedConnection(true);
                    PairingReceiver.connected(app);
                    worker = background(() -> read(ticket, socket));
                });
            } catch (RelayProtocol.UnsupportedDevice e) {
                postFailure(ticket, "未找到可用的独立音量下键，已使用普通模式。", e);
            } catch (Exception | LinkageError e) {
                postFailure(ticket, "连接失败。检查无线调试和连接端口，若已撤销授权请重新配对。", e);
            }
        });
    }

    private void read(int ticket, Socket socket) {
        try (DataInputStream input = new DataInputStream(socket.getInputStream())) {
            while (generation == ticket) {
                int action = input.readUnsignedByte();
                long time = input.readLong();
                if (action > VolumeInput.CANCEL) throw new IOException();
                main.post(() -> {
                    if (generation != ticket || current != this || socket != peer) return;
                    boolean cancel = action == VolumeInput.CANCEL || !VolumeInput.fresh(time, SystemClock.elapsedRealtime());
                    keys.onEnhancedButton(action == VolumeInput.DOWN || action == VolumeInput.REPEAT,
                            action == VolumeInput.REPEAT ? 1 : 0, time, cancel);
                });
            }
        } catch (IOException ignored) {
            main.post(() -> {
                if (generation != ticket || current != this) return;
                fail("增强连接中断，已切回普通模式。可打开无线调试重新激活。");
            });
        } finally { closeSocket(socket); }
    }

    private void postFailure(int ticket, String reason, Throwable error) {
        // Error messages can contain device information. Retain only the failure class.
        String kind = error.getClass().getSimpleName();
        main.post(() -> {
            if (ticket == generation && current == this) fail(reason + " (" + kind + ")");
        });
    }
    private void timeout() {
        fail(switch (stage) {
            case PAIR_PROMPT, PAIRING -> "配对已超时，请重新打开系统配对弹窗。";
            case SEARCH -> "未找到本机无线调试。开启后可重试，或填写无线调试首页的连接端口。";
            default -> "连接超时，请检查本机无线调试后重试。";
        });
    }
    private void fail(String reason) {
        boolean notify = interactiveRequest || stage == Stage.ACTIVE;
        resetAttempt();
        message = reason;
        Status.trace(app, reason);
        if (notify) PairingReceiver.result(app, reason);
    }
    void cancel() {
        resetAttempt();
        message = "已取消激活，当前使用普通模式。";
    }
    private void resetAttempt() {
        generation++;
        main.removeCallbacks(expire);
        main.removeCallbacks(reconnect);
        if (discovery != null) discovery.close();
        discovery = null;
        if (worker != null) worker.interrupt();
        worker = null;
        closeSocket(peer);
        peer = null;
        replyAction = null;
        pairPort = connectPort = 0;
        stage = Stage.IDLE;
        keys.onEnhancedConnection(false);
        PairingReceiver.clear(app);
    }
    void close() {
        if (current != this) return;
        current = null;
        resetAttempt();
        if (watchingWifi) try { networks.unregisterNetworkCallback(wifi); } catch (RuntimeException ignored) { }
        if (observing) try { app.getContentResolver().unregisterContentObserver(wireless); } catch (RuntimeException ignored) { }
    }
    private static Thread background(Runnable action) {
        Thread thread = new Thread(action, "QuickRecorder-Volume");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }
    private static void closeSocket(Socket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }
}
