package cn.local.quickrecorder;

import android.app.Activity;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;
import static cn.local.quickrecorder.Symbol.Kind;

/** Native controls, inset groups and a shared light/dark palette. */
final class Ui {
    static final int BLUE = 0xff087ffc, INDIGO = 0xff6256df, CORAL = 0xffff453a,
            GREEN = 0xff22ab65, PURPLE = 0xff9854df, ORANGE = 0xffff9021, GRAY = 0xff828895;
    final Activity a;
    final boolean dark, compact;
    final int background, surface, text, muted, tint, soft, line, tertiary, red, danger, positive;
    private final float density;

    Ui(Activity activity) {
        a = activity;
        Configuration config = a.getResources().getConfiguration();
        density = a.getResources().getDisplayMetrics().density;
        dark = (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        compact = config.screenHeightDp < 620 || config.fontScale > 1.35f;
        background = dark ? 0xff000000 : 0xfff2f2f7;
        surface = dark ? 0xff1c1c1e : 0xffffffff;
        text = dark ? 0xfff7f7fa : 0xff151519;
        muted = dark ? 0xffadadb8 : 0xff62626e;
        tint = dark ? 0xff64afff : 0xff0064d2;
        soft = dark ? 0xff192e47 : 0xffeaf3ff;
        tertiary = dark ? 0xff767681 : 0xffacacb6;
        line = dark ? 0xff38383e : 0xffdedee5;
        red = dark ? 0xffff5047 : 0xffff3b30;
        danger = dark ? 0xffff8880 : 0xffc22622;
        positive = dark ? 0xff69db94 : 0xff137646;
        Window w = a.getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = w.getDecorView().getWindowInsetsController();
            int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (controller != null) controller.setSystemBarsAppearance(dark ? 0 : flags, flags);
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | (dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }
    }
    int dp(float v) { return Math.round(density * v); }
    LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    LinearLayout row() {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBaselineAligned(false);
        return l;
    }
    LinearLayout.LayoutParams flex() { return new LinearLayout.LayoutParams(0,WRAP_CONTENT,1); }
    void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        p.topMargin=dp(top);
        parent.addView(child,p);
    }
    TextView label(String value, float sp, int color, int weight) {
        TextView v = new TextView(a);
        v.setText(value);
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTypeface(Typeface.create(Typeface.DEFAULT,weight,false));
        v.setIncludeFontPadding(false);
        v.setLineSpacing(dp(2),1f);
        v.setFontFeatureSettings("tnum");
        return v;
    }
    TextView centered(String value, float sp, int color, int weight) {
        TextView v = label(value, sp, color, weight);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    static void set(TextView v, String value) {
        if (!value.contentEquals(v.getText())) v.setText(value);
    }
    GradientDrawable shape(int fill, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(radius));
        return bg;
    }
    RippleDrawable feedback(int fill, int radius) {
        int press = dark ? 0x33ffffff : 0x15000000;
        return new RippleDrawable(ColorStateList.valueOf(press),shape(fill,radius),shape(Color.WHITE,radius));
    }
    void action(View target, Runnable click) {
        target.setFocusable(true);
        target.setOnClickListener(v -> click.run());
        target.setBackground(feedback(Color.TRANSPARENT,0));
    }
    ImageView icon(Kind kind, int color, int size) {
        ImageView v = new ImageView(a);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setImageDrawable(new Symbol(kind,color,dp(size)));
        return v;
    }
    ImageView tile(Kind kind, int fill, int size) {
        ImageView tile = icon(kind,Color.WHITE,Math.round(size*.70f));
        tile.setBackground(shape(fill,Math.round(size*.265f)));
        tile.setScaleType(ImageView.ScaleType.CENTER);
        return tile;
    }
    ImageButton iconButton(Kind kind, String name, int iconSize, int color, int fill, Runnable click) {
        ImageButton b = new ImageButton(a);
        b.setContentDescription(name);
        b.setImageDrawable(new Symbol(kind,color,dp(iconSize)));
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setBackground(feedback(fill,32));
        b.setPadding(0,0,0,0);
        b.setMinimumWidth(dp(48));
        b.setMinimumHeight(dp(48));
        b.setOnClickListener(v -> click.run());
        return b;
    }
    Button button(String title, boolean primary, Runnable click) {
        Button b = new Button(a);
        b.setAllCaps(false);
        b.setText(title);
        b.setTextSize(16);
        b.setMinHeight(dp(50));
        b.setMinimumHeight(dp(50));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setTextColor(primary ? (dark ? 0xff091827 : Color.WHITE) : tint);
        b.setStateListAnimator(null);
        b.setTypeface(Typeface.create(Typeface.DEFAULT,primary ? 600 : 500,false));
        b.setPadding(dp(12),dp(10),dp(12),dp(10));
        b.setBackground(feedback(primary ? tint : surface,15));
        b.setOnClickListener(v -> click.run());
        return b;
    }
    LinearLayout group(LinearLayout parent, String title) {
        if (!title.isEmpty()) {
            TextView heading = label(title,13,muted,500);
            heading.setPadding(dp(14),0,dp(14),0);
            heading.setAccessibilityHeading(true);
            add(parent,heading,22);
        }
        LinearLayout group = column();
        group.setBackground(shape(surface,19));
        group.setClipToOutline(true);
        add(parent,group,title.isEmpty() ? 15 : 8);
        return group;
    }
    TextView note(LinearLayout parent, String value) {
        TextView v = label(value,13,muted,400);
        v.setPadding(dp(14),0,dp(12),0);
        v.setLineSpacing(dp(3),1f);
        add(parent,v,8);
        return v;
    }
    void separator(LinearLayout parent, int start) {
        View v = new View(a);
        v.setBackgroundColor(line);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH_PARENT,Math.max(1,dp(.5f)));
        p.leftMargin=dp(start);
        parent.addView(v,p);
    }
    private LinearLayout setting(LinearLayout box, Kind symbol, int color, String title) {
        if (box.getChildCount() > 0) separator(box,58);
        LinearLayout l = row();
        l.setMinimumHeight(dp(56));
        l.setPadding(dp(14), dp(9), dp(13), dp(9));
        l.addView(tile(symbol,color,31),dp(31),dp(31));
        TextView name = label(title,16,text,450);
        name.setPadding(dp(13),dp(3),dp(5),dp(3));
        l.addView(name,flex());
        add(box,l,0);
        return l;
    }
    TextView link(LinearLayout box, Kind symbol, int color, String title, Runnable click) {
        LinearLayout l = setting(box,symbol,color,title);
        action(l,click);
        l.setTag(title);
        TextView value = label("",14,muted,400);
        value.setPadding(0,0,dp(5),0);
        value.setMaxWidth(dp(105));
        l.addView(value);
        l.addView(icon(Kind.NEXT,tertiary,16),dp(17),dp(22));
        return value;
    }
    Switch toggle(LinearLayout box, Kind symbol, int color, String title) {
        LinearLayout row = setting(box,symbol,color,title);
        Switch toggle = new RoundedSwitch(a);
        toggle.setContentDescription(title);
        toggle.setShowText(false);
        toggle.setSplitTrack(false);
        toggle.setSwitchMinWidth(dp(51));
        toggle.setThumbTextPadding(0);
        toggle.setPadding(0,0,0,0);
        toggle.setBackground(null);
        toggle.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(toggle,dp(54),dp(38));
        row.setOnClickListener(v -> { if (toggle.isEnabled()) toggle.performClick(); });
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return toggle;
    }
    // Keep framework click, drag and TalkBack switch semantics. OEM thumb styles vary in size.
    private static final class RoundedSwitch extends Switch {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        RoundedSwitch(android.content.Context context) { super(context); }
        @Override protected void onDraw(Canvas canvas) {
            float d = getResources().getDisplayMetrics().density;
            float x = getWidth()*.5f, y = getHeight()*.5f;
            boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            paint.setColor(isChecked() ? 0xff34c759 : dark ? 0xff49494e : 0xffdedee4);
            canvas.drawRoundRect(x-25.5f*d,y-15.5f*d,x+25.5f*d,y+15.5f*d,16*d,16*d,paint);
            float cx = x+(isChecked() ? 10 : -10)*d;
            paint.setColor(0x20000000);
            canvas.drawCircle(cx,y+.7f*d,13.7f*d,paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx,y,13.35f*d,paint);
        }
    }
    void article(LinearLayout group, String title, String body) {
        if (group.getChildCount()!=0) separator(group,17);
        LinearLayout block = column();
        block.setPadding(dp(17),dp(16),dp(17),dp(16));
        TextView heading = label(title,16,text,600);
        heading.setAccessibilityHeading(true);
        block.addView(heading);
        TextView paragraph = label(body,15,muted,400);
        paragraph.setLineSpacing(dp(4),1f);
        add(block,paragraph,7);
        add(group,block,0);
    }
    View navigation(String title, Runnable back) {
        FrameLayout bar = new FrameLayout(a);
        TextView heading = centered(title,18,text,600);
        heading.setAccessibilityHeading(true);
        heading.setPadding(dp(80),dp(12),dp(80),dp(12));
        bar.addView(heading,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,Gravity.CENTER));
        Button b = button("返回",false,back);
        b.setCompoundDrawables(new Symbol(Kind.BACK,tint,dp(22)),null,null,null);
        b.setBackground(feedback(Color.TRANSPARENT,18));
        b.setPadding(dp(13),0,dp(8),0);
        bar.addView(b,new FrameLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT,Gravity.START | Gravity.CENTER_VERTICAL));
        return bar;
    }
    LinearLayout page() {
        LinearLayout p = column();
        p.setPadding(dp(18),0,dp(18),dp(30));
        return p;
    }
    /** Only the list scrolls on portrait phones. On short screens the dock joins the page. */
    void mount(LinearLayout content, View navigation, View dock) {
        FrameLayout insets = new FrameLayout(a);
        insets.setBackgroundColor(background);
        LinearLayout stack = column();
        int max = a.getResources().getConfiguration().screenWidthDp > 660 ? dp(620) : MATCH_PARENT;
        insets.addView(stack,new FrameLayout.LayoutParams(max,MATCH_PARENT,Gravity.CENTER_HORIZONTAL));
        if (navigation!=null) add(stack,navigation,0);
        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        scroll.addView(content,new ScrollView.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        stack.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        if (dock!=null) add(stack,dock,0);
        insets.setOnApplyWindowInsetsListener((v, w) -> {
            Insets safe = Build.VERSION.SDK_INT >= 30
                    ? w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())
                    : w.getSystemWindowInsets();
            v.setPadding(safe.left, safe.top, safe.right, dock==null ? safe.bottom : 0);
            if (dock!=null) dock.setPadding(dp(18),dp(15),dp(18),dp(15)+safe.bottom);
            return w;
        });
        a.setContentView(insets);
        insets.requestApplyInsets();
    }
}
