package cn.local.quickrecorder;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public final class RecorderService extends Service {
    static final String CHANNEL = "recording";
    private MediaRecorder recorder;
    // UI and recorder lifecycle both run on the main thread. The meter never opens a second input.
    private static java.util.function.IntSupplier meter;
    static int visiblePeak() {
        if (meter == null || !Status.recording || Status.inputSilenced) return 0;
        try { return meter.getAsInt(); } catch (RuntimeException unavailable) { return 0; }
    }
    private File pending;
    private boolean recorderFailed;
    private boolean watchingInput;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable initialCheck = this::checkInput;
    private final AudioManager.AudioRecordingCallback inputChanges = new AudioManager.AudioRecordingCallback() {
        @Override public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs) { checkInput(); }
    };

    static boolean notificationsReady(Context c) {
        NotificationManager n = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = n.getNotificationChannel(CHANNEL);
        if (channel == null) {
            n.createNotificationChannel(new NotificationChannel(CHANNEL, "正在录音（请保持开启）", NotificationManager.IMPORTANCE_LOW));
            channel = n.getNotificationChannel(CHANNEL);
        }
        return (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                && n.areNotificationsEnabled() && channel != null && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }
    static void requestStart(Context c) {
        if (Status.recording || Status.starting) return;
        if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED || !notificationsReady(c)) {
            Status.note(c, "未开始：请先允许麦克风和录音通知"); Status.buzz(c,false); return;
        }
        Status.starting = true;
        try {
            if (c.startForegroundService(new Intent(c,RecorderService.class)) == null) {
                Status.starting = false;
                Status.note(c, "录音服务未启动：系统未找到或未启动服务");
                Status.buzz(c, false);
                return;
            }
            Status.trace(c,"已请求启动录音服务");
        }
        catch (Exception e) { Status.starting = false; Status.error(c,"录音启动被系统拒绝",e); }
    }
    private Notification notification(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this,RecorderService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = new Notification.Builder(this,CHANNEL).setSmallIcon(cn.local.quickrecorder.R.drawable.ic_mic)
            .setContentTitle(getApplicationInfo().loadLabel(getPackageManager())).setContentText(text).setContentIntent(open)
            .setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(new Notification.Action.Builder(null,"停止并保存",stop).build());
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (intent != null && "STOP".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (Status.recording) return START_NOT_STICKY;
        String stage = "录音通知检查";
        try {
            if (!notificationsReady(this)) throw new SecurityException("录音通知未开启");
            stage = "麦克风前台服务启动";
            Notification preparing = notification("正在准备录音…");
            if (Build.VERSION.SDK_INT >= 30) startForeground(10, preparing, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(10, preparing);
            Status.trace(this,"麦克风前台服务已启动");
            stage = "录音文件创建";
            pending = new File(Status.dir(this),new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date()) + ".pending");
            stage = "录音器配置";
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(44100); recorder.setAudioEncodingBitRate(128000);
            recorder.setOutputFile(pending.getAbsolutePath());
            recorder.setOnErrorListener((r,what,extra) -> {
                recorderFailed = true; Status.note(this,"录音器错误：" + what + "/" + extra); Status.buzz(this,false); stopSelf();
            });
            stage = "录音器准备";
            recorder.prepare();
            try {
                recorder.registerAudioRecordingCallback(getMainExecutor(), inputChanges);
                watchingInput = true;
            } catch (RuntimeException e) {
                Status.trace(this, "无法监听麦克风状态：" + e.getClass().getSimpleName());
            }
            stage = "录音器启动";
            recorder.start();
            meter = recorder::getMaxAmplitude;
            Status.recording = true; Status.starting = false; Status.startedAt = SystemClock.elapsedRealtime(); Status.activeName = pending.getName();
            stage = "录音通知更新";
            getSystemService(NotificationManager.class).notify(10,notification("正在录音 · 点击停止并保存"));
            Status.note(this,"录音已启动；是否有声音请保存后试听"); Status.buzz(this,true);
            main.postDelayed(initialCheck, 750);
        } catch (Exception e) {
            Status.error(this,stage + "失败，请解锁后在首页重试",e);
            cleanup(false); stopSelf();
        }
        return START_NOT_STICKY;
    }
    // Check this recorder only. A missing configuration or quiet room does not prove muting.
    private void checkInput() {
        if (recorder == null || !Status.recording) return;
        try {
            AudioRecordingConfiguration config = recorder.getActiveRecordingConfiguration();
            if (config == null) {
                Status.trace(this, "系统暂未返回录音输入状态");
                return;
            }
            boolean silenced = config.isClientSilenced();
            if (Status.inputSilenced == silenced) {
                if (!silenced) Status.trace(this, "系统未报告输入静音，仍需试听");
                return;
            }
            Status.inputSilenced = silenced;
            String text = silenced ? "录音中 · 系统已将输入静音，请检查麦克风" : "录音中 · 系统已解除输入静音";
            Status.note(this, text);
            if (silenced) Status.buzz(this, false);
            getSystemService(NotificationManager.class).notify(10, notification(text));
        } catch (RuntimeException e) {
            Status.trace(this, "无法检查录音输入：" + e.getClass().getSimpleName());
        }
    }
    private void cleanup(boolean save) {
        meter = null;
        main.removeCallbacks(initialCheck);
        boolean valid = false;
        if (recorder != null) {
            if (watchingInput) {
                try { recorder.unregisterAudioRecordingCallback(inputChanges); }
                catch (RuntimeException e) { Status.trace(this, "麦克风监听已不可用"); }
                watchingInput = false;
            }
            try { if (Status.recording && save) { recorder.stop(); valid = true; } }
            catch (RuntimeException e) { Status.error(this,"停止失败，录音过短或音频不可用，未保存",e); }
            finally { try { recorder.release(); } catch (RuntimeException e) { Status.error(this,"释放录音器失败",e); } recorder = null; }
        }
        if (pending != null) {
            if (valid) {
                File saved = new File(pending.getParentFile(),pending.getName().replace(".pending",".m4a"));
                if (pending.length()>0 && pending.renameTo(saved)) { Status.note(this,"已保存：" + saved.getName()); Status.buzz(this,true); }
                else { Status.note(this,"保存失败，请检查存储空间"); Status.buzz(this,false); pending.delete(); }
            } else pending.delete();
            pending = null;
        }
        Status.recording = false; Status.starting = false; Status.inputSilenced = false; Status.activeName = "";
        stopForeground(STOP_FOREGROUND_REMOVE);
    }
    @Override public void onDestroy() { cleanup(!recorderFailed); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
