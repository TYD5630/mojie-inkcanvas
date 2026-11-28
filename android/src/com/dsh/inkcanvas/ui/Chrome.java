package com.dsh.inkcanvas.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 界面外壳：顶部（菜单 / 状态胶囊 / 图层）+ 左侧工具轨 + 底部 dock。
 * 只负责展示与回调，所有业务都交给 MainActivity。
 */
public class Chrome extends FrameLayout {

    public interface Listener {
        void onMenu();
        void onLayers();
        void onTool(int tool);
        void onUndo();
        void onRedo();
        void onColor();
        void onBrush();
        void onExport();
        void onWidth(float w);
        void onStatusTap();
        void onStatusLong();
        void onRailToggle(boolean collapsed);
    }

    public static final String[] TOOL_NAME = {"画笔", "直线", "矩形", "椭圆", "文字", "橡皮", "移动"};
    private static final int[] TOOL_ICON = {
            Icons.PEN, Icons.LINE, Icons.RECT, Icons.OVAL, Icons.TEXT, Icons.ERASER, Icons.MOVE
    };

    private Listener cb;
    private final LinearLayout topBar, rail, dock;
    private IconButton menuBtn, layerBtn, collapseBtn, undoBtn, redoBtn, brushBtn, exportBtn;
    private final IconButton[] toolBtns = new IconButton[7];
    private View indicator;
    private TextView capsule;
    private ColorDot colorDot;
    private WidthPill widthPill;

    private int curTool = 0, curLayer = 0, curLayers = 3, curZoom = 100, recMode = 0;
    private int curColor = 0xFF1A1A1A;
    private float curWidth = 4f;
    private boolean layerVisible = true, railCollapsed = false;
    private int insetTop, insetBottom;

    public Chrome(Context c) {
        this(c, null);
    }

    public Chrome(Context c, AttributeSet a) {
        super(c, a);
        final Context ctx = c;
        setClipChildren(false);

        /* ---------------- 顶部 ---------------- */
        topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        menuBtn = new IconButton(ctx).icon(Icons.MENU).rounded();
        menuBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                android.util.Log.d("MoJie", "click menu");
                if (cb != null) cb.onMenu();
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(44), dp(44));
        topBar.addView(menuBtn, mlp);

