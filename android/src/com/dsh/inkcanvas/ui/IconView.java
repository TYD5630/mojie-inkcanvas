package com.dsh.inkcanvas.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** 只画图标的轻量 View（不接收点击，用于磁贴/行内）。 */
public class IconView extends View {

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int kind = Icons.PEN;
    private int tint = -2;      // -2 = 跟随 Tokens.text()
    private int bgColor = 0;
    private float iconRatio = 0.56f;
    private float corner = -1f;  // <0 用半径=高度一半

    public IconView(Context c) {
        super(c);
        setWillNotDraw(false);
    }

    public IconView icon(int k) { kind = k; invalidate(); return this; }

    public IconView tint(int c) { tint = c; invalidate(); return this; }

    public IconView bg(int c, float cornerDp) {
        bgColor = c;
        corner = cornerDp;
        invalidate();
        return this;
    }

    public IconView ratio(float r) { iconRatio = r; invalidate(); return this; }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (bgColor != 0) {
            bg.setStyle(Paint.Style.FILL);
            bg.setColor(bgColor);
            float r = corner < 0 ? Math.min(w, h) / 2f : Tokens.dp(getContext(), corner);
            c.drawRoundRect(0, 0, w, h, r, r, bg);
        }
        float s = Math.min(w, h) * iconRatio;
        int col = tint == -2 ? Tokens.text() : tint;
        Icons.draw(c, kind, (w - s) / 2f, (h - s) / 2f, s, col, 2f, 255);
    }
}
