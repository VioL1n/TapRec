package cn.local.quickrecorder;
import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.hardware.display.DisplayManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

public final class VolumeKeyService extends AccessibilityService {
    private final DoublePress gesture = new DoublePress();
    private int deviceId = -1;
    private long previousDown = -1;
    static volatile boolean connected, enhancedConnected;
    private WirelessActivation activation;
    private SharedPreferences state;
    private final SharedPreferences.OnSharedPreferenceChangeListener settings = (prefs, key) -> {
        if (key == null || "hotkey".equals(key) || "enhanced".equals(key)) {
            resetKeys();
            updateChannel();
        }
    };

    @Override protected void onServiceConnected() {
        resetKeys();
        connected = true;
        state = getSharedPreferences("state",0);
        state.edit().remove("wakeMode").remove("allowAdb").apply();
        state.registerOnSharedPreferenceChangeListener(settings);
        updateChannel();
        Status.note(this, state.getBoolean("hotkey",false) ? "音量键服务已连接" : "按键服务已连接，请开启应用内快捷键");
    }

    private void updateChannel() {
        boolean allow = android.os.Build.VERSION.SDK_INT >= 30 && connected && state.getBoolean("hotkey", false)
                && state.getBoolean("enhanced", false);
        if (allow && activation == null) {
            activation = new WirelessActivation(this);
            activation.start();
        } else if (!allow && activation != null) {
            activation.close();
            activation = null;
            onEnhancedConnection(false);
        }
    }

    // All input, source changes and shutdown run on the main looper.
    void onEnhancedConnection(boolean ready) {
        if (ready && (state == null || !state.getBoolean("enhanced", false) ||
                !state.getBoolean("hotkey", false) || activation == null)) return;
        if (enhancedConnected == ready) return;
        resetKeys();
        enhancedConnected = ready;
        Status.note(this, ready ? "完全熄屏增强已连接" : "增强已断开，恢复普通模式");
    }

    private void disconnect() {
        if (state == null) return;
        connected = false;
        state.unregisterOnSharedPreferenceChangeListener(settings);
        updateChannel();
        resetKeys();
        Status.trace(this, "系统按键服务已断开");
        state = null;
    }
    @Override public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }
    @Override public void onDestroy() { disconnect(); super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { resetKeys(); }
    private void resetKeys() { gesture.reset(); previousDown = -1; }
    @Override protected boolean onKeyEvent(KeyEvent e) {
        // One source per gesture, even as the screen changes between DOZE and OFF.
        if (enhancedConnected) return false;
        if (e.getKeyCode() != KeyEvent.KEYCODE_VOLUME_DOWN) { resetKeys(); return false; }
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (!down && e.getAction() != KeyEvent.ACTION_UP) { resetKeys(); return false; }
        if (deviceId != e.getDeviceId()) { resetKeys(); deviceId = e.getDeviceId(); }

        // Event timestamps use uptime. Include suspend time between deliveries, without
        // counting the main thread's dispatch delay as time spent holding the key.
        long time = e.getEventTime() + (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis());
        handleButton(down, e.getRepeatCount(), time, e.isCanceled());
        return false; // Never consume normal volume operation.
    }

    void onEnhancedButton(boolean down, int repeats, long time, boolean canceled) {
        if (!enhancedConnected || state == null || !state.getBoolean("enhanced", false)) return;
        long now = SystemClock.elapsedRealtime();
        if (time < 0 || time < now - 1500 || time > now + 10) {
            resetKeys();
            return;
        }
        handleButton(down, repeats, time, canceled);
    }

    private void handleButton(boolean down, int repeats, long time, boolean canceled) {
        if (state == null || !state.getBoolean("hotkey", false)) { resetKeys(); return; }
        boolean interactive = getSystemService(PowerManager.class).isInteractive();
        if (interactive && !getSystemService(KeyguardManager.class).isKeyguardLocked()) { resetKeys(); return; }
        DoublePress.Result result = gesture.handle(down, repeats, time, canceled);
        if (Status.traceLeft(this) > 0 && repeats == 0) {
            String timing = down ? (previousDown < 0 ? "" : " 间隔 " + (time - previousDown) + " ms")
                    : (previousDown < 0 ? "" : " 按住 " + (time - previousDown) + " ms");
            Status.trace(this, screenState(interactive) + (enhancedConnected ? " 增强" : " 系统") + (down ? " 音量下↓" : " 音量下↑")
                    + timing + " · " + result.reason);
        }
        if (down && repeats == 0) previousDown = time;
        if (result == DoublePress.Result.TRIGGER) {
            String source = enhancedConnected ? "增强" : "系统";
            String screen = screenState(interactive);
            Status.note(this, "已收到锁屏/熄屏双击 · " + source + " · " + screen);
            if (Status.recording) {
                if (!stopService(new Intent(this, RecorderService.class))) {
                    Status.note(this, "停止失败：录音服务未运行");
                    Status.buzz(this, false);
                }
            } else if (!Status.starting) {
                RecorderService.requestStart(this);
            } else {
                Status.trace(this, "录音服务正在启动，忽略本次双击");
            }
        }
    }
    private String screenState(boolean interactive) {
        Display display = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        int state = display == null ? Display.STATE_UNKNOWN : display.getState();
        if (state == Display.STATE_OFF) return "屏幕关闭";
        if (state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND) return "息屏显示";
        return interactive ? "锁屏" : "非交互";
    }
}
