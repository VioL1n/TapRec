package cn.local.quickrecorder;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.os.Build;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import android.widget.TextView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import static cn.local.quickrecorder.DiagnosticTest.button;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {29, 30, 35, 36}, qualifiers = "zh-rCN-w393dp-h852dp-port-notnight-xhdpi")
public class InterfaceTest {
    private Application app;

    @Before public void freshInstall() {
        app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("state", 0).edit().clear().commit();
        VolumeKeyService.connected = VolumeKeyService.enhancedConnected = false;
        Status.starting = Status.recording = Status.inputSilenced = false;
    }

    @After public void reset() {
        VolumeKeyService.connected = VolumeKeyService.enhancedConnected = false;
        Status.starting = Status.recording = Status.inputSilenced = false;
    }

    private static boolean hasText(View view, String fragment) {
        if (view instanceof TextView v && v.getText().toString().contains(fragment)) return true;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++)
                if (hasText(group.getChildAt(i), fragment)) return true;
        }
        return false;
    }

    @Test public void launcherTitleAndSettingsShareTheSameName() throws Exception {
        String name = app.getPackageName().endsWith(".dev") ? "TapRec Dev" : "TapRec";
        assertEquals(name, app.getApplicationInfo().loadLabel(app.getPackageManager()).toString());
        String version = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
        try (ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup()) {
            View root = c.get().getWindow().getDecorView();
            assertTrue(hasText(root, name));
            button(root, "设置").performClick();
            assertTrue(hasText(root, name + "  " + version));
            button(root, "增强模式").performClick();
            assertTrue(hasText(root, name + " · 本机配对"));
            assertTrue(hasText(root, "TapRec@Android"));
        }
    }

    @Test public void notificationNamesFollowLauncherLabel() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        String name = app.getString(R.string.app_name);
        try {
            assertTrue(PairingReceiver.prompt(app, "test-pair", 0));
            assertEquals(name + " · 本机配对", notificationTitle(manager));
            PairingReceiver.result(app, "测试");
            assertEquals(name + " · 本机激活", notificationTitle(manager));
            PairingReceiver.connected(app);
            assertEquals(name + " · 完全熄屏增强已连接", notificationTitle(manager));
        } finally {
            PairingReceiver.clear(app);
        }
    }

    private static String notificationTitle(NotificationManager manager) {
        var active = manager.getActiveNotifications();
        assertEquals(1, active.length);
        return active[0].getNotification().extras.getCharSequence(Notification.EXTRA_TITLE).toString();
    }

    @Test public void guideExplainsBothModesAndSurvivesRecreation() {
        try (ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup()) {
            View root = c.get().getWindow().getDecorView();
            assertNotNull(button(root, "允许麦克风"));
            assertTrue(hasText(root, "暂无录音"));
            button(root, "设置").performClick();
            assertFalse(((Switch) button(root, "启用双击快捷键")).isChecked());
            button(root, "使用手册").performClick();
            assertTrue(hasText(root, "需要开启息屏常显"));
            assertTrue(hasText(root, "开发者选项"));
            assertTrue(hasText(root, "无线调试"));
            assertTrue(hasText(root, "配对端口"));
            c.recreate();
            root = c.get().getWindow().getDecorView();
            assertTrue(hasText(root, "重新激活"));
            button(root, "返回").performClick();
            assertNotNull(button(root, "系统无障碍服务"));
            button(root, "返回").performClick();
            assertTrue(hasText(root, "设置锁屏快捷键"));
            assertNull(shadowOf(app).getNextStartedService());
        }
    }

    @Test public void shortcutNeedsConsentAndEnhancementRequiresCompatibleOsAndService() {
        try (ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a = c.get();
            View root = a.getWindow().getDecorView();
            button(root, "设置").performClick();
            Switch shortcut = (Switch) button(root, "启用双击快捷键");
            shortcut.performClick();
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(shortcut.isChecked());
            shortcut.performClick();
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(shortcut.isChecked());
            button(root, "增强模式").performClick();
            assertFalse(button(root, "使用增强模式").isEnabled());
            VolumeKeyService.connected = true;
            a.show(MainActivity.Page.ENHANCEMENT);
            assertEquals(Build.VERSION.SDK_INT >= 30, button(root, "使用增强模式").isEnabled());
            assertFalse(a.prefs().getBoolean("enhanced", false));
            assertNull(shadowOf(app).getNextStartedService());
        }
    }

    @Test @Config(qualifiers = "zh-rCN-w320dp-h560dp-port-night-xhdpi")
    public void compactRecordingUiAndReconnectionStatus() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        app.getSharedPreferences("state", 0).edit().putBoolean("hotkey", true).putBoolean("enhanced", true).commit();
        VolumeKeyService.connected = true;
        try (ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a = c.get();
            View root = a.getWindow().getDecorView();
            assertTrue(a.ui.compact && a.ui.dark);
            assertTrue(hasText(root, "增强未连接"));
            assertTrue(hasText(root, "00:00.0"));
            assertNotNull(button(root, "开始录音"));
            assertEquals("59:59.9", RecordingDock.time(3_599_999));
            assertEquals("1:00:00.0", RecordingDock.time(3_600_000));
            VolumeKeyService.enhancedConnected = true;
            Status.recording = Status.inputSilenced = true;
            a.show(MainActivity.Page.HOME);
            assertTrue(hasText(root, "增强模式 · 已连接"));
            assertTrue(hasText(root, "系统已将麦克风静音"));
            assertNotNull(button(root, "停止并保存"));
            assertNull(shadowOf(app).getNextStartedService());
        }
    }
}
