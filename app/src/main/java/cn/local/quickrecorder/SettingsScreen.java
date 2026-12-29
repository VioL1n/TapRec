package cn.local.quickrecorder;

import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.widget.*;

import static cn.local.quickrecorder.MainActivity.Page;
import static cn.local.quickrecorder.Symbol.Kind;

final class SettingsScreen implements MainActivity.Screen {
    private final MainActivity a;
    private final Ui ui;
    private final Switch hotkey;
    private final TextView connection, mode, mic, notice, activation, keyNote;
    private boolean updating;

    SettingsScreen(MainActivity activity) {
        a=activity;
        ui=a.ui;
        LinearLayout page=ui.page();
        LinearLayout keys=ui.group(page,"锁屏快捷键");
        hotkey=ui.toggle(keys,Kind.VOLUME,Ui.BLUE,"启用双击快捷键");
        hotkey.setOnCheckedChangeListener((button,on) -> toggle(on));
        connection=ui.link(keys,Kind.PERSON,Ui.INDIGO,"系统无障碍服务",
                () -> a.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        keyNote=ui.note(page,"");
        LinearLayout modes=ui.group(page,"录音模式");
        mode=ui.link(modes,Kind.CLOCK,Ui.ORANGE,"普通模式",() -> a.show(Page.GUIDE));
        activation=ui.link(modes,Kind.BOLT,Ui.INDIGO,"增强模式",() -> a.show(Page.ENHANCEMENT));
        ui.note(page,"普通模式需要开启息屏常显。增强模式支持完全熄屏，首次激活需要开发者选项中的无线调试。");
        LinearLayout permissions=ui.group(page,"录音权限");
        mic=ui.link(permissions,Kind.MIC,Ui.CORAL,"麦克风",() -> {
            if (a.hasMic() || (a.prefs().getBoolean("askedMic",false)
                    && !a.shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO))) {
                a.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            } else a.requestPermissions();
        });
        notice=ui.link(permissions,Kind.BELL,Ui.GREEN,"录音通知",() -> {
            if (Build.VERSION.SDK_INT>=33 && a.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS))
                a.requestPermissions();
            else a.openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        });
        ui.note(page,"录音期间保留持续通知，可从通知停止并保存。");
        LinearLayout help=ui.group(page,"帮助与隐私");
        ui.link(help,Kind.BOOK,Ui.BLUE,"使用手册",() -> a.show(Page.GUIDE));
        ui.link(help,Kind.WAVE,Ui.INDIGO,"检测息屏双击",() -> a.show(Page.DETECTION));
        ui.link(help,Kind.SHIELD,Ui.GRAY,"权限与隐私",() -> disclosure(false));
        ui.add(page,ui.centered(versionLabel(),13,ui.muted,400),23);
        ui.mount(page,ui.navigation("设置",a::navigateBack),null);
    }

    private String versionLabel() {
        String name = a.getString(R.string.app_name);
        try {
            String version = a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;
            return version == null ? name : name + "  " + version;
        } catch (PackageManager.NameNotFoundException ignored) {
            return name;
        }
    }

    private void toggle(boolean on) {
        if (updating) return;
        if (!on) {
            a.prefs().edit().putBoolean("hotkey",false).remove("enhanced").remove("traceUntil").apply();
            refresh();
        } else {
            checked(false);
            disclosure(true);
        }
    }
    private void checked(boolean value) {
        updating = true;
        hotkey.setChecked(value);
        updating = false;
    }
    private void disclosure(boolean enable) {
        AlertDialog.Builder b=new AlertDialog.Builder(a)
                .setTitle(enable ? "启用双击快捷键？" : "权限与隐私")
                .setMessage("锁屏或息屏时双击音量下键开始录音，再次双击停止。音量仍会变化。系统可能限制按键转发或后台麦克风。\n\n"
                        + "无障碍服务仅申请按键过滤，不读取屏幕或窗口内容。可随时关闭快捷键和系统服务。\n\n"
                        + "增强模式另行授权。网络权限用于发现和连接本机无线调试，不上传录音。文件只保存在本机，主动导出后才交给你选择的应用。\n\n"
                        + "请只录制有权录制的内容。");
        if (enable) b.setNegativeButton("取消",null).setPositiveButton("理解并开启",(d,w) -> {
            a.prefs().edit().putBoolean("hotkey",true).apply();
            refresh();
        });
        else b.setPositiveButton("知道了",null);
        b.show();
    }
    private void value(TextView label, String text, boolean active) {
        Ui.set(label,text);
        label.setTextColor(active ? ui.positive : ui.muted);
    }
    @Override public void refresh() {
        boolean enabled=a.prefs().getBoolean("hotkey",false);
        checked(enabled);
        boolean connected=VolumeKeyService.connected;
        boolean ready=enabled && connected;
        value(connection,connected ? "已连接" : "去开启",connected);
        Ui.set(keyNote,!enabled ? "先开启快捷键，再允许本应用的无障碍服务。"
                : !connected ? "请在系统无障碍设置中开启「"+a.getString(R.string.app_name)+"」。"
                : "锁屏或息屏时，双击音量下键开始，再次双击停止。");
        boolean live=VolumeKeyService.enhancedConnected;
        value(mode,!ready ? "查看说明" : live ? "备用" : "使用中",ready && !live);
        value(activation,live ? "已连接" : a.prefs().getBoolean("enhanced",false) ? "待激活" : "未开启",live);
        boolean hasMic=a.hasMic(), notifications=RecorderService.notificationsReady(a);
        value(mic,hasMic ? "已允许" : "去允许",hasMic);
        value(notice,notifications ? "已开启" : "去开启",notifications);
    }
}
