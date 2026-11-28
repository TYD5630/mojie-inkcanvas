package com.dsh.inkcanvas;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.BitmapShader;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;

/**
 * 无边际画布：世界坐标里存矢量笔画，屏幕用 Matrix 变换。
 * 双指缩放 + 双指/移动模式平移，单指绘制。
 */
public class CanvasView extends View {

    public static final float MIN_SCALE = 0.08f;
    public static final float MAX_SCALE = 24f;

    public interface Listener {

        void onNeedText(float worldX, float worldY);

        void onStrokesChanged(boolean canUndo, boolean canRedo);
        void onZoomChanged(float scalePercent);
    }

    /** 紧凑 float 数组：API 兼容 ArrayList<Float>，但存储只占 4 字节/个（省 4~5 倍内存） */
    public static final class FArr extends java.util.AbstractList<Float> {
        float[] a; int n;
        public FArr() { a = new float[8]; }
        public FArr(int cap) { a = new float[Math.max(8, cap)]; }
        private void ensure(int cap) {
            if (cap <= a.length) return;
            int ncap = Math.max(cap, a.length + (a.length >> 1));
            float[] b = new float[ncap];
            System.arraycopy(a, 0, b, 0, n);
            a = b;
        }
        public void add(float f) { ensure(n + 1); a[n++] = f; }
        @Override public boolean add(Float f) { ensure(n + 1); a[n++] = f.floatValue(); return true; }
        @Override public void add(int i, Float f) { ensure(n + 1); System.arraycopy(a, i, a, i + 1, n - i); a[i] = f.floatValue(); n++; }
        @Override public Float get(int i) { return Float.valueOf(a[i]); }
        public float getF(int i) { return a[i]; }
        @Override public int size() { return n; }
        @Override public Float set(int i, Float f) { float o = a[i]; a[i] = f.floatValue(); return Float.valueOf(o); }
        @Override public Float remove(int i) { float o = a[i]; System.arraycopy(a, i + 1, a, i, n - i - 1); n--; return Float.valueOf(o); }
        @Override public void clear() { n = 0; }
        public float[] raw() { return a; }
    }

    /** 一条笔画：世界坐标点序列，Path 懒构建 */
    public static class Stroke {
        public final FArr pts = new FArr();
        public int color;
        public float width;
        public boolean eraser;
        public int kind;        // 0 自由笔 1 直线 2 矩形 3 椭圆 4 文字
        public int brush;       // 0 硬 1 软 2 霓虹
        public int alpha = 255; // 0-255
        public int sym;         // 0 无 1 左右镜像 2 上下镜像 3 四向
        public String text;
        /** 每点笔宽（压感） */
        public FArr ws;
        private Path cached;

        public Stroke(int color, float width, boolean eraser) {
            this.color = color;
            this.width = width;
            this.eraser = eraser;
        }

        public Stroke(int color, float width, boolean eraser,
                      int kind, int brush, int alpha, int sym) {
            this(color, width, eraser);
            this.kind = kind;
            this.brush = brush;
            this.alpha = alpha;
            this.sym = sym;
        }

        public void add(float x, float y, float w) {
            pts.add(Float.valueOf(x));
            pts.add(Float.valueOf(y));
            if (ws == null) ws = new FArr();
            ws.add(Float.valueOf(w));
            cached = null;
        }

        public void add(float x, float y) {
            pts.add(Float.valueOf(x));
            pts.add(Float.valueOf(y));
            cached = null;
        }

        public void cachedReset() { cached = null; }

        public int count() { return pts.size() / 2; }

        public Path path() {
            if (cached != null) return cached;
            Path p = new Path();
            int n = count();
            if (n <= 0) {
                cached = p;
                return p;
            }
            if (n == 1 && kind == 0) {
                p.addCircle(pts.getF(0), pts.getF(1),
                        Math.max(width, 1f) / 2f, Path.Direction.CW);
            } else if (n >= 2 && (kind == 1 || kind == 2 || kind == 3)) {
                float x1 = pts.getF(0), y1 = pts.getF(1);
                float x2 = pts.getF(2 * n - 2), y2 = pts.getF(2 * n - 1);
                if (kind == 1) {
                    p.moveTo(x1, y1);
                    p.lineTo(x2, y2);
                } else {
                    RectF r = new RectF(Math.min(x1, x2), Math.min(y1, y2),
                                        Math.max(x1, x2), Math.max(y1, y2));
                    if (kind == 2) p.addRect(r, Path.Direction.CW);
                    else p.addOval(r, Path.Direction.CW);
                }
            } else if (n == 1) {
                p.addCircle(pts.getF(0), pts.getF(1),
                        Math.max(width, 1f) / 2f, Path.Direction.CW);
            } else {
                p.moveTo(pts.getF(0), pts.getF(1));
                for (int i = 1; i < n; i++) {
                    float px = pts.getF(2 * i - 2);
                    float py = pts.getF(2 * i - 1);
                    float x = pts.getF(2 * i);
                    float y = pts.getF(2 * i + 1);
                    // 中点二次贝塞尔，笔迹更顺
                    p.quadTo(px, py, (px + x) / 2f, (py + y) / 2f);
                }
                p.lineTo(pts.getF(2 * n - 2), pts.getF(2 * n - 1));
            }
            cached = p;
            return p;
        }

        public RectF bounds() {
            RectF r = new RectF();
            path().computeBounds(r, true);
            float half = Math.max(width, 1f) / 2f + 2f;
            r.inset(-half, -half);
            return r;
        }
    }

    private boolean throttle = false;
    private long lastDrawAt = 0L;

    private final ArrayList<ArrayList<Stroke>> layers = new ArrayList<ArrayList<Stroke>>();
    private final boolean[] layerOn = {true, true, true};
    private int curLayer = 0;
    private ArrayList<Stroke> strokes = new ArrayList<Stroke>();
    private final ArrayList<Stroke> undone = new ArrayList<Stroke>();
    private final ArrayList<Stroke> clearedBackup = new ArrayList<Stroke>();
    private final Matrix m = new Matrix();
    private final Matrix inv = new Matrix();
    private final float[] tmp = new float[2];
    private final float[] mat = new float[9];

