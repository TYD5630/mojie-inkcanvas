package com.dsh.inkcanvas.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * 24×24 网格手绘图标（Path），不依赖任何位图资源，任意 dpi 都锐利。
 * 调用方式：Icons.draw(canvas, Icons.PEN, left, top, size, color, 2f, 255)
 */
public final class Icons {

    private Icons() { }

    public static final int PEN = 0, LINE = 1, RECT = 2, OVAL = 3, TEXT = 4,
            ERASER = 5, MOVE = 6, UNDO = 7, REDO = 8, LAYERS = 9, EXPORT = 10,
            MENU = 11, MORE = 12, BRUSH = 13, ROTATE = 14, BOARD = 15, RESET = 16,
            SAVE = 17, FOLDER = 18, REC = 19, PLAY = 20, FRAME = 21, TRASH = 22,
            CLOSE = 23, CHECK = 24, GRID = 25, SYM = 26, ALPHA = 27,
            CHEV_DOWN = 28, CHEV_UP = 29, PLUS = 30, WIDTH = 31,
            EYE = 32, EYE_OFF = 33, PALETTE = 34, STOP = 35,
            SOFT = 36, NEON = 37, CHISEL = 38, WATER = 39, SPRAY = 40;

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PA = new Path();
    private static final RectF R = new RectF();

