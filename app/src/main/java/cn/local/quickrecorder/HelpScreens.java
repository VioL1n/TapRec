package cn.local.quickrecorder;

import android.graphics.Typeface;
import android.widget.*;
import java.util.Locale;

final class HelpScreens {
    static MainActivity.Screen guide(MainActivity a) {
        Ui ui = a.ui;
        LinearLayout page=ui.page();
        LinearLayout start=ui.group(page,"开始使用");
        ui.article(start,"先录一段试听","允许麦克风和通知。轻点首页的红色按钮开始，几秒后点方块停止。点录音左侧的播放键试听。");
        ui.article(start,"再开启快捷键","在设置里开启「启用双击快捷键」，再到系统无障碍服务中允许「"+a.getString(R.string.app_name)+"」。若已安装旧版，只保留一份应用的快捷键。");
        ui.article(start,"升级与迁移","从 1.0 直接覆盖安装可保留录音和设置。更新后若增强连接中断，打开无线调试并点「重新激活」。从 0.4 或测试版迁移时，请先导出录音并停用旧版快捷键，再在本应用中授权和配对。");
        LinearLayout ordinary=ui.group(page,"普通模式 · 默认");
        ui.article(ordinary,"需要开启息屏常显","在系统设置中搜索「息屏显示」或「常显」，把显示时间设为「始终显示」。如果仅显示 10 秒，时钟消失后可能收不到按键。无需开发者选项。");
        ui.article(ordinary,"双击开始，再双击停止","锁屏后快速短按两次音量下键。每次按住不超过 250 毫秒，两次按下间隔不超过 450 毫秒。正常调节音量仍然有效。");
        LinearLayout advanced=ui.group(page,"增强模式 · 完全熄屏");
        ui.article(advanced,"准备无线调试","需要 Android 11 及以上的兼容设备。连接家中等可信的 Wi-Fi。小米或红米可在「我的设备」的详细参数中连续点系统版本号，按提示开启开发者选项。");
        ui.article(advanced,"在手机上完成配对","进入「设置 → 增强模式」，开启并点「首次配对」。打开开发者选项中的「无线调试」，点「使用配对码配对设备」。保留弹窗，下拉并展开本应用的配对通知，回复六位码。不要向他人透露配对码。");
        ui.article(advanced,"区分两个端口","若通知没找到端口，按「配对端口 空格 六位码」回复。配对端口在系统配对弹窗里。配对后手动连接要用「无线调试」主页的连接端口。两个端口都只填冒号后的数字。");
        ui.article(advanced,"重启后恢复","首页显示「增强模式 · 已连接」后可关闭无线调试。重启或断开后，若未恢复，连接可信 Wi-Fi，打开无线调试，点「重新激活」。如已取消授权，请重新配对。");
        LinearLayout safety=ui.group(page,"反馈与保存");
        ui.article(safety,"如何确认正在录音","短震表示启动或保存成功。三次震动提示失败或麦克风输入静音。没有停止反馈时，请展开持续通知点「停止并保存」。建议保存后试听。");
        ui.article(safety,"导出与删除","录音保存在应用私有目录。点录音右侧的「…」导出或删除。卸载或清除数据会删除录音，重要文件请先导出。");
        ui.note(page,"只录制你有权录制的内容。系统快捷方式、来电、后台限制和麦克风隐私开关都可能影响录音。");
        ui.mount(page,ui.navigation("使用手册",a::navigateBack),null);
        return () -> { };
    }
    static MainActivity.Screen diagnostics(MainActivity a) {
        Ui ui = a.ui;
        LinearLayout page = ui.page();
        LinearLayout test=ui.group(page,"按键检测");
        ui.article(test,"检测息屏双击","开启后锁屏，双击开始，说几句话后再次双击停止。查看下方按键来源和屏幕状态，再回到首页试听。");
        ui.note(page,"检测持续 10 分钟。仅在本机追加锁屏或息屏时的按键时序和录音步骤，不包含音频。结束检测不会停止录音。");
        TextView log=ui.label("",13,ui.text,400);
        log.setTextIsSelectable(true);
        log.setLineSpacing(ui.dp(4),1);
        log.setTypeface(Typeface.MONOSPACE);
        Runnable refresh=() -> Ui.set(log,a.prefs().getString("log","暂无记录"));
        Button trace=ui.button("开始 10 分钟检测",true,() -> { });
        Runnable update=() -> {
            long seconds=(Status.traceLeft(a)+999)/1000;
            Ui.set(trace,seconds==0 ? "开始 10 分钟检测"
                    : String.format(Locale.ROOT,"结束检测  ·  剩余 %02d:%02d",seconds/60,seconds%60));
        };
        trace.setOnClickListener(v -> {
            boolean begin=Status.traceLeft(a)==0;
            if (begin && (!a.prefs().getBoolean("hotkey",false) || !VolumeKeyService.connected)) {
                Toast.makeText(a,"请先开启双击快捷键和系统无障碍服务",Toast.LENGTH_LONG).show();
                return;
            }
            Status.setTracing(a,begin);
            refresh.run();
            update.run();
        });
        ui.add(page,trace,16);
        LinearLayout buttons=ui.row();
        buttons.addView(ui.button("刷新诊断",false,refresh),ui.flex());
        ui.add(page,buttons,10);
        LinearLayout.LayoutParams gap=ui.flex();
        gap.leftMargin=ui.dp(10);
        Button clear=ui.button("清空诊断",false,() -> {
            a.prefs().edit().remove("log").remove("last").apply();
            refresh.run();
        });
        clear.setTextColor(ui.danger);
        buttons.addView(clear,gap);
        LinearLayout journal=ui.group(page,"最近记录 · 长按可复制");
        journal.setPadding(ui.dp(15),ui.dp(15),ui.dp(15),ui.dp(15));
        journal.addView(log);
        ui.note(page,"保留最近约 7000 字。若没有按键记录，请检查常显、增强连接和相机快捷键冲突。若已收到双击，请检查录音通知、麦克风权限和系统静音。");
        ui.mount(page,ui.navigation("诊断记录",a::navigateBack),null);
        return new MainActivity.Screen() {
            @Override public void resumed() { refresh.run(); update.run(); }
            @Override public void refresh() { update.run(); }
        };
    }
}