    private final Paint bgPaint = new Paint();
    private final Paint gridPaint = new Paint();
    private final Paint axisPaint = new Paint();
    private final Paint brushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint erasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Stroke cur;
    private int tool;              // 0 笔 1 线 2 矩形 3 椭圆 4 文字 5 橡皮 6 移动
    private int brush;             // 0 硬 1 软 2 霓虹
    private int alpha = 255;
    private int sym;               // 0/1/2/3
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paperPaint = new Paint();
    private Bitmap paperBmp;
    /** 0 纸白 1 米黄 2 格纸 3 深色 */
    private int paper = 0;
    private boolean showGrid = true;
    private boolean eraser;
    private boolean panMode;
    private int color = 0xFF1A1A1A;
    private float width = 6f;

    // ---- 烘焙缓存：笔画多时不再逐帧重画全量 ----
    /** 底层填充图（可在排线下面垫一张连续色调底图，做到零空隙） */
    private Bitmap underBmp;
    private final RectF underRect = new RectF();
    private final Paint underPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap bakeBmp;
    private Canvas bakeCanvas;
    private final Paint bakePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF bakeRect = new RectF();
    private float bakeScale = 1f;
    private int bakeCount = -1;
    private boolean bakeDirty = true;
    private static final int BAKE_MAX_PX = 3000000;
    private static final int BAKE_MIN_STROKES = 1500;

    private ScaleGestureDetector sgd;
    private float panBaseX, panBaseY;
    private boolean multiTouch;
    private Listener listener;

    public CanvasView(Context c, AttributeSet a) {
        super(c, a);
        for (int i = 0; i < 3; i++) layers.add(new ArrayList<Stroke>());
        strokes = layers.get(0);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        makePaper();
        setFocusable(true);
        setClickable(true);

        bgPaint.setColor(0xFFFAF9F6);

        gridPaint.setColor(0x1F000000);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f);

        axisPaint.setColor(0x33000000);
        axisPaint.setStyle(Paint.Style.STROKE);
        axisPaint.setStrokeWidth(1.5f);

        brushPaint.setStyle(Paint.Style.STROKE);
        brushPaint.setStrokeCap(Paint.Cap.ROUND);
        brushPaint.setStrokeJoin(Paint.Join.ROUND);

