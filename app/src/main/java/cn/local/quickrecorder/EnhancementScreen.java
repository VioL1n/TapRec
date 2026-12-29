package cn.local.quickrecorder;

import android.app.AlertDialog;
import android.os.Build;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;

import static cn.local.quickrecorder.Symbol.Kind;
import static cn.local.quickrecorder.WirelessActivation.Stage;

final class EnhancementScreen implements MainActivity.Screen {
    private final MainActivity a;
    private final Ui ui;
    private final Switch toggle;
    private final TextView status;
    private final LinearLayout setup, guide;
    private final Button pair, activate, cancel;
    private final LinearLayout manual;
    private boolean updating;

    EnhancementScreen(MainActivity activity) {
        a = activity;
        ui = a.ui;
        LinearLayout page = ui.page();
        LinearLayout group = ui.group(page,"完全熄屏");
        toggle = ui.toggle(group,Kind.BOLT,Ui.INDIGO,"使用增强模式");
        toggle.setOnCheckedChangeListener((v,on) -> toggle(on));
        status = ui.note(page,"");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        setup = ui.column();
        ui.add(page,setup,0);
        activate = ui.button("重新激活",true,() -> {
            WirelessActivation w = WirelessActivation.current;
            if (w!=null) w.search(true);
        });
        pair = ui.button("首次配对",true,() -> {
            WirelessActivation w = WirelessActivation.current;
            if (w==null) return;
            w.beginPair();
            a.openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        });
        cancel = ui.button("取消本次操作",false,() -> {
            WirelessActivation w = WirelessActivation.current;
            if (w!=null) w.cancel();
        });
        ui.add(setup,activate,15);
        ui.add(setup,pair,10);
        ui.add(setup,cancel,12);
        manual=ui.column();
        ui.add(setup,manual,0);
        LinearLayout links = ui.group(manual,"");
        ui.link(links,Kind.SLIDERS,Ui.GRAY,"手动填写端口",this::manual);
        ui.link(links,Kind.WIFI,Ui.BLUE,"打开开发者选项",
                () -> a.openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));

