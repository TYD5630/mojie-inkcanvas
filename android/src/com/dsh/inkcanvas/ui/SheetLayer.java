package com.dsh.inkcanvas.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 底部抽屉层：scrim + 圆角面板（上/下/居中三档），上滑进场 220ms，下滑 >40dp 关闭。
 */
public class SheetLayer extends FrameLayout {

    public static final int BOTTOM = 0, TOP = 1, CENTER = 2;

    /** 当前抽屉的标识（供 stateJson / 自动化确认），dismiss 时清空 */
    public String opened;
    private View scrim;
    private LinearLayout panel;
    private boolean open;
    private int anchor = BOTTOM;
    private int insetTop, insetBottom;

    public SheetLayer(Context c) {
        this(c, null);
    }

    public SheetLayer(Context c, AttributeSet a) {
        super(c, a);
        setVisibility(GONE);
    }

    public boolean isOpen() { return open; }

    public void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
    }

    /* ---------------- 显示 / 关闭 ---------------- */

    public void show(String title, View content) {
        show(title, content, BOTTOM);
    }

    public void show(String title, View content, int anchor) {
        final Context c = getContext();
        this.anchor = anchor;
        removeAllViews();

        scrim = new View(c);
        scrim.setBackgroundColor(Tokens.scrim());
        scrim.setAlpha(0f);
        addView(scrim, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        scrim.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { dismiss(); }
        });

        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Tokens.panelSolid());
        float r = Tokens.dp(c, Tokens.R_SHEET);
        if (anchor == BOTTOM) g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        else if (anchor == TOP) g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        else g.setCornerRadii(new float[]{r, r, r, r, r, r, r, r});
        g.setStroke(Math.max(1, Tokens.dpi(c, 0.6f)), Tokens.line());
        panel.setBackground(g);
        panel.setElevation(Tokens.dp(c, 12));
        panel.setPadding(0, 0, 0, Tokens.dpi(c, 10));

        View handle = new View(c);
        GradientDrawable hg = new GradientDrawable();
        hg.setColor(Tokens.track());
        hg.setCornerRadius(Tokens.dp(c, 2));
        handle.setBackground(hg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                Tokens.dpi(c, 36), Tokens.dpi(c, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = Tokens.dpi(c, 8);
        panel.addView(handle, hlp);

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 6), Tokens.dpi(c, 10), Tokens.dpi(c, 2));

        TextView tv = new TextView(c);
        tv.setText(title == null ? "" : title);
        tv.setTextSize(16f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(Tokens.text());
        tv.setSingleLine(true);
        head.addView(tv, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        IconButton close = new IconButton(c).icon(Icons.CLOSE).rounded();
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { dismiss(); }
        });
        head.addView(close, new LinearLayout.LayoutParams(Tokens.dpi(c, 38), Tokens.dpi(c, 38)));
        panel.addView(head, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        // 内容限高：最多 72% 屏高（顶部停靠 52%），超出在 ScrollView 内滚动
        int avail = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        int maxH = (int) (avail * (anchor == TOP ? 0.52f : 0.72f)) - Tokens.dpi(c, 56);
        int width = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        content.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int desired = content.getMeasuredHeight();

        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(false);
        sv.addView(content);
        panel.addView(sv, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, Math.min(Math.max(desired, Tokens.dpi(c, 80)), maxH)));

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        switch (anchor) {
            case TOP:
                plp.gravity = Gravity.TOP;
                plp.setMargins(0, insetTop + Tokens.dpi(c, 52), 0, 0);
                break;
            case CENTER:
                plp.gravity = Gravity.CENTER;
                plp.setMargins(Tokens.dpi(c, 12), 0, Tokens.dpi(c, 12), 0);
                break;
            default:
                plp.gravity = Gravity.BOTTOM;
                plp.setMargins(0, 0, 0, insetBottom);
                break;
        }
        addView(panel, plp);

        // 限高：最多 78% 屏高
        panel.setTag(Integer.valueOf(0));
        setVisibility(VISIBLE);
        open = true;

        panel.post(new Runnable() {
            public void run() {
                float h = panel.getHeight() + Tokens.dp(c, 40);
                float from = anchor == TOP ? -h : h;
                panel.setTranslationY(from);
                panel.animate().translationY(0f).setDuration(220)
                        .setInterpolator(new DecelerateInterpolator(1.6f)).start();
                scrim.animate().alpha(1f).setDuration(180).start();
            }
        });

        installDrag(handle);
    }

    public void dismiss() {
        if (!open) return;
        open = false;
        opened = null;
        final Context c = getContext();
        float to = anchor == TOP ? -(panel.getHeight() + Tokens.dp(c, 40))
                : (panel.getHeight() + Tokens.dp(c, 40));
        panel.animate().translationY(to).setDuration(180)
                .setInterpolator(new DecelerateInterpolator(1.4f)).start();
        scrim.animate().alpha(0f).setDuration(160).start();
        postDelayed(new Runnable() {
            public void run() {
                if (!open) {
                    removeAllViews();
                    setVisibility(GONE);
                    panel = null;
                    scrim = null;
                }
            }
        }, 190);
    }

    /* ---------------- 下滑关闭 ---------------- */

    private void installDrag(View handle) {
        if (handle == null) return;
        handle.setOnTouchListener(new OnTouchListener() {
            private float downY, downT;
            private boolean dragging;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        downT = panel.getTranslationY();
                        dragging = true;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (dragging) {
                            float dy = e.getRawY() - downY;
                            float t = downT + dy;
                            if (anchor == TOP) t = Math.min(0f, t);
                            else t = Math.max(0f, t);
                            panel.setTranslationY(t);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        dragging = false;
                        float moved = Math.abs(panel.getTranslationY() - downT);
                        if (moved > Tokens.dp(getContext(), 40)) dismiss();
                        else panel.animate().translationY(0f).setDuration(150)
                                .setInterpolator(new DecelerateInterpolator()).start();
                        return true;
                    default:
                        return false;
                }
            }
        });
    }
}