    public static void draw(Canvas c, int kind, float left, float top, float size,
                            int color, float sw, int alpha) {
        if (size <= 0) return;
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeJoin(Paint.Join.ROUND);
        P.setStrokeWidth(sw);
        P.setColor(color);
        P.setAlpha(alpha);
        PA.reset();

        float u = size / 24f;
        c.save();
        c.translate(left, top);
        c.scale(u, u);

        boolean mirror = (kind == REDO || kind == CHEV_UP);
        if (kind == REDO) kind = UNDO;
        else if (kind == CHEV_UP) kind = CHEV_DOWN;
        if (mirror) {
            c.save();
            c.translate(24f, kind == CHEV_DOWN ? 24f : 0f);
            c.scale(-1f, kind == CHEV_DOWN ? -1f : 1f);
        }

        switch (kind) {
            case PEN:
                PA.moveTo(4f, 20f); PA.lineTo(5.6f, 14.4f); PA.lineTo(15.6f, 4.4f);
                PA.lineTo(19.6f, 8.4f); PA.lineTo(9.6f, 18.4f); PA.close();
                PA.moveTo(5.6f, 14.4f); PA.lineTo(9.6f, 18.4f);
                c.drawPath(PA, P);
                break;
            case LINE:
                c.drawLine(5f, 19f, 19f, 5f, P);
                dot(c, 5f, 19f, 2.1f);
                dot(c, 19f, 5f, 2.1f);
                break;
            case RECT:
                R.set(4f, 6f, 20f, 18f);
                c.drawRoundRect(R, 2.4f, 2.4f, P);
                break;
            case OVAL:
                R.set(4f, 6f, 20f, 18f);
                c.drawOval(R, P);
                break;
            case TEXT:
                c.drawLine(6f, 7f, 18f, 7f, P);
                c.drawLine(12f, 7f, 12f, 19f, P);
                break;
            case ERASER:
                PA.moveTo(6f, 16f); PA.lineTo(13.2f, 6.6f); PA.lineTo(20f, 12f);
                PA.lineTo(12.8f, 20f); PA.close();
                c.drawPath(PA, P);
                c.drawLine(9.6f, 11.2f, 16.4f, 16.6f, P);
                break;
            case MOVE:
                c.drawLine(12f, 4f, 12f, 20f, P);
                c.drawLine(4f, 12f, 20f, 12f, P);
                PA.moveTo(9f, 7f); PA.lineTo(12f, 4f); PA.lineTo(15f, 7f);
                PA.moveTo(9f, 17f); PA.lineTo(12f, 20f); PA.lineTo(15f, 17f);
                PA.moveTo(7f, 9f); PA.lineTo(4f, 12f); PA.lineTo(7f, 15f);
                PA.moveTo(17f, 9f); PA.lineTo(20f, 12f); PA.lineTo(17f, 15f);
                c.drawPath(PA, P);
                break;
            case UNDO:
                PA.moveTo(10f, 6f); PA.lineTo(5f, 11f); PA.lineTo(10f, 16f);
                PA.moveTo(5f, 11f); PA.lineTo(14.5f, 11f);
                PA.quadTo(20f, 11f, 20f, 15.5f); PA.quadTo(20f, 20f, 15f, 20f);
                c.drawPath(PA, P);
                break;
            case LAYERS:
                PA.moveTo(12f, 3.5f); PA.lineTo(20f, 7.5f); PA.lineTo(12f, 11.5f);
                PA.lineTo(4f, 7.5f); PA.close();
                PA.moveTo(4f, 12f); PA.lineTo(12f, 16f); PA.lineTo(20f, 12f);
                PA.moveTo(4f, 16.5f); PA.lineTo(12f, 20.5f); PA.lineTo(20f, 16.5f);
                c.drawPath(PA, P);
                break;
            case EXPORT:
                c.drawLine(12f, 3.5f, 12f, 14.5f, P);
                PA.moveTo(8f, 10.5f); PA.lineTo(12f, 14.5f); PA.lineTo(16f, 10.5f);
                PA.moveTo(4f, 16.5f); PA.lineTo(4f, 19.5f); PA.lineTo(20f, 19.5f);
                PA.lineTo(20f, 16.5f);
                c.drawPath(PA, P);
                break;
            case MENU:
                c.drawLine(4f, 7f, 20f, 7f, P);
                c.drawLine(4f, 12f, 20f, 12f, P);
                c.drawLine(4f, 17f, 20f, 17f, P);
                break;
            case MORE:
                dot(c, 6f, 12f, 1.7f);
                dot(c, 12f, 12f, 1.7f);
                dot(c, 18f, 12f, 1.7f);
                break;
            case BRUSH:
                PA.moveTo(3.5f, 20.5f);
                PA.cubicTo(5.5f, 14.5f, 9.5f, 12.5f, 11.5f, 10.5f);
                PA.lineTo(13.5f, 12.5f);
                PA.cubicTo(11.5f, 14.5f, 9.5f, 18.5f, 3.5f, 20.5f);
                PA.close();
                PA.moveTo(12.6f, 9.4f); PA.lineTo(19f, 3.5f);
                c.drawPath(PA, P);
                break;
            case ROTATE:
                R.set(5f, 5f, 19f, 19f);
                c.drawArc(R, -55f, 285f, false, P);
                PA.moveTo(14.5f, 3.6f); PA.lineTo(18.9f, 6.2f); PA.lineTo(15.4f, 9.6f);
                c.drawPath(PA, P);
                break;
            case BOARD:
                R.set(4f, 5f, 20f, 19f);
                c.drawRoundRect(R, 2f, 2f, P);
                c.drawLine(9.5f, 5f, 9.5f, 19f, P);
                c.drawLine(4f, 14f, 20f, 14f, P);
                break;
            case RESET:
                R.set(7f, 7f, 17f, 17f);
                c.drawCircle(12f, 12f, 3.4f, P);
                c.drawLine(12f, 3f, 12f, 6.4f, P);
                c.drawLine(12f, 17.6f, 12f, 21f, P);
                c.drawLine(3f, 12f, 6.4f, 12f, P);
                c.drawLine(17.6f, 12f, 21f, 12f, P);
                break;
            case SAVE:
                PA.moveTo(4f, 5.5f); PA.lineTo(17f, 5.5f); PA.lineTo(20f, 8.5f);
                PA.lineTo(20f, 19f); PA.lineTo(4f, 19f); PA.close();
                PA.moveTo(8f, 5.5f); PA.lineTo(8f, 10f); PA.lineTo(15f, 10f);
                PA.lineTo(15f, 5.5f);
                c.drawPath(PA, P);
                R.set(7.5f, 13f, 16.5f, 19f);
                c.drawRoundRect(R, 1.4f, 1.4f, P);
                break;
            case FOLDER:
                PA.moveTo(4f, 7f); PA.lineTo(9.5f, 7f); PA.lineTo(11f, 9f);
                PA.lineTo(20f, 9f); PA.lineTo(20f, 18.5f); PA.lineTo(4f, 18.5f);
                PA.close();
                c.drawPath(PA, P);
                break;
            case REC:
                fillDot(c, 12f, 12f, 5.2f);
                break;
            case STOP:
                fillRect(c, 7.5f, 7.5f, 16.5f, 16.5f, 2f);
                break;
            case PLAY:
                PA.moveTo(8.5f, 5f); PA.lineTo(18.5f, 12f); PA.lineTo(8.5f, 19f);
                PA.close();
                P.setStyle(Paint.Style.FILL);
                c.drawPath(PA, P);
                P.setStyle(Paint.Style.STROKE);
                break;
            case FRAME:
                R.set(4f, 6f, 20f, 18f);
                c.drawRoundRect(R, 2f, 2f, P);
                c.drawLine(8f, 6f, 8f, 18f, P);
                c.drawLine(16f, 6f, 16f, 18f, P);
                c.drawLine(4f, 12f, 20f, 12f, P);
                break;
            case TRASH:
                c.drawLine(3.5f, 7f, 20.5f, 7f, P);
                PA.moveTo(9f, 7f); PA.lineTo(9f, 4.5f); PA.lineTo(15f, 4.5f);
                PA.lineTo(15f, 7f);
                PA.moveTo(6f, 7f); PA.lineTo(7f, 20f); PA.lineTo(17f, 20f);
                PA.lineTo(18f, 7f);
                c.drawPath(PA, P);
                break;
            case CLOSE:
                c.drawLine(6f, 6f, 18f, 18f, P);
                c.drawLine(18f, 6f, 6f, 18f, P);
                break;
            case CHECK:
                PA.moveTo(5f, 13f); PA.lineTo(10f, 18f); PA.lineTo(19f, 6f);
                c.drawPath(PA, P);
                break;
            case GRID:
                R.set(4f, 4f, 20f, 20f);
                c.drawRoundRect(R, 2f, 2f, P);
                c.drawLine(12f, 4f, 12f, 20f, P);
                c.drawLine(4f, 12f, 20f, 12f, P);
                break;
            case SYM:
                c.drawLine(12f, 3f, 12f, 7f, P);
                c.drawLine(12f, 10f, 12f, 14f, P);
                c.drawLine(12f, 17f, 12f, 21f, P);
                PA.moveTo(9f, 7f); PA.lineTo(3f, 12f); PA.lineTo(9f, 17f);
                PA.moveTo(15f, 7f); PA.lineTo(21f, 12f); PA.lineTo(15f, 17f);
                c.drawPath(PA, P);
                break;
            case ALPHA:
                R.set(4f, 4f, 20f, 20f);
                c.drawCircle(12f, 12f, 8f, P);
                PA.addArc(R, 90f, 180f);
                PA.close();
                P.setStyle(Paint.Style.FILL);
                c.drawPath(PA, P);
                P.setStyle(Paint.Style.STROKE);
                break;
            case CHEV_DOWN:
                PA.moveTo(7f, 10f); PA.lineTo(12f, 15f); PA.lineTo(17f, 10f);
                c.drawPath(PA, P);
                break;
            case PLUS:
                c.drawLine(12f, 5f, 12f, 19f, P);
                c.drawLine(5f, 12f, 19f, 12f, P);
                break;
            case WIDTH:
                c.drawLine(4f, 7f, 20f, 7f, thinPaint(1.4f));
                c.drawLine(4f, 12f, 20f, 12f, thinPaint(2.6f));
                c.drawLine(4f, 17f, 20f, 17f, thinPaint(4f));
                break;
            case EYE:
                PA.moveTo(3f, 12f);
                PA.quadTo(8f, 5.5f, 12f, 5.5f);
                PA.quadTo(16f, 5.5f, 21f, 12f);
                PA.quadTo(16f, 18.5f, 12f, 18.5f);
                PA.quadTo(8f, 18.5f, 3f, 12f);
                PA.close();
                c.drawPath(PA, P);
                c.drawCircle(12f, 12f, 2.6f, P);
                break;
            case EYE_OFF:
                PA.moveTo(3f, 12f);
                PA.quadTo(8f, 5.5f, 12f, 5.5f);
                PA.quadTo(16f, 5.5f, 21f, 12f);
                PA.quadTo(16f, 18.5f, 12f, 18.5f);
                PA.quadTo(8f, 18.5f, 3f, 12f);
                PA.close();
                c.drawPath(PA, P);
                c.drawLine(4.5f, 19.5f, 19.5f, 4.5f, P);
                break;
            case PALETTE:
                c.drawCircle(12f, 12f, 8f, P);
                dot(c, 12f, 12f, 2.4f);
                dot(c, 8f, 9f, 1.5f);
                dot(c, 16f, 9f, 1.5f);
                break;
            case SOFT:
                c.drawCircle(12f, 12f, 6.4f, P);
                P.setAlpha((int) (P.getAlpha() * 0.45f));
                c.drawCircle(12f, 12f, 9.4f, P);
                P.setAlpha(255);
                break;
            case NEON:
                PA.moveTo(4f, 15f); PA.lineTo(8.5f, 15f); PA.lineTo(11f, 7.5f);
                PA.lineTo(13.5f, 16.5f); PA.lineTo(16f, 11f); PA.lineTo(20f, 11f);
                c.drawPath(PA, P);
                break;
            case CHISEL:
                PA.moveTo(5f, 18.5f); PA.lineTo(9.5f, 4.5f); PA.lineTo(14.5f, 6.5f);
                PA.lineTo(10f, 20.5f); PA.close();
                c.drawPath(PA, P);
                c.drawLine(8.6f, 15.5f, 13.2f, 17.2f, P);
                break;
            case WATER:
                PA.moveTo(12f, 3.5f);
                PA.cubicTo(12f, 3.5f, 5.5f, 11f, 5.5f, 15f);
                PA.cubicTo(5.5f, 18.6f, 8.4f, 21f, 12f, 21f);
                PA.cubicTo(15.6f, 21f, 18.5f, 18.6f, 18.5f, 15f);
                PA.cubicTo(18.5f, 11f, 12f, 3.5f, 12f, 3.5f);
                PA.close();
                c.drawPath(PA, P);
                break;
            case SPRAY:
                dot(c, 17f, 7f, 1.1f);
                dot(c, 20f, 10f, 1.0f);
                dot(c, 16.5f, 12f, 1.0f);
                dot(c, 19.5f, 14f, 0.9f);
                dot(c, 17.5f, 16.5f, 0.9f);
                PA.moveTo(4.5f, 9f); PA.lineTo(12f, 12f); PA.lineTo(4.5f, 15f);
                PA.close();
                c.drawPath(PA, P);
                break;
            default:
                break;
        }

        if (mirror) c.restore();
        c.restore();
    }

    private static Paint thinPaint(float w) {
        P.setStrokeWidth(w);
        return P;
    }

    private static void dot(Canvas c, float x, float y, float r) {
        float w = P.getStrokeWidth();
        Paint.Style st = P.getStyle();
        P.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y, r, P);
        P.setStyle(st);
        P.setStrokeWidth(w);
    }

    private static void fillDot(Canvas c, float x, float y, float r) {
        Paint.Style st = P.getStyle();
        P.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y, r, P);
        P.setStyle(st);
    }

    private static void fillRect(Canvas c, float l, float t, float r, float b, float rad) {
        Paint.Style st = P.getStyle();
        P.setStyle(Paint.Style.FILL);
        R.set(l, t, r, b);
        c.drawRoundRect(R, rad, rad, P);
        P.setStyle(st);
    }
}
