package com.dsh.inkcanvas.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * 44dp 图标按钮：圆角底 + 图标，按下 90ms 缩放到 0.92，抬起回弹，带键盘级触感。
 * 未 setClickable(false) 前会消费触摸；磁贴内层请 setClickable(false)。
 */
public class IconButton extends View {

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int kind = Icons.MORE;
    private boolean active;
    private int tint = -2;          // -2 = 自动
    private int activeTint = -2;
    private float corner;
    private float iconRatio = 0.56f;
    private boolean down;
    private long downAt;

    public IconButton(Context c) {
        this(c, null);
    }

    public IconButton(Context c, AttributeSet a) {
        super(c, a);
        corner = Tokens.dp(c, Tokens.R_BTN);
        setClickable(true);
        setFocusable(true);
    }

    public IconButton icon(int k) { kind = k; invalidate(); return this; }

    public IconButton square(float dp) { corner = Tokens.dp(getContext(), dp); invalidate(); return this; }

    public IconButton rounded() { corner = 999f; invalidate(); return this; }

    public IconButton ratio(float r) { iconRatio = r; invalidate(); return this; }

    public IconButton tint(int c) { tint = c; invalidate(); return this; }

    public IconButton activeTint(int c) { activeTint = c; invalidate(); return this; }

    public void setActive(boolean a) {
        if (active != a) { active = a; invalidate(); }
    }

    public boolean isActive() { return active; }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float r = Math.min(corner, Math.min(w, h) / 2f);
        int fill = active ? Tokens.accent() : (down ? Tokens.press() : 0);
        if (fill != 0) {
            bg.setStyle(Paint.Style.FILL);
            bg.setColor(fill);
            c.drawRoundRect(0, 0, w, h, r, r, bg);
        }
        int col;
        if (!isEnabled()) col = Tokens.text2();
        else if (active) col = activeTint == -2 ? Tokens.onAccent() : activeTint;
        else col = tint == -2 ? Tokens.text() : tint;
        float s = Math.min(w, h) * iconRatio;
        Icons.draw(c, kind, (w - s) / 2f, (h - s) / 2f, s, col, 2f, isEnabled() ? 255 : 96);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isClickable()) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downAt = System.currentTimeMillis();
                down = true;
                invalidate();
                animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                return true;
            case MotionEvent.ACTION_MOVE: {
                boolean in = e.getX() >= -20 && e.getX() <= getWidth() + 20
                        && e.getY() >= -20 && e.getY() <= getHeight() + 20;
                if (in != down) { down = in; invalidate(); }
                return true;
            }
            case MotionEvent.ACTION_UP:
                down = false;
                invalidate();
                animate().scaleX(1f).scaleY(1f).setDuration(130).start();
                if (e.getX() >= -20 && e.getX() <= getWidth() + 20) {
                    if (System.currentTimeMillis() - downAt >= 520 && performLongClick()) return true;
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                down = false;
                invalidate();
                animate().scaleX(1f).scaleY(1f).setDuration(130).start();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
