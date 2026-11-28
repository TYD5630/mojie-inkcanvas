package com.dsh.inkcanvas.ui;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.Random;

/** 笔刷预览：用当前颜色/笔宽/透明度在本控件里画一条样品曲线。 */
public class StrokePreview extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int color = 0xFF1A1A1A;
    private float width = 4f;
    private int alpha = 255;
    private int brush = 0;
    private final Random rnd = new Random(7);

    public StrokePreview(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);   // BlurMaskFilter 需要软件层
    }

    public StrokePreview set(int color, float width, int alpha, int brush) {
        this.color = color;
        this.width = Math.max(1f, width);
        this.alpha = alpha;
        this.brush = Math.max(0, Math.min(6, brush));
        invalidate();
        return this;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float left = w * 0.10f, right = w * 0.90f;
        float baseY = h * 0.5f, amp = h * 0.22f;
        path.reset();
        path.moveTo(left, baseY);
        int n = 48;
        for (int i = 1; i <= n; i++) {
            float t = i / (float) n;
            float x = left + (right - left) * t;
            float y = baseY - (float) Math.sin(t * Math.PI * 1.7f) * amp;
            path.lineTo(x, y);
        }

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setMaskFilter(null);
        p.setPathEffect(null);
        p.setColor(color);
        float sw = width * 1.6f;    // 预览里放大一点更好认
        p.setStrokeWidth(sw);
        p.setAlpha(alpha);

        switch (brush) {
            case 1:
                p.setAlpha(Math.min(alpha, 150));
                p.setMaskFilter(new BlurMaskFilter(sw * 0.85f, BlurMaskFilter.Blur.NORMAL));
                c.drawPath(path, p);
                break;
            case 2:
                p.setAlpha((int) (alpha * 0.30f));
                p.setStrokeWidth(sw * 3.4f);
                c.drawPath(path, p);
                p.setStrokeWidth(sw);
                p.setAlpha(alpha);
                c.drawPath(path, p);
                break;
            case 3:
                p.setAlpha((int) (alpha * 0.78f));
                p.setStrokeWidth(Math.max(1f, sw * 0.55f));
                p.setPathEffect(new DashPathEffect(new float[]{sw * 0.5f + 2f, sw * 0.35f + 1.2f}, 0));
                c.drawPath(path, p);
                break;
            case 4:
                p.setStrokeCap(Paint.Cap.SQUARE);
                p.setAlpha((int) (alpha * 0.45f));
                p.setStrokeWidth(sw * 1.8f);
                c.drawPath(path, p);
                break;
            case 5:
                p.setAlpha((int) (alpha * 0.28f));
                p.setStrokeWidth(sw * 2.8f);
                p.setMaskFilter(new BlurMaskFilter(sw * 1.7f, BlurMaskFilter.Blur.NORMAL));
                c.drawPath(path, p);
                p.setMaskFilter(null);
                p.setStrokeWidth(sw * 1.5f);
                p.setAlpha((int) (alpha * 0.55f));
                c.drawPath(path, p);
                break;
            case 6: {
                p.setStyle(Paint.Style.FILL);
                p.setAlpha((int) (alpha * 0.55f));
                float dot = Math.max(0.8f, sw * 0.13f);
                for (int i = 0; i < n; i++) {
                    float t = i / (float) n;
                    float x = left + (right - left) * t;
                    float y = baseY - (float) Math.sin(t * Math.PI * 1.7f) * amp;
                    for (int k = 0; k < 6; k++) {
                        double a = rnd.nextDouble() * Math.PI * 2;
                        double d = Math.sqrt(rnd.nextDouble()) * sw * 1.15f;
                        c.drawCircle(x + (float) Math.cos(a) * (float) d,
                                y + (float) Math.sin(a) * (float) d, dot, p);
                    }
                }
                break;
            }
            default:
                c.drawPath(path, p);
                break;
        }
        p.setMaskFilter(null);
        p.setPathEffect(null);
    }
}