        erasePaint.setStyle(Paint.Style.STROKE);
        erasePaint.setStrokeCap(Paint.Cap.ROUND);
        erasePaint.setStrokeJoin(Paint.Join.ROUND);
        erasePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));

        sgd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float f = d.getScaleFactor();
                if (f <= 0f) return true;
                float s = scale();
                float target = s * f;
                if (target < MIN_SCALE) f = MIN_SCALE / s;
                if (target > MAX_SCALE) f = MAX_SCALE / s;
                m.postScale(f, f, d.getFocusX(), d.getFocusY());
                notifyZoom();
                invalidate();
                return true;
            }
        });
    }

    public void setListener(Listener l) { listener = l; }

    private void notifyZoom() {
        if (listener != null) listener.onZoomChanged(scale() * 100f);
    }

    private void notifyStrokes() {
        if (listener != null)
            listener.onStrokesChanged(!strokes.isEmpty() || clearedBackup.size() > 0,
                    !undone.isEmpty());
    }

    public float scale() {
        m.getValues(mat);
        float s = mat[Matrix.MSCALE_X];
        return s <= 0f ? 1f : s;
    }

    /* ---------------- 绘制 ---------------- */

    public void setUnderlay(Bitmap b, RectF r) {
        underBmp = b;
        if (r != null) underRect.set(r);
        invalidate();
    }

    public void clearUnderlay() { underBmp = null; invalidate(); }

    public boolean hasUnderlay() { return underBmp != null; }

    public void setThrottle(boolean b) { throttle = b; lastDrawAt = 0L; invalidate(); }

    @Override
    protected void onDraw(Canvas c) {
        if (throttle) {
            long now = System.currentTimeMillis();
            if (now - lastDrawAt < 250) { postInvalidateDelayed(250); return; }
            lastDrawAt = now;
        }
        c.drawRect(0, 0, getWidth(), getHeight(), bgPaint);
        if (showGrid) drawGrid(c);
        if (underBmp != null) {
            c.save();
            c.concat(m);
            c.drawBitmap(underBmp, null, underRect, underPaint);
            c.restore();
        }

        int layer = c.saveLayer(0, 0, getWidth(), getHeight(), null);
        c.save();
        c.concat(m);
        boolean useBake = totalStrokes() > BAKE_MIN_STROKES && ensureBake();
        if (useBake) {
            if (bakeDirty || bakeCount < 0) bakeAll();
            else if (totalStrokes() > bakeCount) bakeAppend();
            if (bakeBmp != null) c.drawBitmap(bakeBmp, null, bakeRect, bakePaint);
        } else {
            for (int L = 0; L < layers.size(); L++) {          // 逐层叠加绘制
                if (!layerOn[L]) continue;
                ArrayList<Stroke> ls = layers.get(L);
                for (int i = 0; i < ls.size(); i++) drawStroke(c, ls.get(i));
            }
        }
        if (cur != null) drawStroke(c, cur);
        c.restore();
        c.restoreToCount(layer);
    }

    /** 可见笔画总数 */
    public int totalStrokes() {
        int t = 0;
        for (int L = 0; L < layers.size(); L++) if (layerOn[L]) t += layers.get(L).size();
        return t;
    }

    /** 让缓存与当前内容尺度匹配；返回是否可用 */
    private boolean ensureBake() {
        RectF r = contentBounds();
        if (r == null || r.width() < 2 || r.height() < 2) return false;
        float s = Math.min(1f, (float) Math.sqrt(BAKE_MAX_PX / (r.width() * r.height())));
        int bw = Math.max(1, (int) (r.width() * s)), bh = Math.max(1, (int) (r.height() * s));
        if (bakeBmp == null || bakeBmp.getWidth() != bw || bakeBmp.getHeight() != bh
                || Math.abs(bakeRect.left - r.left) > 0.5f || Math.abs(bakeRect.top - r.top) > 0.5f) {
            if (bakeBmp != null) bakeBmp.recycle();
            bakeBmp = null;
            try {
                bakeBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            } catch (Throwable t) {
                return false;
            }
            bakeCanvas = new Canvas(bakeBmp);
            bakeRect.set(r);
            bakeScale = s;
            bakeDirty = true;
            bakeCount = -1;
        }
        return bakeBmp != null;
    }

    private void bakeAll() {
        if (bakeBmp == null) return;
        bakeCanvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
        bakeCanvas.save();
        bakeCanvas.scale(bakeScale, bakeScale);
        bakeCanvas.translate(-bakeRect.left, -bakeRect.top);
        for (int L = 0; L < layers.size(); L++) {
            if (!layerOn[L]) continue;
            ArrayList<Stroke> ls = layers.get(L);
            for (int i = 0; i < ls.size(); i++) drawStroke(bakeCanvas, ls.get(i));
        }
        bakeCanvas.restore();
        bakeCount = totalStrokes();
        bakeDirty = false;
    }

    /** 只补新增笔画（要求当前层之上没有其它层的可见内容） */
    private void bakeAppend() {
        int total = totalStrokes();
        if (total <= bakeCount) { bakeDirty = true; return; }
        boolean topMost = true;
        for (int L = curLayer + 1; L < layers.size(); L++) {
            if (layerOn[L] && !layers.get(L).isEmpty()) { topMost = false; break; }
        }
        if (!topMost) { bakeDirty = true; return; }
        int from = layers.get(curLayer).size() - (total - bakeCount);
        if (from < 0) { bakeDirty = true; return; }
        ArrayList<Stroke> ls = layers.get(curLayer);
        bakeCanvas.save();
        bakeCanvas.scale(bakeScale, bakeScale);
        bakeCanvas.translate(-bakeRect.left, -bakeRect.top);
        for (int i = from; i < ls.size(); i++) drawStroke(bakeCanvas, ls.get(i));
        bakeCanvas.restore();
        bakeCount = total;
    }

    /** 内容变了（撤销/清空/换层/加载），下次绘制重建缓存 */
    private void bakeInvalidate() { bakeDirty = true; bakeCount = -1; invalidate(); }

    /** 纸纹：160x160 灰噪点平铺，给笔迹一层颗粒底 */
    private void makePaper() {
        final int S = 160;
        paperBmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        java.util.Random r = new java.util.Random(11);
        int[] px = new int[S * S];
        for (int i = 0; i < px.length; i++) {
            int v = 252 - r.nextInt(16);
            px[i] = (0xFF << 24) | (v << 16) | (v << 8) | v;
        }
        paperBmp.setPixels(px, 0, S, 0, 0, S, S);
        paperPaint.setShader(new BitmapShader(paperBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    }

    /** 排线：在矩形内按角度铺平行短线，带端点抖动 */
    public void hatch(float rx1, float ry1, float rx2, float ry2, float angle, float gap, float jitter) {
        float x1 = Math.min(rx1, rx2), x2 = Math.max(rx1, rx2);
        float y1 = Math.min(ry1, ry2), y2 = Math.max(ry1, ry2);
        if (x2 - x1 < 2 || y2 - y1 < 2) return;
        double th = Math.toRadians(angle);
        double ux = Math.cos(th), uy = Math.sin(th);
        double nx = -uy, ny = ux;
        float cx = (x1 + x2) / 2f, cy = (y1 + y2) / 2f;
        double diag = Math.hypot(x2 - x1, y2 - y1) / 2.0;
        java.util.Random rnd = new java.util.Random();
        for (double t = -diag; t <= diag; t += Math.max(2.0, gap * (0.82 + rnd.nextFloat() * 0.4))) {
            double ox = cx + nx * t, oy = cy + ny * t;
            double ax = ox - ux * diag, ay = oy - uy * diag;
            double bx = ox + ux * diag, by = oy + uy * diag;
            double[] c = clip(ax, ay, bx, by, x1, y1, x2, y2);
            if (c == null) continue;
            Stroke st = new Stroke(color, width, false, 1, brush, alpha, sym);
            st.add((float) c[0] + (rnd.nextFloat() - 0.5f) * jitter,
                   (float) c[1] + (rnd.nextFloat() - 0.5f) * jitter);
            st.add((float) c[2] + (rnd.nextFloat() - 0.5f) * jitter,
                   (float) c[3] + (rnd.nextFloat() - 0.5f) * jitter);
            strokes.add(st);
            Recorder.capture(st);
        }
        undone.clear();
        clearedBackup.clear();
        notifyStrokes();
        invalidate();
    }

    /** Liang-Barsky 线段裁剪 */
    private static double[] clip(double ax, double ay, double bx, double by,
                                 double xmin, double ymin, double xmax, double ymax) {
        double dx = bx - ax, dy = by - ay, t0 = 0, t1 = 1;
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {ax - xmin, xmax - ax, ay - ymin, ymax - ay};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) { if (q[i] < 0) return null; continue; }
            double r = q[i] / p[i];
            if (p[i] < 0) { if (r > t1) return null; if (r > t0) t0 = r; }
            else { if (r < t0) return null; if (r < t1) t1 = r; }
        }
        return new double[]{ax + t0 * dx, ay + t0 * dy, ax + t1 * dx, ay + t1 * dy};
    }

    private void drawGrid(Canvas c) {
        float s = scale();
        float step = 200f;
        while (step * s < 90f) step *= 4f;          // 缩小太厉害就放大格距
        while (step * s > 900f) step /= 4f;
        c.save();
        c.concat(m);
        RectF vis = visibleWorld();
        float x0 = (float) Math.floor(vis.left / step) * step;
        float y0 = (float) Math.floor(vis.top / step) * step;
        for (float x = x0; x <= vis.right; x += step)
            c.drawLine(x, vis.top, x, vis.bottom, gridPaint);
        for (float y = y0; y <= vis.bottom; y += step)
            c.drawLine(vis.left, y, vis.right, y, gridPaint);
        // 原点十字，提示"无限"从哪里出发
        c.drawLine(vis.left, 0, vis.right, 0, axisPaint);
        c.drawLine(0, vis.top, 0, vis.bottom, axisPaint);
        c.restore();
    }

    private RectF visibleWorld() {
        RectF r = new RectF(0, 0, getWidth(), getHeight());
        inv.set(m);
        if (inv.invert(inv)) inv.mapRect(r);
        return r;
    }

    private void drawStroke(Canvas c, Stroke s) {
        paintStroke(c, s);
        if (s.sym == 0) return;
        // 对称轴用「视图中心」的世界坐标，否则笔迹都画在正象限，镜像会落到画布外
        Matrix im = new Matrix();
        if (!m.invert(im)) return;
        float[] ctr = new float[]{getWidth() / 2f, getHeight() / 2f};
        im.mapPoints(ctr);
        int sv;
        if ((s.sym & 1) != 0) {
            sv = c.save();
            c.scale(-1f, 1f, ctr[0], ctr[1]);
            paintStroke(c, s);
            c.restoreToCount(sv);
        }
        if ((s.sym & 2) != 0) {
            sv = c.save();
            c.scale(1f, -1f, ctr[0], ctr[1]);
            paintStroke(c, s);
            c.restoreToCount(sv);
        }
        if (s.sym == 3) {
            sv = c.save();
            c.scale(-1f, -1f, ctr[0], ctr[1]);
            paintStroke(c, s);
            c.restoreToCount(sv);
        }
    }

    private void drawTapered(Canvas c, Stroke s) {
        Paint p = s.eraser ? erasePaint : brushPaint;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setMaskFilter(null);
        p.setColor(s.color);
        p.setAlpha(s.alpha);
        Path seg = new Path();
        int n = s.count();
        for (int i = 1; i < n; i++) {
            float x0 = s.pts.getF(i * 2 - 2);
            float y0 = s.pts.getF(i * 2 - 1);
            float x1 = s.pts.getF(i * 2);
            float y1 = s.pts.getF(i * 2 + 1);
            float w = (s.ws.getF(i - 1) + s.ws.getF(i)) * 0.5f;
            seg.reset();
            seg.moveTo(x0, y0);
            seg.lineTo(x1, y1);
            p.setStrokeWidth(Math.max(w, 0.8f));
            c.drawPath(seg, p);
        }
        p.setAlpha(255);
    }

    private void paintStroke(Canvas c, Stroke s) {
        if (s.kind == 0 && s.ws != null && s.ws.size() == s.count() && s.count() >= 3) {
            drawTapered(c, s);
            return;
        }
        if (s.kind == 4) {                       // 文字
            if (s.text == null || s.text.length() == 0) return;
            textPaint.setColor(s.color);
            textPaint.setTextSize(Math.max(s.width, 1f) * 3.2f);
            textPaint.setAlpha(s.alpha);
            c.drawText(s.text, s.pts.getF(0), s.pts.getF(1), textPaint);
            return;
        }
        Paint p = s.eraser ? erasePaint : brushPaint;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setMaskFilter(null);
        if (!s.eraser) p.setColor(s.color);
        float w = Math.max(s.width, 1f);
        p.setStrokeWidth(w);
        if (!s.eraser && s.brush == 1) {          // 软笔
            p.setAlpha(Math.min(s.alpha, 150));
            p.setMaskFilter(new BlurMaskFilter(w * 0.85f, BlurMaskFilter.Blur.NORMAL));
            c.drawPath(s.path(), p);
            p.setMaskFilter(null);
            p.setAlpha(s.alpha);
            return;
        }
        if (!s.eraser && s.brush == 2) {          // 霓虹
            p.setAlpha((int) (s.alpha * 0.30f));
            p.setStrokeWidth(w * 3.4f);
            c.drawPath(s.path(), p);
            p.setStrokeWidth(w);
            p.setAlpha(s.alpha);
            c.drawPath(s.path(), p);
            return;
        }
        if (!s.eraser && s.brush == 3) {          // 铅笔：断续细线，模拟纸面摩擦
            p.setAlpha((int) (s.alpha * 0.78f));
            p.setStrokeWidth(Math.max(1f, w * 0.55f));
            p.setPathEffect(new DashPathEffect(new float[]{w * 0.5f + 2f, w * 0.35f + 1.2f}, 0));
            c.drawPath(s.path(), p);
            p.setPathEffect(null);
            p.setAlpha(s.alpha);
            return;
        }
        if (!s.eraser && s.brush == 4) {          // 马克笔：方头，宽，半透明叠色
            p.setStrokeCap(Paint.Cap.SQUARE);
            p.setAlpha((int) (s.alpha * 0.45f));
            p.setStrokeWidth(w * 1.8f);
            c.drawPath(s.path(), p);
            p.setAlpha(s.alpha);
            return;
        }
        if (!s.eraser && s.brush == 5) {          // 水彩：宽晕染 + 中心浓
            p.setAlpha((int) (s.alpha * 0.28f));
            p.setStrokeWidth(w * 2.8f);
            p.setMaskFilter(new BlurMaskFilter(w * 1.7f, BlurMaskFilter.Blur.NORMAL));
            c.drawPath(s.path(), p);
            p.setMaskFilter(null);
            p.setStrokeWidth(w * 1.5f);
            p.setAlpha((int) (s.alpha * 0.55f));
            c.drawPath(s.path(), p);
            p.setAlpha(s.alpha);
            return;
        }
        if (!s.eraser && s.brush == 6) {          // 喷枪：沿路径撒点
            int n = s.count();
            p.setStyle(Paint.Style.FILL);
            p.setAlpha((int) (s.alpha * 0.55f));
            java.util.Random rr = new java.util.Random(s.pts.size() * 31L + n * 7L);
            float dot = Math.max(0.8f, w * 0.13f);
            float step = Math.max(w * 0.5f, 2f);
            for (int i = 0; i < n - 1; i++) {      // 沿线段插值，直线也能喷满
                float x1 = s.pts.getF(i * 2), y1 = s.pts.getF(i * 2 + 1);
                float x2 = s.pts.getF((i + 1) * 2), y2 = s.pts.getF((i + 1) * 2 + 1);
                float dx = x2 - x1, dy = y2 - y1;
                float len = (float) Math.hypot(dx, dy);
                int seg = Math.max(1, (int) (len / step));
                for (int t = 0; t <= seg; t++) {
                    float px = x1 + dx * t / seg, py = y1 + dy * t / seg;
                    for (int k = 0; k < 5; k++) {
                        double a = rr.nextDouble() * Math.PI * 2;
                        double d = Math.sqrt(rr.nextDouble()) * w * 1.15f;
                        c.drawCircle(px + (float) Math.cos(a) * (float) d,
                                     py + (float) Math.sin(a) * (float) d, dot, p);
                    }
                }
            }
            p.setStyle(Paint.Style.STROKE);
            p.setAlpha(s.alpha);
            return;
        }
        p.setAlpha(s.alpha);
        c.drawPath(s.path(), p);
    }

    /* ---------------- 触摸 ---------------- */

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        sgd.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                panBaseX = e.getX();
                panBaseY = e.getY();
                multiTouch = false;
                if (!sgd.isInProgress() && !panMode) {
                    startStroke(e.getX(), e.getY());
                }
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                // 第二根手指落下：放弃当前笔画，转成缩放/平移
                cur = null;
                multiTouch = true;
                panBaseX = e.getX(0);
                panBaseY = e.getY(0);
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() >= 2) {
                    float x = e.getX(0);
                    float y = e.getY(0);
                    m.postTranslate(x - panBaseX, y - panBaseY);
                    panBaseX = x;
                    panBaseY = y;
                    invalidate();
                } else if (panMode) {
                    float x = e.getX();
                    float y = e.getY();
                    m.postTranslate(x - panBaseX, y - panBaseY);
                    panBaseX = x;
                    panBaseY = y;
                    invalidate();
                } else if (cur != null) {
                    if (cur.kind == 0) addPoint(e.getX(), e.getY());
                    else updateShape(e.getX(), e.getY());
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerCount() - 1 == 1) {
                    int idx = (e.getActionIndex() == 0) ? 1 : 0;
                    panBaseX = e.getX(idx);
                    panBaseY = e.getY(idx);
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                commitStroke();
                multiTouch = false;
                return true;
        }
        return true;
    }

    private void toWorld(float sx, float sy) {
        inv.set(m);
        if (!inv.invert(inv)) {
            tmp[0] = sx;
            tmp[1] = sy;
            return;
        }
        tmp[0] = sx;
        tmp[1] = sy;
        inv.mapPoints(tmp);
    }

    private void startStroke(float sx, float sy) {
        toWorld(sx, sy);
        if (tool == 4) {                       // 文字：请求输入
            if (listener != null) listener.onNeedText(tmp[0], tmp[1]);
            return;
        }
        int k = tool >= 1 && tool <= 3 ? tool : 0;
        boolean er = (tool == 5) || eraser;
        cur = new Stroke(color, er ? Math.max(width * 3f, 18f) : width, er,
                         k, brush, alpha, sym);
        cur.add(tmp[0], tmp[1]);
        invalidate();
    }

    /** 形状工具：拖动时只保留起点与当前点 */
    private void updateShape(float sx, float sy) {
        if (cur == null) return;
        toWorld(sx, sy);
        while (cur.pts.size() > 2) {
            cur.pts.remove(cur.pts.size() - 1);
            cur.pts.remove(cur.pts.size() - 1);
        }
        cur.pts.set(0, Float.valueOf(cur.pts.getF(0)));
        cur.pts.add(Float.valueOf(tmp[0]));
        cur.pts.add(Float.valueOf(tmp[1]));
        cur.cachedReset();
        invalidate();
    }

    private void addPoint(float sx, float sy) {
        if (cur == null) return;
        toWorld(sx, sy);
        int n = cur.count();
        float lx = cur.pts.getF(2 * n - 2);
        float ly = cur.pts.getF(2 * n - 1);
        float dx = tmp[0] - lx;
        float dy = tmp[1] - ly;
        float s = scale();
        float minWorld = 1.2f / (s * s);   // 屏幕约 1.2px 才记一个点
        if (dx * dx + dy * dy < minWorld * minWorld) return;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float k = dist > minWorld * 7f ? 0.55f : dist > minWorld * 3f ? 0.78f : dist > minWorld * 1.6f ? 0.95f : 1.18f;
        float nw = width * k;
        if (cur.ws != null && !cur.ws.isEmpty()) {
            float pw = cur.ws.getF(cur.ws.size() - 1);
            nw = pw * 0.7f + nw * 0.3f;          // 平滑，避免锯齿状突变
        }
        cur.add(tmp[0], tmp[1], nw);
        invalidate();
    }

    /* ---------------- 录制回放 ---------------- */

    private android.os.Handler playH;

    public void startPlayback(final java.util.ArrayList<Stroke> list, final java.util.ArrayList<Long> ts,
                              final float speed) {
        stopPlayback();
        if (list == null || list.isEmpty()) return;
        clear();
        final long t0 = System.currentTimeMillis();
        final int n = list.size();
        // 录制时长过短（API 批量推的笔）→ 按均匀节奏重排，做成人能看的过程
        final java.util.ArrayList<Long> tss = new java.util.ArrayList<Long>(ts);
        long span = tss.isEmpty() ? 0 : tss.get(tss.size() - 1) - tss.get(0);
        if (span < 600 && n > 30) {
            long total = Math.max(4000L, Math.min(12000L, n * 12L));
            for (int i = 0; i < n; i++) tss.set(i, total * i / Math.max(1, n - 1));
        }
        final int[] idx = new int[]{0};
        playH = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable r = new Runnable() {
            @Override public void run() {
                long el = (long) ((System.currentTimeMillis() - t0) * speed);
                int added = 0;
                while (idx[0] < n && tss.get(idx[0]) <= el) {
                    strokes.add(list.get(idx[0]));
                    idx[0]++;
                    if (++added > 600) break;
                }
                if (added > 0) { notifyStrokes(); invalidate(); }
                if (idx[0] < n && playH != null) playH.postDelayed(this, 16);
            }
        };
        playH.post(r);
    }

    public void stopPlayback() {
        if (playH != null) {
            playH.removeCallbacksAndMessages(null);
            playH = null;
        }
    }

    public boolean isPlaying() { return playH != null; }

    private void commitStroke() {
        if (cur != null) {
            if (cur.count() >= 1) {
                strokes.add(cur);
                Recorder.capture(cur);
                undone.clear();
                clearedBackup.clear();
                notifyStrokes();
            }
            cur = null;
        }
        invalidate();
    }

    /* ---------------- 工具 ---------------- */

    public void setColor(int c) { this.color = c; this.eraser = false; }

    public int getColor() { return color; }

    public void setWidth(float w) { this.width = Math.max(1f, Math.min(60f, w)); }

    public float getBrushWidth() { return width; }

    public void setTool(int t) {
        this.tool = Math.max(0, Math.min(6, t));
        if (tool == 5) this.eraser = true;
        else if (tool <= 4) this.eraser = false;
        if (tool == 6) this.panMode = true; else this.panMode = false;
        invalidate();
    }

    public int getTool() { return tool; }

    public void setBrush(int b) { this.brush = Math.max(0, Math.min(6, b)); }

    public int getBrush() { return brush; }

    public void setAlpha(int a) { this.alpha = Math.max(16, Math.min(255, a)); }

    public int getAlphaValue() { return alpha; }

    public void setSym(int v) { this.sym = Math.max(0, Math.min(3, v)); }

    public int getSym() { return sym; }

    /** 由文字工具回调后调用：在世界坐标 (wx,wy) 落一段文字 */
    public void setTextAt(String t, float wx, float wy) {
        if (t == null || t.length() == 0) return;
        Stroke s = new Stroke(color, Math.max(width, 3f), false, 4, brush, alpha, sym);
        s.text = t;
        s.add(wx, wy);
        strokes.add(s);
        undone.clear();
        clearedBackup.clear();
        notifyStrokes();
        invalidate();
    }

    /** 直线/矩形/椭圆，世界坐标 */
    public void drawShape(int kind, float x1, float y1, float x2, float y2) {
        Stroke s = new Stroke(color, width, false, Math.max(1, Math.min(3, kind)), brush, alpha, sym);
        s.add(x1, y1);
        s.add(x2, y2);
        strokes.add(s);
        undone.clear();
        clearedBackup.clear();
        notifyStrokes();
        invalidate();
    }

    public void setEraser(boolean on) { this.eraser = on; }

    public boolean isEraser() { return eraser; }

    public void setPanMode(boolean on) { this.panMode = on; }

    public void setPaper(int p) { paper = Math.max(0, Math.min(3, p));
        bgPaint.setColor(paper == 1 ? 0xFFF3EAD6 : paper == 3 ? 0xFF262A2E : 0xFFFAF9F6);
        gridPaint.setColor(paper == 3 ? 0x33FFFFFF : 0x1F000000);
        axisPaint.setColor(paper == 3 ? 0x44FFFFFF : 0x33000000); invalidate(); }

    public int getPaper() { return paper; }

    public void setShowGrid(boolean b) { showGrid = b; invalidate(); }

    public boolean isShowGrid() { return showGrid; }

    public int getLayer() { return curLayer; }

    public void setLayer(int i) {
        if (i < 0 || i >= layers.size()) return;
        curLayer = i; strokes = layers.get(i);
        undone.clear(); clearedBackup.clear(); notifyStrokes(); invalidate();
    }

    public boolean isLayerVisible(int i) { return i >= 0 && i < layerOn.length && layerOn[i]; }

    public void toggleLayerVisible(int i) { if (i >= 0 && i < layerOn.length) { layerOn[i] = !layerOn[i]; bakeInvalidate(); } }

    public int layerStrokeCount(int i) { return (i >= 0 && i < layers.size()) ? layers.get(i).size() : 0; }

    public int layerCount() { return layers.size(); }

    public void rotate90() {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        m.postRotate(90f, cx, cy); notifyZoom(); invalidate();
    }

    public boolean isPanMode() { return panMode; }

    public void undo() {
        bakeInvalidate();
        if (clearedBackup.size() > 0) {
            strokes.addAll(clearedBackup);
            clearedBackup.clear();
            notifyStrokes();
            invalidate();
            return;
        }
        if (strokes.isEmpty()) return;
        undone.add(strokes.remove(strokes.size() - 1));
        notifyStrokes();
        invalidate();
    }

    public void redo() {
        bakeInvalidate();
        if (undone.isEmpty()) return;
        strokes.add(undone.remove(undone.size() - 1));
        notifyStrokes();
        invalidate();
    }

    public void clear() {
        bakeInvalidate();
        if (strokes.isEmpty()) return;
        clearedBackup.clear();
        clearedBackup.addAll(strokes);
        strokes.clear();
        undone.clear();
        notifyStrokes();
        invalidate();
    }

    public void resetView() {
        m.reset();
        notifyZoom();
        invalidate();
    }

    public void zoomTo(float factor) {
        float s = scale();
        float target = s * factor;
        if (target < MIN_SCALE) factor = MIN_SCALE / s;
        if (target > MAX_SCALE) factor = MAX_SCALE / s;
        m.postScale(factor, factor, getWidth() / 2f, getHeight() / 2f);
        notifyZoom();
        invalidate();
    }

    /* ---------------- 导出 / 存档 ---------------- */

    /** 序列化全部图层到输出流（INK1 二进制） */
    public void saveTo(java.io.OutputStream os) throws java.io.IOException {
        java.io.DataOutputStream d = new java.io.DataOutputStream(new java.io.BufferedOutputStream(os, 1 << 16));
        d.writeInt(0x494E4B31);
        d.writeInt(layers.size());
        for (int L = 0; L < layers.size(); L++) {
            ArrayList<Stroke> ls = layers.get(L);
            d.writeBoolean(layerOn[L]);
            d.writeInt(ls.size());
            for (int i = 0; i < ls.size(); i++) {
                Stroke st = ls.get(i);
                d.writeInt(st.kind); d.writeInt(st.brush); d.writeInt(st.alpha); d.writeInt(st.sym);
                d.writeInt(st.color); d.writeFloat(st.width); d.writeBoolean(st.eraser);
                d.writeUTF(st.text == null ? "" : st.text);
                int n = st.count();
                d.writeInt(n);
                boolean hasW = st.ws != null && st.ws.size() >= n;
                d.writeBoolean(hasW);
                for (int k = 0; k < n; k++) {
                    d.writeFloat(st.pts.getF(2 * k));
                    d.writeFloat(st.pts.getF(2 * k + 1));
                    if (hasW) d.writeFloat(st.ws.getF(k));
                }
            }
        }
        d.flush();
    }

    /** 从输入流恢复（会清空当前画布） */
    public boolean loadFrom(java.io.InputStream is) throws java.io.IOException {
        java.io.DataInputStream d = new java.io.DataInputStream(new java.io.BufferedInputStream(is, 1 << 16));
        if (d.readInt() != 0x494E4B31) return false;
        int nl = d.readInt();
        if (nl <= 0 || nl > 16) return false;
        ArrayList<ArrayList<Stroke>> fresh = new ArrayList<ArrayList<Stroke>>();
        boolean[] freshOn = new boolean[nl];
        for (int L = 0; L < nl; L++) {
            ArrayList<Stroke> ls = new ArrayList<Stroke>();
            freshOn[L] = d.readBoolean();
            int n = d.readInt();
            if (n < 0 || n > 5000000) return false;
            for (int i = 0; i < n; i++) {
                int kind = d.readInt(), brush = d.readInt(), alpha = d.readInt(), sym = d.readInt();
                int color = d.readInt();
                float width = d.readFloat();
                boolean eraser = d.readBoolean();
                String text = d.readUTF();
                Stroke st = new Stroke(color, width, eraser, kind, brush, alpha, sym);
                st.text = text.length() == 0 ? null : text;
                int np = d.readInt();
                boolean hasW = d.readBoolean();
                for (int k = 0; k < np; k++) {
                    float x = d.readFloat(), y = d.readFloat();
                    if (hasW) st.add(x, y, d.readFloat()); else st.add(x, y);
                }
                ls.add(st);
            }
            fresh.add(ls);
        }
        layers.clear();
        layers.addAll(fresh);
        for (int L = 0; L < layerOn.length; L++) layerOn[L] = L < nl ? freshOn[L] : true;
        curLayer = 0;
        strokes = layers.get(0);
        undone.clear();
        clearedBackup.clear();
        bakeInvalidate();
        notifyStrokes();
        invalidate();
        return true;
    }

    private RectF contentBounds() {
        RectF all = null;
        for (int L = 0; L < layers.size(); L++) {
            if (!layerOn[L]) continue;
            ArrayList<Stroke> ls = layers.get(L);
            for (int i = 0; i < ls.size(); i++) {
                RectF r = ls.get(i).bounds();
                if (all == null) all = new RectF(r); else all.union(r);
            }
        }
        return all;
    }

    /** 导出一块世界坐标区域（用于分块拼接突破 3000px 上限） */
    public Bitmap exportRegion(float rx, float ry, float rw, float rh, float scale) {
        int w = Math.max(1, (int) (rw * scale));
        int h = Math.max(1, (int) (rh * scale));
        Bitmap bmp;
        try { bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); }
        catch (Throwable t) { return null; }
        Canvas c = new Canvas(bmp);
        c.drawColor(paper == 1 ? 0xFFF3EAD6 : paper == 3 ? 0xFF262A2E : 0xFFFAF9F6);
        c.scale(scale, scale);
        c.translate(-rx, -ry);
        if (underBmp != null) c.drawBitmap(underBmp, null, underRect, underPaint);
        for (int L = 0; L < layers.size(); L++) {
            if (!layerOn[L]) continue;
            ArrayList<Stroke> ls = layers.get(L);
            for (int i = 0; i < ls.size(); i++) {
                Stroke st = ls.get(i);
                RectF b = st.bounds();
                if (b.right < rx || b.left > rx + rw || b.bottom < ry || b.top > ry + rh) continue;
                drawStroke(c, st);
            }
        }
        return bmp;
    }

    /** 内容包围盒（世界坐标），0 个笔画返回 null */
    public RectF contentRect() { return contentBounds(); }

    public Bitmap exportBitmap() {
        boolean any = false;
        for (int L = 0; L < layers.size(); L++) if (layerOn[L] && !layers.get(L).isEmpty()) any = true;
        if (!any) return null;
        RectF all = null;
        for (int L = 0; L < layers.size(); L++) {
            if (!layerOn[L]) continue;
            ArrayList<Stroke> ls = layers.get(L);
            for (int i = 0; i < ls.size(); i++) {
                RectF r = ls.get(i).bounds();
                if (all == null) all = new RectF(r); else all.union(r);
            }
        }
        if (all == null || all.width() <= 0f || all.height() <= 0f) return null;

        float pad = 32f;
        float wWorld = all.width() + pad * 2f;
        float hWorld = all.height() + pad * 2f;
        float maxDim = 3000f;
        float k = 1f;
        if (wWorld > maxDim || hWorld > maxDim)
            k = Math.min(maxDim / wWorld, maxDim / hWorld);

        int bw = Math.max(1, (int) (wWorld * k));
        int bh = Math.max(1, (int) (hWorld * k));
        Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int bgc = paper == 1 ? 0xFFF3EAD6 : paper == 3 ? 0xFF262A2E : 0xFFFAF9F6;
        c.drawColor(bgc);
        if (paperBmp != null && paper != 3) c.drawRect(0, 0, getWidth(), getHeight(), paperPaint);
        int layer = c.saveLayer(0, 0, bw, bh, null);
        c.scale(k, k);
        c.translate(pad - all.left, pad - all.top);
        if (underBmp != null) c.drawBitmap(underBmp, null, underRect, underPaint);
        for (int L = 0; L < layers.size(); L++) {
            if (!layerOn[L]) continue;
            ArrayList<Stroke> ls = layers.get(L);
            for (int i = 0; i < ls.size(); i++) drawStroke(c, ls.get(i));
        }
        c.restoreToCount(layer);
        return bmp;
    }

    public int strokeCount() { return strokes.size(); }

    // ---------- 供 AI / API 通道调用 ----------

    public float getScale() {
        float[] v = new float[9];
        m.getValues(v);
        // 旋转后 MSCALE_X 会变成 0，必须用向量长度取缩放
        return (float) Math.hypot(v[Matrix.MSCALE_X], v[Matrix.MSKEW_X]);
    }

    public boolean canUndo() { return !strokes.isEmpty() || !clearedBackup.isEmpty(); }

    public boolean canRedo() { return !undone.isEmpty(); }

    /** 直接设定视图：世界坐标先缩放，再平移到屏幕 (tx,ty) */
    public void setView(float scale, float tx, float ty) {
        float sc = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
        m.reset();
        m.postScale(sc, sc);
        m.postTranslate(tx, ty);
        notifyZoom();
        invalidate();
    }

    /**
     * 用一条独立笔迹画折线，pts 形如 "x1,y1;x2,y2;x3,y3"（世界坐标）。
     * 少于 2 点会被忽略，坐标非法时整条丢弃。
     */
    public void drawPolyline(String pts) {
        if (pts == null) return;
        Stroke s = new Stroke(color, eraser ? Math.max(width * 3f, 18f) : width, eraser);
        String[] pairs = pts.split(";");
        for (int i = 0; i < pairs.length; i++) {
            String t = pairs[i].trim();
            if (t.isEmpty()) continue;
            int comma = t.indexOf(',');
            if (comma <= 0) continue;
            try {
                float x = Float.parseFloat(t.substring(0, comma).trim());
                float y = Float.parseFloat(t.substring(comma + 1).trim());
                s.add(x, y);
            } catch (NumberFormatException e) {
                return;
            }
        }
        if (s.count() < 1) return;
        strokes.add(s);
        undone.clear();
        clearedBackup.clear();
        notifyStrokes();
        invalidate();
    }


    public void saveState(File f) {
        DataOutputStream o = null;
        try {
            o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f)));
            o.writeInt(4);                                    // 版本 4：三层 + 每层可见性
            m.getValues(mat);
            for (int i = 0; i < 9; i++) o.writeFloat(mat[i]);
            o.writeInt(layers.size());
            o.writeInt(curLayer);
            for (int L = 0; L < layers.size(); L++) {
                o.writeBoolean(layerOn[L]);
                ArrayList<Stroke> ls = layers.get(L);
                o.writeInt(ls.size());
                for (int i = 0; i < ls.size(); i++) {
                    Stroke st = ls.get(i);
                    o.writeInt(st.color);   o.writeFloat(st.width);  o.writeBoolean(st.eraser);
                    o.writeInt(st.kind);    o.writeInt(st.brush);
                    o.writeInt(st.alpha);   o.writeInt(st.sym);
                    o.writeUTF(st.text == null ? "" : st.text);
                    o.writeInt(st.count());
                    for (int j = 0; j < st.pts.size(); j++) o.writeFloat(st.pts.getF(j));
                }
            }
            o.flush();
        } catch (Exception ignored) {
        } finally {
            try { if (o != null) o.close(); } catch (Exception ignored) {}
        }
    }

    public void loadState(File f) {
        if (f == null || !f.exists()) return;
        DataInputStream in = null;
        try {
            in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)));
            int ver = in.readInt();
            if (ver < 1 || ver > 4) return;
            for (int i = 0; i < 9; i++) mat[i] = in.readFloat();
            Matrix mm = new Matrix();
            mm.setValues(mat);
            float[] chk = new float[9];
            mm.getValues(chk);
            if (chk[Matrix.MSCALE_X] < 0.2f || chk[Matrix.MSCALE_X] > 30f) {
                m.reset();          // 存档矩阵不可信，回到 100%
            } else {
                m.set(mm);
            }
            for (int L = 0; L < layers.size(); L++) layers.get(L).clear();
            undone.clear();
            clearedBackup.clear();
            int n;
            if (ver >= 4) {
                int ln = in.readInt();
                curLayer = Math.max(0, Math.min(layers.size() - 1, in.readInt()));
                for (int L = 0; L < ln && L < layers.size(); L++) {
                    layerOn[L] = in.readBoolean();
                    int cnt = in.readInt();
                    for (int i = 0; i < cnt; i++) {
                        Stroke st = new Stroke(in.readInt(), in.readFloat(), in.readBoolean());
                        st.kind = in.readInt(); st.brush = in.readInt();
                        st.alpha = in.readInt(); st.sym = in.readInt();
                        String tx = in.readUTF(); st.text = tx.length() == 0 ? null : tx;
                        int k2 = in.readInt();
                        for (int j = 0; j < k2; j++) st.add(in.readFloat(), in.readFloat());
                        layers.get(L).add(st);
                    }
                }
                strokes = layers.get(curLayer);
                notifyStrokes(); notifyZoom(); invalidate();
                return;
            }
            n = in.readInt();
            strokes.clear();
            for (int i = 0; i < n; i++) {
                int col = in.readInt();
                float w = in.readFloat();
                boolean er = in.readBoolean();
                Stroke s = new Stroke(col, w, er);
                if (ver >= 3) {
                    s.kind = in.readInt();
                    s.brush = in.readInt();
                    s.alpha = in.readInt();
                    s.sym = in.readInt();
                    s.text = in.readUTF();
                    if (s.text.length() == 0) s.text = null;
                }
                int k = in.readInt();
                for (int j = 0; j < k; j++) {
                    float x = in.readFloat();
                    float y = in.readFloat();
                    s.add(x, y);
                }
                strokes.add(s);
            }
            notifyStrokes();
            notifyZoom();
            invalidate();
        } catch (Exception ignored) {
            strokes.clear();
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) {}
        }
    }
}
