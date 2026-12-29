package cn.local.quickrecorder;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={35,36})
public class EnhancedTest {
    private Application app;
    private ShadowApplication shadow;
    private ServiceController<VolumeKeyService> controller;
    private VolumeKeyService keys;
    private SharedPreferences prefs;
    private long base;

    @Before public void init() {
        app = RuntimeEnvironment.getApplication();
        shadow = shadowOf(app);
        shadow.grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        prefs = app.getSharedPreferences("state", 0);
        prefs.edit().clear().putBoolean("hotkey", true).commit();
        Status.starting = Status.recording = false;
        controller = Robolectric.buildService(VolumeKeyService.class).create();
        keys = controller.get();
        keys.onServiceConnected();
        shadowOf(keys.getSystemService(PowerManager.class)).setIsInteractive(false);
        SystemClock.sleep(4000);
        base = SystemClock.elapsedRealtime() - 440;
    }
    @After public void destroy() {
        controller.destroy();
        assertNull(WirelessActivation.current);
        assertFalse(VolumeKeyService.enhancedConnected);
    }
    private void enable() {
        prefs.edit().putBoolean("enhanced", true).commit();
        assertNotNull(WirelessActivation.current);
        assertEquals(WirelessActivation.Stage.IDLE, WirelessActivation.current.stage());
        keys.onEnhancedConnection(true);
    }
    private void rawTap(long t) {
        keys.onEnhancedButton(true, 0, t, false);
        keys.onEnhancedButton(false, 0, t + 70, false);
    }
    private void systemTap(long t) {
        assertFalse(keys.onKeyEvent(new KeyEvent(t,t,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_VOLUME_DOWN,0)));
        assertFalse(keys.onKeyEvent(new KeyEvent(t,t+50,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_VOLUME_DOWN,0)));
    }
    @Test public void oneSourceAtATimeWithAutomaticFallback() {
        enable();
        systemTap(base);
        systemTap(base + 230);
        assertNull(shadow.getNextStartedService());
        rawTap(base);
        rawTap(base + 250);
        assertNotNull(shadow.getNextStartedService());
        assertNull(shadow.getNextStartedService());
        Status.starting = false;
        keys.onEnhancedConnection(false);
        rawTap(base);
        rawTap(base + 200);
        assertNull(shadow.getNextStartedService());
        systemTap(base + 2000);
        systemTap(base + 2200);
        assertNotNull(shadow.getNextStartedService());
    }
    @Test public void switchingNeverCombinesTwoPartialGestures() {
        systemTap(base);
        enable();
        rawTap(base + 140);
        keys.onEnhancedConnection(false);
        systemTap(base + 300);
        assertNull(shadow.getNextStartedService());
    }
    @Test public void staleUnlockedAndDisabledInputCannotTrigger() {
        enable();
        rawTap(base - 2300);
        rawTap(base - 2100);
        shadowOf(keys.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(keys.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        rawTap(base);
        rawTap(base + 210);
        shadowOf(keys.getSystemService(PowerManager.class)).setIsInteractive(false);
        prefs.edit().putBoolean("enhanced", false).commit();
        assertFalse(VolumeKeyService.enhancedConnected);
        rawTap(base);
        rawTap(base + 210);
        assertNull(shadow.getNextStartedService());
    }
    @Test public void optInRequiresConfirmationAndCanBeDisabled() {
        assertNull(WirelessActivation.current);
        try (ActivityController<MainActivity> a = Robolectric.buildActivity(MainActivity.class).setup()) {
            View root = a.get().getWindow().getDecorView();
            DiagnosticTest.button(root,"设置").performClick();
            DiagnosticTest.button(root,"增强模式").performClick();
            Switch toggle = (Switch)DiagnosticTest.button(root,"使用增强模式");
            assertFalse(toggle.isChecked());
            toggle.performClick();
            assertFalse(toggle.isChecked());
            assertNull(WirelessActivation.current);
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(toggle.isChecked());
            assertNotNull(WirelessActivation.current);
            assertFalse(VolumeKeyService.enhancedConnected);
            toggle.performClick();
            assertNull(WirelessActivation.current);
            assertFalse(prefs.getBoolean("enhanced",false));
        }
        assertNull(shadow.getNextStartedService());
    }
    @Test public void disablingEnhancedDoesNotStopARecording() {
        enable();
        Status.recording = true;
        prefs.edit().remove("enhanced").commit();
        assertTrue(Status.recording);
        assertNull(shadow.getNextStoppedService());
    }
    @Test public void pairedCommandIsFixedAndRejectsMetacharacters() {
        String path = "/data/app/~~abc-123_==/cn.local.quickrecorder.release-s1_a==/base.apk";
        assertTrue(LocalAdb.readerCommand(path).contains("cn.local.quickrecorder.VolumeDownReader"));
        for (String bad : new String[]{"/data/app/../base.apk", "/tmp/base.apk", path+";id", "/data/app/a'b/base.apk"}) {
            assertThrows(IllegalArgumentException.class, () -> LocalAdb.readerCommand(bad));
        }
    }
}