        guide = ui.column();
        ui.add(page,guide,0);
        LinearLayout steps = ui.group(guide,"第一次使用");
        ui.article(steps,"1   打开无线调试","连接可信的 Wi-Fi。点「首次配对」，进入开发者选项并打开「无线调试」。");
        ui.article(steps,"2   获取配对码","进入「无线调试」，点「使用配对码配对设备」。保留系统弹窗。");
        ui.article(steps,"3   在通知中配对","下拉并展开「"+a.getString(R.string.app_name)+" · 本机配对」通知，点「输入配对码」。若未识别端口，请依次输入配对端口、空格和六位码。");
        ui.article(steps,"4   确认连接","首页显示「增强模式 · 已连接」后，可关闭无线调试。等屏幕全黑再双击音量下键测试。");
        LinearLayout recovery = ui.group(page,"连接与授权");
        ui.article(recovery,"重启或连接中断","系统按键服务和无线调试可用时会尝试重连。若未恢复，请连接 Wi-Fi、打开无线调试，再点「重新激活」。");
        ui.article(recovery,"停用或取消授权","关闭增强开关即可回到普通模式。要撤销配对，在系统无线调试的已配对设备中忘记 "+LocalAdb.DEVICE_NAME+"。从 1.0 升级时，原有配对可能仍显示 QuickRecorder@Android。");
        ui.note(page,"适用于 Android 11 及以上且有独立音量下键的兼容设备。无需额外安装 Shizuku。");
        ui.mount(page,ui.navigation("增强模式",a::navigateBack),null);
    }
    private void toggle(boolean on) {
        if (updating) return;
        if (!on) {
            a.prefs().edit().remove("enhanced").apply();
            refresh();
            return;
        }
        checked(false);
        new AlertDialog.Builder(a).setTitle("开启完全熄屏增强？")
                .setMessage("无线调试会授予较高的 ADB 权限。请只在信任的 Wi-Fi 上配对。配对码不保存。\n\n"
                        + "本应用仅用它启动本机独立音量下键的监听。激活后即断开 ADB 连接，可关闭无线调试。录音仍需你双击或手动开始，通知可停止。\n\n"
                        + "关闭快捷键也会停用增强。")
                .setNegativeButton("取消",null)
                .setPositiveButton("同意并开启",(d,w) -> {
                    if (VolumeKeyService.connected && a.prefs().getBoolean("hotkey",false))
                        a.prefs().edit().putBoolean("enhanced",true).apply();
                    refresh();
                }).show();
    }
    private void checked(boolean on) {
        updating=true;
        toggle.setChecked(on);
        updating=false;
    }
    @Override public void refresh() {
        boolean on=a.prefs().getBoolean("enhanced",false);
        boolean eligible = a.prefs().getBoolean("hotkey",false) && VolumeKeyService.connected;
        boolean available = Build.VERSION.SDK_INT >= 30;
        WirelessActivation w = WirelessActivation.current;
        checked(on);
        toggle.setEnabled(on || (available && eligible));
        Ui.set(status,!available ? "本机配对需要 Android 11 或更高版本。"
                : !eligible ? "返回设置，先开启双击快捷键和系统无障碍服务。"
                : !on ? "当前使用普通模式。开启后可通过本机无线调试激活。"
                : w == null ? "等待按键服务连接…" : w.message());
        status.setTextColor(VolumeKeyService.enhancedConnected ? ui.positive : ui.muted);
        setup.setVisibility(on && w!=null ? View.VISIBLE : View.GONE);
        guide.setVisibility(w == null || !w.paired() || w.stage() == Stage.PAIR_PROMPT ? View.VISIBLE : View.GONE);
        if (!on || w==null) return;
        boolean idle = w.stage()==Stage.IDLE;
        boolean waiting = w.stage()==Stage.PAIR_PROMPT || w.stage()==Stage.SEARCH;
        boolean live = w.stage()==Stage.ACTIVE;
        activate.setVisibility(idle && w.paired() ? View.VISIBLE : View.GONE);
        pair.setVisibility(idle ? View.VISIBLE : View.GONE);
        Ui.set(pair,w.paired() ? "重新配对" : "首次配对");
        cancel.setVisibility(idle || live ? View.GONE : View.VISIBLE);
        manual.setVisibility(idle || waiting ? View.VISIBLE : View.GONE);
    }

    private EditText number(String hint, int length, boolean sensitive) {
        EditText f = new EditText(a);
        f.setHint(hint);
        f.setSingleLine(true);
        f.setInputType(InputType.TYPE_CLASS_NUMBER | (sensitive ? InputType.TYPE_NUMBER_VARIATION_PASSWORD : 0));
        f.setSaveEnabled(false);
        f.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        f.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        return f;
    }
    private void manual() {
        WirelessActivation w = WirelessActivation.current;
        if (w==null) return;
        boolean pairing = !w.paired() || w.stage()==Stage.PAIR_PROMPT;
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(22), ui.dp(12), ui.dp(22), 0);
        box.addView(ui.label(pairing ? "分屏保留系统的配对弹窗。填入该弹窗中冒号后的端口和六位码。"
                : "填写「无线调试」首页 IP 地址冒号后的连接端口。配对弹窗里的端口仅用于首次配对。",14,ui.muted,400));
        EditText port = number(pairing ? "配对端口" : "连接端口",5,false);
        EditText code = number("六位配对码",6,true);
        ui.add(box,port,14);
        if (pairing) ui.add(box,code,10);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle(pairing ? "分屏配对" : "手动连接本机")
                .setView(box).setNegativeButton("取消",null).setPositiveButton(pairing ? "配对" : "连接",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d -> code.setText(""));
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int value = PairingInput.parsePort(port.getText().toString());
            if (value==0) { port.setError("请输入有效端口"); return; }
            if (pairing) {
                PairingInput entry=PairingInput.parse(code.getText(), value);
                if (entry==null) { code.setError("需要六位数字"); return; }
                w.pair(entry);
            } else w.open(value,true);
            dialog.dismiss();
        });
    }
}
