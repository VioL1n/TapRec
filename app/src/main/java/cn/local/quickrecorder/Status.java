package cn.local.quickrecorder;
import android.content.*;
import android.os.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class Status {
    private static final long TRACE_MS = 10 * 60_000L;
    static volatile boolean recording, starting, inputSilenced;
    static volatile long startedAt;
    static volatile String activeName = "";
    static File dir(Context c) { File d = new File(c.getFilesDir(), "recordings"); if (!d.exists() && !d.mkdirs()) throw new IllegalStateException("无法创建本地录音目录"); return d; }
    // Persist the deadline so a process restart during a locked-screen test is observable.
    static long traceLeft(Context c) {
        long left = c.getSharedPreferences("state", 0).getLong("traceUntil", 0) - System.currentTimeMillis();
        return left > 0 && left <= TRACE_MS ? left : 0;
    }
    static void setTracing(Context c, boolean enabled) {
        SharedPreferences.Editor edit = c.getSharedPreferences("state", 0).edit();
        if (enabled) edit.putLong("traceUntil", System.currentTimeMillis() + TRACE_MS);
        else edit.remove("traceUntil");
        edit.apply();
        append(c, enabled ? "开始检测 10 分钟 · Android " + Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT
                          : "已结束快捷键检测", false);
    }
    static void trace(Context c, String text) {
        if (traceLeft(c) > 0) append(c, text, false);
    }
    static void note(Context c, String text) { append(c, text, true); }
    private static void append(Context c, String text, boolean showOnHome) {
        String stamp = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
        android.content.SharedPreferences p = c.getSharedPreferences("state", 0);
        String history = stamp + " " + text + "\n" + p.getString("log", "");
        SharedPreferences.Editor edit = p.edit().putString("log", history.substring(0, Math.min(7000, history.length())));
        if (showOnHome) edit.putString("last", text);
        edit.apply();
    }
    static void buzz(Context c, boolean ok) {
        try {
            Vibrator v = (Vibrator)c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(ok ? new long[]{0,60} : new long[]{0,80,80,80,80,80}, -1));
        } catch (RuntimeException e) {
            trace(c, "振动不可用：" + e.getClass().getSimpleName());
        }
    }
    static void error(Context c, String prefix, Exception e) {
        note(c, prefix + "：" + e.getClass().getSimpleName() + " " + String.valueOf(e.getMessage()));
        buzz(c, false);
    }
}
