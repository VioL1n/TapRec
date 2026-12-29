package cn.local.quickrecorder;
import android.Manifest;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.*;
import android.view.*;
import android.os.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import static org.robolectric.Shadows.shadowOf;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.*;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={35,36})
public class DiagnosticTest {
    Application app;
    SharedPreferences prefs;
    VolumeKeyService keys;
    ShadowApplication shadow;
    ServiceController<VolumeKeyService> service;
    long base;
    @Before public void init() {
        app=RuntimeEnvironment.getApplication();
        shadow=shadowOf(app);
        shadow.grantPermissions(Manifest.permission.RECORD_AUDIO,Manifest.permission.POST_NOTIFICATIONS);
        prefs=app.getSharedPreferences("state",0);
        prefs.edit().clear().putBoolean("hotkey",true).commit();
        Status.starting=Status.recording=false;
        service=Robolectric.buildService(VolumeKeyService.class).create();
        keys=service.get();
        keys.onServiceConnected();
        shadowOf(keys.getSystemService(PowerManager.class)).setIsInteractive(false);
        base=SystemClock.uptimeMillis()+10000;
    }
    @After public void destroy() {service.destroy();}
    void send(int downTime,int time, int action, int code, int flags) {
        assertFalse(keys.onKeyEvent(new KeyEvent(base+downTime,base+time,action,code,0,0,4,1,flags)));
    }
    void down(int t) {send(t,t,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_VOLUME_DOWN,0);}
    void tap(int t){down(t);send(t,t+50,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_VOLUME_DOWN,0);}
    void pair(int t){tap(t);tap(t+180);}
    String log(){return prefs.getString("log","");}

    @Test public void oldAdbFlagCannotActivateNewMode() {
        prefs.edit().putBoolean("allowAdb",true).commit();
        keys.onServiceConnected();
        assertFalse(prefs.contains("allowAdb"));
        keys.onEnhancedConnection(true);
        assertFalse(VolumeKeyService.enhancedConnected);
        assertNull(shadow.getNextStartedService());
        pair(0);
        assertNotNull(shadow.getNextStartedService());
    }

    @Test public void disconnectionClearsHalfGesture() {
        tap(0);
        keys.onUnbind(new Intent());
        keys.onServiceConnected();
        tap(200);
        assertNull(shadow.getNextStartedService());
        tap(390);
        assertNotNull(shadow.getNextStartedService());
    }

    @Test public void lostUpThenDouble() {
        Status.setTracing(keys,true);
        down(0); pair(5000);
        assertTrue(log(),log().contains("上次未抬起"));
        assertTrue(log(),log().contains("双击成立"));
        assertTrue(log(), Status.starting);
        Intent start=shadow.getNextStartedService();
        assertNotNull(log(), start);
        assertEquals(RecorderService.class.getName(), start.getComponent().getClassName());
        assertEquals(app.getPackageName(), start.getComponent().getPackageName());
        assertNull(shadow.getNextStartedService());
    }

    @Test public void normalStopAndCooldown() {
        Status.recording=true;
        pair(0);
        assertNotNull(shadow.getNextStoppedService());
        pair(320); tap(1300);
        assertNull(shadow.getNextStoppedService());
        tap(1500);
        assertNotNull(shadow.getNextStoppedService());
    }

    @Test public void canceledKeyNotCounted() {
        tap(0);down(100);send(100,150,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.FLAG_CANCELED);
        tap(250);
        assertNull(shadow.getNextStartedService());
    }

