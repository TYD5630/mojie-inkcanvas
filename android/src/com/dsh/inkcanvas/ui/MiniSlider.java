package com.dsh.inkcanvas.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** 自绘细滑杆：4dp 轨道 + 18dp 圆钮 + 朱砂填充，连续或按步取整。 */
public class MiniSlider extends View {

    public interface OnValue {
        void onValue(float v);
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private float min, max, value;
    private int step;            // 0 = 连续
    private OnValue cb;
    private float pad;

    public MiniSlider(Context c) {
        super(c);
        pad = Tokens.dp(c, 10);
        setClickable(true);
    }

    public MiniSlider range(float lo, float hi) { min = lo; max = hi; invalidate(); return this; }

    public MiniSlider step(int s) { step = s; return this; }

    public MiniSlider value(float v) {
        value = Math.max(min, Math.min(max, v));
        invalidate();
        return this;
    }

    public float value() { return value; }

    public MiniSlider onValue(OnValue o) { cb = o; return this; }

    private float toX(float v) {
        float w = getWidth() - pad * 2;
        if (max <= min || w <= 0) return pad;
        return pad + w * ((v - min) / (max - min));
    }

    private float toV(float x) {
        float w = getWidth() - pad * 2;
        float v = min + (x - pad) / (w <= 0 ? 1 : w) * (max - min);
        v = Math.max(min, Math.min(max, v));
        if (step > 0) v = Math.round(v / step) * step;
        return Math.max(min, Math.min(max, v));
    }

    @Override
    protected void onDraw(Canvas c) {
        float cy = getHeight() / 2f;
        float th = Tokens.dp(getContext(), 4);
        rf.set(pad, cy - th / 2f, getWidth() - pad, cy + th / 2f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Tokens.track());
        c.drawRoundRect(rf, th / 2f, th / 2f, p);

        float x = toX(value);
        rf.set(pad, cy - th / 2f, Math.max(pad + th, x), cy + th / 2f);
        p.setColor(Tokens.accent());
        c.drawRoundRect(rf, th / 2f, th / 2f, p);

        float kr = Tokens.dp(getContext(), 8);
        p.setColor(Tokens.panelSolid());
        c.drawCircle(x, cy, kr, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Tokens.dp(getContext(), 2.2f));
        p.setColor(Tokens.accent());
        c.drawCircle(x, cy, kr - 1f, p);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                value = toV(e.getX());
                invalidate();
                if (cb != null) cb.onValue(value);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }
}
