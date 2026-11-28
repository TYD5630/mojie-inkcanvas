package com.dsh.inkcanvas.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** 胶囊开关：关=细描边轨道，开=朱砂轨道 + 平滑滑动的白钮。 */
public class ToggleView extends View {

    public interface OnToggle {
        void onToggle(boolean on);
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private boolean on;
    private float frac;          // 0..1 动画进度
    private OnToggle cb;
    private ValueAnimator anim;

    public ToggleView(Context c) {
        super(c);
        setClickable(true);
    }

    public ToggleView on(boolean v) {
        on = v;
        frac = v ? 1f : 0f;
        invalidate();
        return this;
    }

    public boolean isOn() { return on; }

    public ToggleView onToggle(OnToggle o) { cb = o; return this; }

    public void toggle() {
        on = !on;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(frac, on ? 1f : 0f).setDuration(160);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                frac = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.start();
        if (cb != null) cb.onToggle(on);
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent e) {
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
            performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            toggle();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float r = h / 2f;
        rf.set(0, 0, w, h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Tokens.accent());
        p.setAlpha((int) (255 * frac));
        c.drawRoundRect(rf, r, r, p);

        p.setAlpha(255);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Tokens.dp(getContext(), 1.2f));
        p.setColor(Tokens.track());
        c.drawRoundRect(rf, r, r, p);

        float kr = h / 2f - Tokens.dp(getContext(), 3);
        float cx = kr + Tokens.dp(getContext(), 3) + (w - 2 * (kr + Tokens.dp(getContext(), 3))) * frac;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx, h / 2f, kr, p);
    }
}