    @Test public void notLoggedWhenDisabledOrUnlocked() {
        tap(0); assertFalse(log().contains("音量下"));
        Status.setTracing(keys,true);
        prefs.edit().putBoolean("hotkey",false).commit();
        pair(1000);
        prefs.edit().putBoolean("hotkey",true).commit();
        shadowOf(keys.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(keys.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        pair(3000);
        assertNull(shadow.getNextStartedService());
        assertFalse(log(),log().contains("音量下"));
    }

    @Test public void lockedAndExpiration() {
        shadowOf(keys.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(keys.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
        Status.setTracing(keys,true);
        String start=log();
        send(0,0,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_VOLUME_UP,0);
        assertEquals(start,log());
        tap(80);
        assertTrue(log(),log().contains("音量下"));
        String before=log();
        prefs.edit().putLong("traceUntil",System.currentTimeMillis()-1).commit();
        tap(2000);
        assertEquals(before,log());
        tap(2170);
        assertNotNull(log(),shadow.getNextStartedService());
    }
    static View button(View root, String name) {
        if (name.equals(root.getTag()) || name.contentEquals(root.getContentDescription()==null ? "" : root.getContentDescription())) return root;
        if (root instanceof Button && ((Button)root).getText().toString().startsWith(name)) return root;
        if (root instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++){ View v=button(g.getChildAt(i),name); if(v!=null) return v; }
        return null;
    }

    @Test public void openAndCloseDiagnostics() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            View root=a.getWindow().getDecorView();
            button(root,"设置").performClick();
            assertNotNull(button(root,"增强模式"));
            button(root,"检测息屏双击").performClick();
            button(root,"开始 10 分钟").performClick();
            assertTrue(log(),Status.traceLeft(a)>0);
            button(root,"结束检测").performClick();
            assertEquals(0,Status.traceLeft(a));
            button(root,"清空诊断").performClick();
            assertEquals("",log());
        }
    }

    @Test public void permissionDeniedCanRetry() {
        shadow.denyPermissions(Manifest.permission.RECORD_AUDIO);
        pair(100);
        assertNull(shadow.getNextStartedService());
        assertFalse(Status.starting);
        assertTrue(log(),log().contains("未开始"));
        shadow.grantPermissions(Manifest.permission.RECORD_AUDIO);
        pair(3000);
        assertNotNull(log(),shadow.getNextStartedService());
    }

    @Test public void separateDevicesAndOtherKeys() {
        tap(100);
        keys.onKeyEvent(new KeyEvent(base+250,base+250,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_VOLUME_DOWN,0,0,5,1,0));
        keys.onKeyEvent(new KeyEvent(base+250,base+310,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_VOLUME_DOWN,0,0,5,1,0));
        assertNull(shadow.getNextStartedService());
        tap(550);
        send(690,690,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_VOLUME_UP,0);
        tap(740);
        assertNull(shadow.getNextStartedService());
        tap(910);
        assertNotNull(shadow.getNextStartedService());
    }

    @Test public void fileAuthority() throws Exception {
        String fileName="20261229_120000_001.m4a";
        java.io.File file=new java.io.File(Status.dir(keys), fileName);
        java.nio.file.Files.write(file.toPath(),new byte[]{1,2,3});
        String authority=app.getPackageName()+".files";
        String wrong=authority.equals("cn.local.quickrecorder.files")
                ? "cn.local.quickrecorder.diagnostic.files" : "cn.local.quickrecorder.files";
        RecordingProvider provider=Robolectric.setupContentProvider(RecordingProvider.class,authority);
        android.net.Uri good=android.net.Uri.parse("content://"+authority+"/"+fileName);
        android.net.Uri other=android.net.Uri.parse("content://"+wrong+"/"+fileName);
        try (android.database.Cursor row=provider.query(good,null,null,null,null)) {
            assertNotNull(row);
            assertEquals(1, row.getCount());
        }
        assertNull(provider.query(other,null,null,null,null));
        assertNull(provider.query(android.net.Uri.withAppendedPath(good,"x"),null,null,null,null));
        assertThrows(java.io.FileNotFoundException.class,()->provider.openFile(good,"w"));
        assertTrue(file.delete());
    }

    @Test public void serviceLifecycle() {
        Status.setTracing(app,true);
        pair(0);
        Intent start=shadow.getNextStartedService();
        assertNotNull(start);
        ServiceController<RecorderService> sc=Robolectric.buildService(RecorderService.class,start).create();
        try {
            assertEquals(android.app.Service.START_NOT_STICKY,sc.get().onStartCommand(start,0,1));
            assertTrue(log(),Status.recording);
            assertFalse(Status.starting);
            assertTrue(log(),log().contains("麦克风前台服务已启动"));
            assertTrue(log(),log().contains("录音已启动"));
            assertEquals(android.app.Service.START_NOT_STICKY,sc.get().onStartCommand(new Intent("STOP"),0,2));
        } finally { sc.destroy(); }
        assertFalse(Status.recording);
        assertFalse(Status.starting);
    }
}
