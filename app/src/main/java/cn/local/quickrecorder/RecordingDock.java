package cn.local.quickrecorder;

import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;

import static android.view.ViewGroup.LayoutParams.*;
import static cn.local.quickrecorder.MainActivity.Page;

/** The activity draws the live meter only while it is in the foreground. */
final class RecordingDock {
    final LinearLayout root;
    private final Ui ui;
    private final MainActivity a;
    private final TextView timer, status;
    private final Wave wave;
    private final Button button;
    private final RecordMark mark;
    private final Runnable beforeRecording;
    private boolean wasRecording;
    private String previousNote = "";

    RecordingDock(MainActivity activity, Runnable beforeRecording) {
        a = activity;
        ui = a.ui;
        this.beforeRecording = beforeRecording;
        root = ui.column();
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable shape = ui.shape(ui.surface,24);
        if (!ui.compact) {
            int r=ui.dp(28);
            shape.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            root.setElevation(ui.dp(4));
        }
        root.setBackground(shape);
        root.setPadding(ui.dp(18),ui.dp(15),ui.dp(18),ui.dp(15));
        status = ui.centered("准备就绪",14,ui.muted,500);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(root,status,0);
        timer = ui.centered("00:00.0",48,ui.text,350);
        timer.setLetterSpacing(-.035f);
        timer.setMaxLines(1);
        int width = Math.min(620,a.getResources().getConfiguration().screenWidthDp);
        float usable = ui.dp(Math.max(160,width-(ui.compact?76:40)));
        float fit = usable / timer.getPaint().measureText("00:00:00.0");
        float requested = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,ui.compact ? 39 : 48,
                a.getResources().getDisplayMetrics());
        timer.setTextSize(TypedValue.COMPLEX_UNIT_PX,Math.min(requested,fit*timer.getTextSize()));
        ui.add(root,timer,2);
        wave = new Wave(ui);
        root.addView(wave,MATCH_PARENT,ui.dp(ui.compact ? 44 : 62));
        button = ui.button("开始录音",false,this::toggle);
        button.setTextColor(ui.text);
        button.setBackground(ui.feedback(Color.TRANSPARENT,24));
        button.setTextSize(15);
        button.setCompoundDrawablePadding(ui.dp(7));
        button.setPadding(ui.dp(14),ui.dp(6),ui.dp(14),ui.dp(1));
        mark = new RecordMark(ui);
        button.setCompoundDrawables(null,mark,null,null);
        root.addView(button,WRAP_CONTENT,WRAP_CONTENT);
        previousNote = a.prefs().getString("last","");
    }

    private void toggle() {
        beforeRecording.run();
        if (Status.recording) a.stopService(new Intent(a,RecorderService.class));
        else if (!Status.starting) {
            if (!a.hasMic()) {
                if (a.prefs().getBoolean("askedMic",false)
                        && !a.shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO)) {
                    a.openSettings(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                } else a.requestPermissions();
            } else if (!RecorderService.notificationsReady(a)) a.show(Page.SETTINGS);
            else RecorderService.requestStart(a);
        }
        refresh();
    }

    void refresh() {
        boolean live = Status.recording;
        if (live != wasRecording) {
            wasRecording = live;
            mark.update(live);
            wave.reset();
        }
        if (live) wave.sample(RecorderService.visiblePeak());
        Ui.set(timer,time(live ? Math.max(0,SystemClock.elapsedRealtime() - Status.startedAt) : 0));
        boolean mic = a.hasMic(), notices = RecorderService.notificationsReady(a);
        String next = live ? "停止并保存" : Status.starting ? "正在启动" :
                !mic ? "允许麦克风" : !notices ? "开启录音通知" : "开始录音";
        Ui.set(button,next);
        button.setEnabled(!Status.starting);
        button.setAlpha(Status.starting ? .5f : 1f);
        String label = Status.inputSilenced ? "系统已将麦克风静音" : live ? "正在录音"
                : Status.starting ? "正在准备录音" : !mic ? "录音需要麦克风权限"
                : !notices ? "请先允许录音通知" : "准备就绪";
        Ui.set(status,label);
        status.setTextColor(live ? ui.danger : ui.muted);
        String last = a.prefs().getString("last","");
        if (!last.equals(previousNote)) {
            if (!live && (last.contains("失败") || last.contains("未开始") || last.contains("拒绝"))) {
                Toast.makeText(a,"录音未完成，请在设置中查看诊断记录",Toast.LENGTH_LONG).show();
            }
            previousNote = last;
        }
    }
    static String time(long elapsed) {
        long seconds = elapsed/1000, tenth = (elapsed/100)%10;
        return seconds>=3600
                ? String.format(Locale.ROOT,"%d:%02d:%02d.%d",seconds/3600,seconds/60%60,seconds%60,tenth)
                : String.format(Locale.ROOT,"%02d:%02d.%d",seconds/60,seconds%60,tenth);
    }

    private static final class RecordMark extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean live;
        RecordMark(Ui ui) {
            int size = ui.dp(ui.compact? 62:74);
            setBounds(0,0,size,size);
            paint.setColor(ui.red);
        }
        void update(boolean recording) { live=recording; invalidateSelf(); }
        @Override public void draw(Canvas c) {
            float r = getBounds().width()/2f;
            int save=c.save();
            c.translate(getBounds().exactCenterX(),getBounds().exactCenterY());
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(r*.075f);
            c.drawCircle(0,0,r*.95f,paint);
            paint.setStyle(Paint.Style.FILL);
            if (live) {
                float s=r*.43f;
                c.drawRoundRect(-s,-s,s,s,r*.16f,r*.16f,paint);
            } else c.drawCircle(0,0,r*.81f,paint);
            c.restoreToCount(save);
        }
        @Override public void setAlpha(int value) { paint.setAlpha(value); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Only normalized peaks are retained and only for the lifetime of this view. */
    @android.annotation.SuppressLint("ViewConstructor") // Instantiated only from the native recording dock.
    static final class Wave extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] peaks = new float[120];
        private final Ui ui;
        private int cursor;
        Wave(Ui ui) {
            super(ui.a);
            this.ui = ui;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            p.setStrokeCap(Paint.Cap.ROUND);
        }
        void reset() { Arrays.fill(peaks,0); cursor=0; invalidate(); }
        void sample(int peak) {
            peaks[cursor]=(float)Math.sqrt(Math.min(32767, Math.max(0,peak))/32767f);
            cursor=(cursor+1)%peaks.length;
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas) {
            float midX = getWidth()/2f, midY = getHeight()/2f;
            int step = ui.dp(4.5f);
            int n = Math.min(peaks.length-1, (int)(midX / step)-1);
            p.setStrokeWidth(ui.dp(2.25f));
            for (int i=-n; i<=n; i++) {
                if (i==0) continue;
                float x = midX + i*step;
                float weight = Math.min(1f, (n + 1 - Math.abs(i)) / 8f);
                float height = 0;
                if (Status.recording) {
                    if (i < 0) height = peaks[(cursor+i+peaks.length)%peaks.length];
                    p.setColor(i<0 ? ui.red : ui.tertiary);
                } else {
                    // Static idle illustration, replaced by real peaks as soon as recording starts.
                    double f = Math.abs(i) / (double)Math.max(1,n);
                    double env = .61*Math.exp(-Math.pow((f-.17)*6.8,2))
                            + .38*Math.exp(-Math.pow((f-.46)*9,2)) + .19*Math.exp(-Math.pow((f-.7)*12,2));
                    height = (float)(env*(.64+.32*Math.cos(i*2.35)+.12*Math.sin(i*.85)));
                    p.setColor(ui.dark ? 0xff7c879a : 0xff9eacc0);
                }
                p.setAlpha((int)(weight*(Status.recording && i>0 ? 118 : 225)));
                float amp = Math.max(ui.dp(.55f),height*midY*.86f);
                canvas.drawLine(x,midY-amp,x,midY+amp,p);
            }
            p.setColor(ui.red);
            p.setStrokeWidth(Math.max(2,ui.dp(1.4f)));
            canvas.drawLine(midX,ui.dp(7),midX,getHeight()-ui.dp(7),p);
            canvas.drawCircle(midX,ui.dp(6),ui.dp(2.4f),p);
        }
    }
}