        capsule = new TextView(ctx);
        capsule.setTextSize(12.5f);
        capsule.setTextColor(Tokens.text());
        capsule.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        capsule.setGravity(Gravity.CENTER);
        capsule.setSingleLine(true);
        capsule.setEllipsize(android.text.TextUtils.TruncateAt.END);
        capsule.setPadding(dp(12), 0, dp(12), 0);
        capsule.setBackground(panelBg(ctx, Tokens.R_CAP));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        clp.setMargins(dp(6), 0, dp(6), 0);
        topBar.addView(capsule, clp);
        capsule.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (cb != null) cb.onStatusTap(); }
        });
        capsule.setOnLongClickListener(new OnLongClickListener() {
            public boolean onLongClick(View v) {
                if (cb != null) cb.onStatusLong();
                return true;
            }
        });

        layerBtn = new IconButton(ctx).icon(Icons.LAYERS).rounded();
        layerBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (cb != null) cb.onLayers(); }
        });
        topBar.addView(layerBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, dp(48));
        tlp.gravity = Gravity.TOP;
        tlp.setMargins(dp(8), dp(6), dp(8), 0);
        addView(topBar, tlp);

        /* ---------------- 左侧工具轨 ---------------- */
        rail = new LinearLayout(ctx);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(6), dp(6), dp(6), dp(6));
        rail.setBackground(panelBg(ctx, 26));

        collapseBtn = new IconButton(ctx).icon(Icons.CHEV_UP).square(10);
        collapseBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                android.util.Log.d("MoJie", "click collapse collapsed=" + railCollapsed);
                setRailCollapsed(!railCollapsed, true);
            }
        });
        // 4.0.2：收起按钮回来了，但只认长按 —— 本机输入偶发漂移会误触单击把工具轨压成一个。
        collapseBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                android.widget.Toast.makeText(getContext(),
                        railCollapsed ? "长按展开工具栏" : "长按收起工具栏",
                        android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        collapseBtn.setOnLongClickListener(new OnLongClickListener() {
            public boolean onLongClick(View v) {
                setRailCollapsed(!railCollapsed, true);
                return true;
            }
        });
        rail.addView(collapseBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        for (int i = 0; i < 7; i++) {
            final int tool = i;
            IconButton b = new IconButton(ctx).icon(TOOL_ICON[i]).square(10);
            b.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    android.util.Log.d("MoJie", "click tool " + tool);
                    if (cb != null) cb.onTool(tool);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.topMargin = dp(4);
            rail.addView(b, lp);
            toolBtns[i] = b;
        }

        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(dp(56), LayoutParams.WRAP_CONTENT);
        rlp.gravity = Gravity.START | Gravity.BOTTOM;
        rlp.setMargins(dp(8), 0, 0, dp(90));
        addView(rail, rlp);

        rail.addOnLayoutChangeListener(new OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int orr, int ob) {
                if (t != ot || b != ob) positionIndicator(false);
            }
        });

        indicator = new View(ctx);
        GradientDrawable ig = new GradientDrawable();
        ig.setColor(Tokens.accent());
        ig.setCornerRadius(dp(2));
        indicator.setBackground(ig);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(3), dp(18));
        ilp.gravity = Gravity.START | Gravity.BOTTOM;
        ilp.setMargins(dp(5), 0, 0, 0);
        // 活动指示条不单独画：选中工具本身已是朱砂实心块，再挂一条会显得脏
        indicator.setVisibility(GONE);

        /* ---------------- 底部 dock ---------------- */
        dock = new LinearLayout(ctx);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(8), 0, dp(8), 0);
        dock.setBackground(panelBg(ctx, Tokens.R_DOCK));

        undoBtn = new IconButton(ctx).icon(Icons.UNDO).square(12);
        undoBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (cb != null) cb.onUndo(); }
        });
        dock.addView(undoBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        redoBtn = new IconButton(ctx).icon(Icons.REDO).square(12);
        redoBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (cb != null) cb.onRedo(); }
        });
        dock.addView(redoBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        View div = new View(ctx);
        GradientDrawable dg = new GradientDrawable();
        dg.setColor(Tokens.line());
        dg.setCornerRadius(dp(1));
        div.setBackground(dg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(1), dp(22));
        dlp.setMargins(dp(4), 0, dp(4), 0);
        dock.addView(div, dlp);

        colorDot = new ColorDot(ctx);
        colorDot.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (cb != null) cb.onColor(); }
        });
        dock.addView(colorDot, new LinearLayout.LayoutParams(dp(44), dp(44)));

        widthPill = new WidthPill(ctx);
        dock.addView(widthPill, new LinearLayout.LayoutParams(dp(62), dp(44)));

        brushBtn = new IconButton(ctx).icon(Icons.BRUSH).square(12);
        brushBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (cb != null) cb.onBrush(); }
        });
        dock.addView(brushBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        exportBtn = new IconButton(ctx).icon(Icons.EXPORT).square(12);
        exportBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (cb != null) cb.onExport(); }
        });
        dock.addView(exportBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, dp(64));
        klp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        klp.setMargins(0, 0, 0, dp(10));
        addView(dock, klp);

        sync();
    }

    /* ---------------- 对外 ---------------- */

    public void setListener(Listener l) { cb = l; }

    public void setInsets(int top, int bottom) {
        if (top == insetTop && bottom == insetBottom) return;
        insetTop = top;
        insetBottom = bottom;
        FrameLayout.LayoutParams t = (FrameLayout.LayoutParams) topBar.getLayoutParams();
        t.setMargins(dp(8), top + dp(6), dp(8), 0);
        topBar.setLayoutParams(t);
        FrameLayout.LayoutParams k = (FrameLayout.LayoutParams) dock.getLayoutParams();
        k.setMargins(0, 0, 0, bottom + dp(10));
        dock.setLayoutParams(k);
        FrameLayout.LayoutParams r = (FrameLayout.LayoutParams) rail.getLayoutParams();
        r.setMargins(dp(8), 0, 0, bottom + dp(90));
        rail.setLayoutParams(r);
    }

    public void setTool(int t) {
        curTool = Math.max(0, Math.min(6, t));
        for (int i = 0; i < 7; i++) toolBtns[i].setActive(i == curTool);
        if (railCollapsed) {
            collapseBtn.icon(TOOL_ICON[curTool]).setActive(true);
        }
        positionIndicator(true);
        sync();
    }

    public void setColor(int c) {
        curColor = c;
        colorDot.invalidate();
    }

    public void setWidth(float w) {
        curWidth = w;
        widthPill.invalidate();
        sync();
    }

    public void setLayer(int layer, int count, boolean visible) {
        curLayer = layer;
        curLayers = count;
        layerVisible = visible;
        sync();
    }

    public void setZoom(int percent) {
        if (percent != curZoom) { curZoom = percent; sync(); }
    }

    /** 0 无 · 1 录制 · 2 帧录 */
    public void setRec(int mode) {
        if (recMode == mode) return;
        recMode = mode;
        sync();
    }

    public void setExportEnabled(boolean on) {
        exportBtn.setEnabled(on);
        exportBtn.setAlpha(on ? 1f : 0.4f);
    }

    public void setUndoEnabled(boolean u) { undoBtn.setEnabled(u); undoBtn.setAlpha(u ? 1f : 0.35f); }

    public void setRedoEnabled(boolean r) { redoBtn.setEnabled(r); redoBtn.setAlpha(r ? 1f : 0.35f); }

    public boolean isRailCollapsed() { return railCollapsed; }

    public void setRailCollapsed(boolean collapsed, boolean notify) {
        if (railCollapsed == collapsed) return;
        railCollapsed = collapsed;
        for (int i = 0; i < 7; i++) toolBtns[i].setVisibility(collapsed ? GONE : VISIBLE);
        indicator.setVisibility(collapsed ? GONE : VISIBLE);
        if (collapsed) {
            collapseBtn.icon(TOOL_ICON[curTool]);
            collapseBtn.setActive(true);
            collapseBtn.setVisibility(VISIBLE);
            rail.setBackground(panelBg(getContext(), 26));
        } else {
            collapseBtn.icon(Icons.CHEV_UP);
            collapseBtn.setActive(false);
        }
        rail.post(new Runnable() {
            public void run() { positionIndicator(false); }
        });
        if (notify && cb != null) cb.onRailToggle(collapsed);
    }

    public void applyDark(boolean dark) {
        if (Tokens.dark == dark) return;
        Tokens.dark = dark;
        topBar.setBackground(panelBg(getContext(), Tokens.R_CAP));
        capsule.setBackground(panelBg(getContext(), Tokens.R_CAP));
        rail.setBackground(panelBg(getContext(), 26));
        dock.setBackground(panelBg(getContext(), Tokens.R_DOCK));
        ((GradientDrawable) indicator.getBackground()).setColor(Tokens.accent());
        capsule.setTextColor(Tokens.text());
        menuBtn.invalidate();
        layerBtn.invalidate();
        collapseBtn.invalidate();
        undoBtn.invalidate();
        redoBtn.invalidate();
        brushBtn.invalidate();
        exportBtn.invalidate();
        for (int i = 0; i < 7; i++) toolBtns[i].invalidate();
        colorDot.invalidate();
        widthPill.invalidate();
        sync();
    }

    /* ---------------- 内部 ---------------- */

    public void sync() {
        String s = TOOL_NAME[curTool] + " · " + Math.round(curWidth) + "px"
                + " · L" + (curLayer + 1) + (layerVisible ? "" : "隐")
                + " · " + curZoom + "%";
        SpannableStringBuilder sb = new SpannableStringBuilder(s);
        if (recMode > 0) {
            String tag = recMode == 1 ? " · ●REC" : " · ●FRAME";
            int start = sb.length();
            sb.append(tag);
            sb.setSpan(new ForegroundColorSpan(Tokens.accent()), start, sb.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        capsule.setText(sb);
        layerBtn.setActive(false);
        layerBtn.tint(layerVisible ? Tokens.text() : Tokens.accent());
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (changed) {
            post(new Runnable() {
                public void run() { positionIndicator(false); }
            });
        }
    }

    private void positionIndicator(boolean animated) {
        if (rail == null || indicator == null || railCollapsed) return;
        View target = toolBtns[Math.max(0, Math.min(6, curTool))];
        if (target == null || target.getParent() == null) return;
        float cy = rail.getTop() + target.getTop() + target.getHeight() / 2f;
        float y = cy - indicator.getHeight() / 2f;
        if (animated) {
            indicator.animate().y(y).setDuration(180).start();
        } else {
            indicator.setY(y);
        }
    }

    private int dp(float v) { return Tokens.dpi(getContext(), v); }

    private GradientDrawable panelBg(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Tokens.panel());
        g.setCornerRadius(Tokens.dp(c, radiusDp));
        g.setStroke(Math.max(1, Tokens.dpi(c, 0.6f)), Tokens.line());
        return g;
    }

    /* ---------------- 两个自绘控件 ---------------- */

    private class ColorDot extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        ColorDot(Context c) {
            super(c);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - dp(6);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(Tokens.line());
            c.drawCircle(cx, cy, r + dp(4), p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(curColor);
            c.drawCircle(cx, cy, r, p);
        }
    }

    private class WidthPill extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private boolean dragging;
        private float downX, startW;
        private int lastW;

        WidthPill(Context c) {
            super(c);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            rf.set(dp(2), h / 2f - dp(15), w - dp(2), h / 2f + dp(15));
            p.setStyle(Paint.Style.FILL);
            p.setColor(Tokens.subtle());
            c.drawRoundRect(rf, dp(15), dp(15), p);

            String t = String.valueOf(Math.round(curWidth));
            p.setColor(Tokens.text());
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextSize(dp(13));
            p.setTextAlign(Paint.Align.CENTER);
            p.setStyle(Paint.Style.FILL);
            float bx = w * 0.36f;
            c.drawText(t, bx, h / 2f - (p.ascent() + p.descent()) / 2f, p);

            float dr = Math.min(dp(7), Math.max(dp(1.6f), curWidth * 0.36f));
            p.setColor(curColor);
            c.drawCircle(w * 0.76f, h / 2f, dr, p);
            p.setTextAlign(Paint.Align.LEFT);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = false;
                    downX = e.getX();
                    startW = curWidth;
                    lastW = Math.round(curWidth);
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getX() - downX;
                    if (!dragging && Math.abs(dx) > dp(5)) dragging = true;
                    if (dragging) {
                        float v = startW + dx * 0.12f;
                        v = Math.max(2f, Math.min(40f, v));
                        int iv = Math.round(v);
                        if (iv != lastW) {
                            lastW = iv;
                            if (cb != null) cb.onWidth(iv);
                        }
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                    if (!dragging) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        float v = Math.round(curWidth) + 2f;
                        if (v > 40f) v = 2f;
                        if (cb != null) cb.onWidth(v);
                    }
                    break;
                default:
                    break;
            }
            return true;
        }
    }
}
