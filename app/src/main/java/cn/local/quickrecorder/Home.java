package cn.local.quickrecorder;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;
import static cn.local.quickrecorder.Symbol.Kind;
import static cn.local.quickrecorder.MainActivity.Page;

final class Home implements MainActivity.Screen {
    private final MainActivity a;
    private final Ui ui;
    private final TextView mode, explanation;
    private final ImageView tile;
    private final LinearLayout shortcut;
    private final RecordingList library;
    private final RecordingDock dock;
    private boolean previousRecording, previousActive;

    Home(MainActivity a) {
        this.a = a;
        ui = a.ui;
        LinearLayout page = ui.page();
        LinearLayout heading = ui.row();
        TextView title = ui.label(a.getString(R.string.app_name),33,ui.text,750);
        title.setLetterSpacing(-.025f);
        title.setAccessibilityHeading(true);
        heading.addView(title,ui.flex());
        heading.addView(ui.iconButton(Kind.GEAR,"设置",24,ui.tint,ui.surface,() -> a.show(Page.SETTINGS)),
                ui.dp(48),ui.dp(48));
        ui.add(page,heading,18);
        shortcut = ui.row();
        shortcut.setPadding(ui.dp(15),ui.dp(14),ui.dp(12),ui.dp(14));
        shortcut.setBackground(ui.feedback(ui.surface,20));
        tile = ui.tile(Kind.VOLUME,Ui.BLUE,42);
        shortcut.addView(tile,ui.dp(42),ui.dp(42));
        LinearLayout words = ui.column();
        words.setPadding(ui.dp(13),0,ui.dp(6),0);
        mode = ui.label("",17,ui.text,600);
        words.addView(mode);
        explanation = ui.label("",13,ui.muted,400);
        ui.add(words,explanation,4);
        shortcut.addView(words,ui.flex());
        shortcut.addView(ui.icon(Kind.NEXT,ui.tertiary,17),ui.dp(18),ui.dp(18));
        shortcut.setOnClickListener(v -> a.show(Page.SETTINGS));
        ui.add(page,shortcut,18);

        library = new RecordingList(a);
        dock = new RecordingDock(a,library::stopPlayback);
        if (ui.compact) ui.add(page,dock.root,16);
        LinearLayout header = ui.row();
        header.addView(library.title,ui.flex());
        header.addView(ui.iconButton(Kind.REFRESH,"刷新录音列表",21,ui.tint,Color.TRANSPARENT,library::load),
                ui.dp(48),ui.dp(48));
        ui.add(page,header,14);
        page.addView(library.container,MATCH_PARENT,WRAP_CONTENT);
        ui.mount(page,null,ui.compact ? null : dock.root);
    }

    @Override public void resumed() { library.load();refresh(); }
    @Override public void paused() { library.stopPlayback(); }
    @Override public void refresh() {
        boolean recording = Status.recording;
        if (recording || Status.starting) library.stopPlayback();
        if (previousRecording && !recording) library.load();
        previousRecording = recording;
        dock.refresh();
        boolean active = VolumeKeyService.enhancedConnected;
        if (previousActive != active) {
            tile.setImageDrawable(new Symbol(active ? Kind.BOLT : Kind.VOLUME,Color.WHITE,ui.dp(29)));
            tile.setBackground(ui.shape(active ? Ui.INDIGO : Ui.BLUE,11));
            previousActive = active;
        }
        SharedPreferences prefs = a.prefs();
        String title = active ? "增强模式 · 已连接" : "普通模式";
        String hint;
        if (!prefs.getBoolean("hotkey",false)) {
            title = "设置锁屏快捷键";
            hint = "双击音量下键，开始或停止录音";
        } else if (!VolumeKeyService.connected) hint = "请开启系统无障碍服务";
        else if (!a.hasMic()) hint = "请先允许麦克风权限";
        else if (!RecorderService.notificationsReady(a)) hint = "请先开启录音通知";
        else if (active) hint = "完全熄屏时也可双击音量下键";
        else if (prefs.getBoolean("enhanced",false)) hint = "增强未连接，息屏双击需要常显";
        else hint = "双击音量下键 · 需要息屏常显";
        if (!title.contentEquals(mode.getText()) || !hint.contentEquals(explanation.getText())) {
            mode.setText(title);
            explanation.setText(hint);
            shortcut.setContentDescription(title+"。"+hint+"。前往设置");
        }
    }
}
