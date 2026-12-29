package cn.local.quickrecorder;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Original line icons on a 24-unit grid. All sizes are supplied in physical pixels. */
final class Symbol extends Drawable {
    enum Kind { GEAR, REFRESH, NEXT, BACK, PLAY, STOP, MORE, VOLUME, BOLT, WAVE,
        PERSON, MIC, BELL, HELP, BOOK, SHIELD, WIFI, CLOCK, SLIDERS, CHEVRONS }
    private final Kind kind;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int size;

    Symbol(Kind kind, int color, int size) {
        this.kind = kind;
        this.size = size;
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setBounds(0, 0, size, size);
    }
    @Override public void draw(Canvas c) {
        Rect r = getBounds();
        int save = c.save();
        c.translate(r.left, r.top);
        c.scale(r.width()/24f, r.height()/24f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.9f);
        path.rewind();
        switch (kind) {
            case GEAR -> {
                p.setStrokeWidth(1.75f);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    for (int k = 0; k < 4; k++) {
                        double angle = a + new float[]{-.27f,-.15f,.15f,.27f}[k];
                        float radius = k == 0 || k == 3 ? 8f : 10.3f;
                        float x = 12 + radius * (float)Math.cos(angle);
                        float y = 12 + radius * (float)Math.sin(angle);
                        if (i == 0 && k == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                }
                path.close(); c.drawPath(path,p); c.drawCircle(12,12,3.45f,p);
            }
            case REFRESH -> {
                c.drawArc(4,4,20,20,2,310,false,p);
                line(c, 13.5f,6.5f, 18,6.5f, 18,2);
            }
            case BACK -> { p.setStrokeWidth(2.6f); line(c, 15.5f,3, 6.5f,12, 15.5f,21); }
            case NEXT -> { p.setStrokeWidth(2.7f); line(c, 8.5f,4, 16.5f,12, 8.5f,20); }
            case PLAY -> {
                path.moveTo(6,4.5f);
                path.quadTo(6,2,8.3f,3.4f); path.lineTo(20,10.6f);
                path.quadTo(22.2f,12,20,13.4f); path.lineTo(8.3f,20.6f);
                path.quadTo(6,22,6,19.5f); path.close(); fill(c);
            }
            case STOP -> { p.setStyle(Paint.Style.FILL); c.drawRoundRect(4,4,20,20,3,3,p); }
            case MORE -> {
                p.setStyle(Paint.Style.FILL);
                for (int x : new int[]{5,12,19}) c.drawCircle(x,12,1.9f,p);
            }
            case VOLUME -> {
                path.moveTo(3,8.5f); path.lineTo(7,8.5f); path.lineTo(12,4);
                path.quadTo(13.5f,2.8f,13.5f,5); path.lineTo(13.5f,19);
                path.quadTo(13.5f,21.2f,12,20); path.lineTo(7,15.5f);
                path.lineTo(3,15.5f); path.quadTo(2,15.5f,2,14.5f); path.lineTo(2,9.5f);
                path.quadTo(2,8.5f,3,8.5f); fill(c);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.4f);
                c.drawLine(17,12,22,12,p);
            }
            case BOLT -> {
                path.moveTo(13.8f,1.8f); path.lineTo(4.5f,13.4f); path.lineTo(11,13.4f);
                path.lineTo(9.8f,22.2f); path.lineTo(19.5f,10.2f); path.lineTo(13,10.2f);
                path.close(); p.setStrokeWidth(1.6f); p.setStyle(Paint.Style.FILL_AND_STROKE); c.drawPath(path,p);
            }
            case WAVE -> {
                p.setStrokeWidth(2.45f);
                int[] bars = {3,6,10,5,2};
                for (int i=0; i<bars.length; i++) c.drawLine(3+4.5f*i,12-bars[i],3+4.5f*i,12+bars[i],p);
            }
            case PERSON -> {
                c.drawCircle(12,12,10,p);
                p.setStyle(Paint.Style.FILL); c.drawCircle(12,6.7f,1.8f,p);
                p.setStyle(Paint.Style.STROKE); c.drawLine(7.3f,10,16.7f,10,p);
                c.drawLine(12,10.3f,12,13,p); line(c,9.3f,17.8f,12,13,14.7f,17.8f);
            }
            case MIC -> {
                c.drawRoundRect(8.4f,2,15.6f,14.6f,4,4,p);
                c.drawArc(5,4,19,18,0,180,false,p);
                c.drawLine(12,18,12,22,p); c.drawLine(9,22,15,22,p);
            }
            case BELL -> {
                path.moveTo(5,10); path.cubicTo(5,1,19,1,19,10);
                path.lineTo(19,13); path.lineTo(21,17); path.lineTo(3,17); path.lineTo(5,13);
                path.close(); fill(c);
                c.drawCircle(12,3.5f,1.5f,p);c.drawArc(9.5f,16,14.5f,21,0,180,true,p);
            }
            case HELP -> {
                c.drawCircle(12,12,9.7f,p);
                path.moveTo(8.9f,9); path.cubicTo(9.4f,5,16,5.4f,15,9.5f);
                path.cubicTo(14.7f,11,12,11.3f,12,13.8f); c.drawPath(path,p);
                p.setStyle(Paint.Style.FILL); c.drawCircle(12,17.5f,1.2f,p);
            }
            case BOOK -> {
                path.moveTo(12,6);path.quadTo(7,3,2,4.6f);path.lineTo(2,19);
                path.quadTo(7,17.4f,12,20.3f);path.quadTo(17,17.4f,22,19);
                path.lineTo(22,4.6f);path.quadTo(17,3,12,6);path.lineTo(12,20.3f);c.drawPath(path,p);
            }
            case SHIELD -> {
                path.moveTo(12,2);path.lineTo(20,5);path.lineTo(20,11);
                path.quadTo(20,18,12,22);path.quadTo(4,18,4,11);path.lineTo(4,5);path.close();
                c.drawPath(path,p);line(c,8.7f,11.7f,11,14,15.6f,9.4f);
            }
            case WIFI -> {
                p.setStrokeWidth(2.5f);
                for (int n : new int[]{6,10,14}) c.drawArc(12-n,19-n,12+n,19+n,228,84,false,p);
                p.setStyle(Paint.Style.FILL);c.drawCircle(12,18.8f,1.9f,p);
            }
            case CLOCK -> {
                c.drawCircle(12,12,9.5f,p);
                line(c,12,6,12,12,16,14);
            }
            case SLIDERS -> {
                for (int i=0;i<3;i++) {
                    int x=i==1?15:9, y=5+i*7;
                    c.drawLine(3,y,x-2,y,p); c.drawCircle(x,y,2,p); c.drawLine(x+2,y,21,y,p);
                }
            }
            case CHEVRONS -> {
                line(c,8,5,3,12,8,19);line(c,16,5,21,12,16,19);
            }
        }
        c.restoreToCount(save);
    }
    private void line(Canvas c, float ax, float ay, float bx, float by, float cx, float cy) {
        path.rewind(); path.moveTo(ax,ay); path.lineTo(bx,by); path.lineTo(cx,cy); c.drawPath(path,p);
    }
    private void fill(Canvas c) { p.setStyle(Paint.Style.FILL); c.drawPath(path,p); }
    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int a) { p.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
