package cn.local.quickrecorder;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.os.Bundle;

/** Private notification actions. No broadcast can start a recording or enable the feature. */
public final class PairingReceiver extends BroadcastReceiver {
    private static final String REPLY = "pair";
    private static final String STOP = "cn.local.quickrecorder.STOP_ENHANCEMENT";
    private static final String SETUP = "wireless_setup";
    private static final String LISTENER = "volume_listener";
    private static final int ID = 21;

    @Override public void onReceive(Context context, Intent intent) {
        WirelessActivation current = WirelessActivation.current;
        if (current == null || intent == null) return;
        if (STOP.equals(intent.getAction())) {
            context.getSharedPreferences("state", 0).edit().remove("enhanced").apply();
            return;
        }
        Bundle values = RemoteInput.getResultsFromIntent(intent);
        if (values != null) current.reply(intent.getAction(), values.getCharSequence(REPLY));
    }

    static void clear(Context c) { c.getSystemService(NotificationManager.class).cancel(ID); }

    private static Notification.Builder base(Context c, String channel, String title, String text) {
        boolean setup = SETUP.equals(channel);
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(channel,
                setup ? "本机配对与连接" : "完全熄屏按键监听",
                setup ? NotificationManager.IMPORTANCE_DEFAULT : NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return new Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(c.getString(R.string.app_name) + " · " + title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_SECRET)
                .setContentIntent(PendingIntent.getActivity(c, ID, open, PendingIntent.FLAG_IMMUTABLE));
    }

    static boolean prompt(Context c, String action, int port) {
        try {
            String body = port == 0 ? "在无线调试中选择「使用配对码配对设备」。保持弹窗打开，再展开此通知。也可回复配对端口、空格和六位码。"
                    : "已找到本机配对端口 " + port + "。保持系统弹窗打开，在下方回复六位配对码。";
            Notification.Builder notice = base(c, SETUP, "本机配对", body);
            NotificationManager manager = c.getSystemService(NotificationManager.class);
            if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(SETUP).getImportance() == 0)
                return false;
            int flags = PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_ONE_SHOT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pending = PendingIntent.getBroadcast(c, ID,
                    new Intent(c, PairingReceiver.class).setAction(action), flags);
            Notification.Action.Builder reply = new Notification.Action.Builder(null, "输入配对码", pending)
                    .addRemoteInput(new RemoteInput.Builder(REPLY).setLabel("六位配对码").build())
                    .setAllowGeneratedReplies(false);
            if (Build.VERSION.SDK_INT >= 31) reply.setAuthenticationRequired(true);
            manager.notify(ID, notice.setTimeoutAfter(120_000).setOngoing(true)
                    .addAction(reply.build()).build());
            return true;
        } catch (RuntimeException unavailable) { return false; }
    }

    static void result(Context c, String text) {
        try {
            c.getSystemService(NotificationManager.class).notify(ID,
                    base(c, SETUP, "本机激活", text).setAutoCancel(true)
                            .setTimeoutAfter(60_000).build());
        } catch (RuntimeException ignored) { }
    }

    static void connected(Context c) {
        try {
            PendingIntent stop = PendingIntent.getBroadcast(c, 22,
                    new Intent(c, PairingReceiver.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
            clear(c);
            c.getSystemService(NotificationManager.class).notify(ID,
                    base(c, LISTENER, "完全熄屏增强已连接", "锁屏时双击音量下键开始或停止录音。可关闭无线调试。")
                            .setOngoing(true).addAction(new Notification.Action.Builder(null, "停用增强", stop).build()).build());
        } catch (RuntimeException ignored) { }
    }
}
