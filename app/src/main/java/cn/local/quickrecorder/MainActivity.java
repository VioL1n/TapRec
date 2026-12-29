package cn.local.quickrecorder;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** A single activity keeps playback, settings and recording ownership independent. */
public final class MainActivity extends Activity {
    enum Page { HOME, SETTINGS, GUIDE, DETECTION, ENHANCEMENT }
    interface Screen {
        void refresh();
        default void resumed() { refresh(); }
        default void paused() { }
    }

    Ui ui;
    private Page page;
    private Screen screen;
    private OnBackInvokedCallback back;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            screen.refresh();
            main.postDelayed(this, page == Page.HOME && Status.recording ? 80 : 500);
        }
    };

    SharedPreferences prefs() { return getSharedPreferences("state",MODE_PRIVATE); }
    boolean hasMic() { return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        prefs().edit().remove("wakeMode").remove("allowAdb").apply();
        Page initial = Page.HOME;
        if (state != null) {
            try { initial = Page.valueOf(state.getString("page", "HOME")); }
            catch (IllegalArgumentException ignored) { }
        }
        show(initial);
    }
    void show(Page next) {
        if (screen != null) screen.paused();
        page = next;
        if (Build.VERSION.SDK_INT >= 33) {
            if (back != null) getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
            back = page == Page.HOME ? null : this::navigateBack;
            if (back != null) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, back);
        }
        screen = switch (page) {
            case HOME -> new Home(this);
            case SETTINGS -> new SettingsScreen(this);
            case GUIDE -> HelpScreens.guide(this);
            case DETECTION -> HelpScreens.diagnostics(this);
            case ENHANCEMENT -> new EnhancementScreen(this);
        };
        screen.resumed();
    }
    void navigateBack() {
        switch (page) {
            case HOME -> finish();
            case SETTINGS -> show(Page.HOME);
            default -> show(Page.SETTINGS);
        }
    }
    // Android 10–12 dispatch back here. API 33+ uses OnBackInvokedDispatcher above.
    @SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed() { navigateBack(); }

    void requestPermissions() {
        prefs().edit().putBoolean("askedMic",true).apply();
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.POST_NOTIFICATIONS},7);
        else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},7);
    }
    void openSettings(String action) {
        Intent intent = new Intent(action);
        if (Settings.ACTION_APP_NOTIFICATION_SETTINGS.equals(action))
            intent.putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());
        if (Settings.ACTION_APPLICATION_DETAILS_SETTINGS.equals(action))
            intent.setData(android.net.Uri.fromParts("package",getPackageName(),null));
        try { startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this,"请在手机的系统设置中手动打开此项",Toast.LENGTH_LONG).show();
        }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("page",page.name());
    }
    @Override protected void onResume() {
        super.onResume();
        screen.resumed();
        main.removeCallbacks(tick);
        main.postDelayed(tick,150);
    }
    @Override protected void onPause() {
        main.removeCallbacks(tick);
        screen.paused();
        super.onPause();
    }
}
