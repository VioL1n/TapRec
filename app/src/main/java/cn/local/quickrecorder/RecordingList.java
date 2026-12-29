package cn.local.quickrecorder;

import android.app.AlertDialog;
import android.content.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.time.*;
import java.time.format.*;
import java.util.*;
import static cn.local.quickrecorder.Symbol.Kind;

final class RecordingList {
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("uuuuMMdd_HHmmss_SSS",Locale.ROOT);
    private final MainActivity a;
    private final Ui ui;
    final TextView title;
    final LinearLayout container;
    private MediaPlayer player;
    private ImageButton currentButton;
    private File playing;

    RecordingList(MainActivity activity) {
        a = activity;
        ui = a.ui;
        title = ui.label("我的录音",21,ui.text,650);
        title.setAccessibilityHeading(true);
        container = ui.column();
    }
    void load() {
        container.removeAllViews();
        currentButton = null;
        File[] entries = Status.dir(a).listFiles(f -> f.isFile() && f.getName().endsWith(".m4a"));
        if (entries == null || entries.length == 0) {
            title.setText("我的录音");
            container.setBackground(null);
            container.setGravity(Gravity.CENTER);
            container.setPadding(0,ui.dp(38),0,ui.dp(36));
            container.addView(ui.icon(Kind.WAVE,ui.tertiary,56),ui.dp(56),ui.dp(56));
            ui.add(container,ui.centered("暂无录音",19,ui.text,600),13);
            ui.add(container,ui.centered("轻点红色按钮，录下第一段声音",14,ui.muted,400),7);
            return;
        }
        container.setGravity(Gravity.START);
        container.setPadding(0,0,0,0);
        container.setBackground(ui.shape(ui.surface,20));
        container.setClipToOutline(true);
        android.text.SpannableString heading = new android.text.SpannableString(
                String.format(Locale.CHINA,"我的录音  %d",entries.length));
        int n = heading.length();
        heading.setSpan(new android.text.style.ForegroundColorSpan(ui.muted),6,n,0);
        heading.setSpan(new android.text.style.RelativeSizeSpan(.78f),6,n,0);
        title.setText(heading);
        Arrays.sort(entries,Comparator.comparing(File::getName).reversed());
        LocalDate today = LocalDate.now();
        for (File file : entries) {
            if (container.getChildCount()!=0) ui.separator(container,70);
            addRow(file,displayName(file,today));
        }
    }
    private void addRow(File file,String name) {
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(12),ui.dp(12),ui.dp(5),ui.dp(12));
        ImageButton play = ui.iconButton(Kind.PLAY,"播放 "+name,20,ui.tint,ui.soft,() -> { });
        play.setOnClickListener(v -> play(file,play));
        play.setTag(name);
        if (file.equals(playing)) {
            currentButton = play;
            playbackIcon(play,true);
        }
        row.addView(play,ui.dp(46),ui.dp(46));
        LinearLayout words = ui.column();
        words.setPadding(ui.dp(12),0,ui.dp(3),0);
        words.addView(ui.label(name,16,ui.text,550));
        long size = file.length();
        String sizeLabel = size < 1048576 ? String.format(Locale.ROOT,"%d KB",Math.max(1,(size+512)/1024))
                : String.format(Locale.ROOT,"%.1f MB",size/1048576.0);
        ui.add(words,ui.label("M4A  ·  "+sizeLabel,13,ui.muted,400),4);
        row.addView(words,ui.flex());
        words.setOnClickListener(v -> play.performClick());
        ImageButton more = ui.iconButton(Kind.MORE,"更多操作 "+name,22,ui.tint,0,() -> { });
        more.setOnClickListener(v -> menu(file,name,v));
        row.addView(more,ui.dp(48),ui.dp(48));
        ui.add(container,row,0);
    }
    private String displayName(File f,LocalDate today) {
        String name=f.getName();
        try {
            LocalDateTime date = LocalDateTime.parse(name.substring(0,name.length()-4),FILE_DATE);
            String day = date.toLocalDate().equals(today) ? "今天" :
                    date.toLocalDate().equals(today.minusDays(1)) ? "昨天" :
                    date.format(DateTimeFormatter.ofPattern(date.getYear()==today.getYear()?"M月d日":"yyyy.MM.dd",Locale.CHINA));
            return day + "  " + date.format(DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT));
        } catch (DateTimeException e) { return name; }
    }

    private void playbackIcon(ImageButton b, boolean on) {
        b.setImageDrawable(new Symbol(on ? Kind.STOP : Kind.PLAY,ui.tint,ui.dp(20)));
        b.setContentDescription((on?"停止播放 ":"播放 ")+b.getTag());
    }
    private void play(File file, ImageButton button) {
        if (Status.recording || Status.starting) {
            Toast.makeText(a,"请先停止录音，再试听",Toast.LENGTH_SHORT).show();
            return;
        }
        boolean same = file.equals(playing);
        stopPlayback();
        if (same) return;
        try {
            player = new MediaPlayer();
            playing = file;
            currentButton = button;
            playbackIcon(button,true);
            player.setDataSource(file.getAbsolutePath());
            player.setOnPreparedListener(mp -> {
                if (player == mp && !Status.recording && !Status.starting) mp.start();
                else if (player == mp) stopPlayback();
            });
            player.setOnCompletionListener(mp -> { if (mp == player) stopPlayback(); });
            player.setOnErrorListener((mp,what,extra) -> {
                if (mp == player) { stopPlayback(); playbackError(); }
                return true;
            });
            player.prepareAsync();
        } catch (Exception e) { stopPlayback(); playbackError(); }
    }
    private void playbackError() {
        Status.note(a,"录音无法播放");
        Toast.makeText(a,"录音无法播放",Toast.LENGTH_SHORT).show();
    }
    void stopPlayback() {
        if (player != null) {
            MediaPlayer p=player;
            player=null;
            p.release();
        }
        if (currentButton!=null) playbackIcon(currentButton,false);
        currentButton=null;
        playing=null;
    }
    private void menu(File file, String name, View v) {
        PopupMenu menu = new PopupMenu(a,v);
        menu.getMenu().add("导出录音").setOnMenuItemClickListener(item -> {share(file); return true;});
        menu.getMenu().add("删除录音").setOnMenuItemClickListener(item -> {
            AlertDialog dialog = new AlertDialog.Builder(a).setTitle("删除这段录音？")
                    .setMessage(name+"\n删除后无法恢复。").setNegativeButton("取消",null)
                    .setPositiveButton("删除",(d,w) -> {
                        if (file.equals(playing)) stopPlayback();
                        if (!file.delete()) Toast.makeText(a,"删除失败",Toast.LENGTH_SHORT).show();
                        load();
                    }).show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ui.danger);
            return true;
        });
        menu.show();
    }
    private void share(File f) {
        Uri uri=Uri.parse("content://"+a.getPackageName()+".files/"+f.getName());
        Intent i=new Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM,uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("录音",uri));
        try { a.startActivity(Intent.createChooser(i,"导出录音")); }
        catch (ActivityNotFoundException e) { Toast.makeText(a,"没有可用的分享应用",Toast.LENGTH_LONG).show(); }
    }
}
