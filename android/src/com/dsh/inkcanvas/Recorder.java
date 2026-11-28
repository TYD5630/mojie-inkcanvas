package com.dsh.inkcanvas;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/** 绘画录制：把每一笔连同时间戳存下来，可回放成“过程动画”。 */
public class Recorder {

    public static boolean on = false;
    private static long t0 = 0;
    private static final ArrayList<CanvasView.Stroke> STROKES = new ArrayList<CanvasView.Stroke>();
    private static final ArrayList<Long> TIMES = new ArrayList<Long>();

    public static void start() {
        STROKES.clear(); TIMES.clear();
        t0 = System.currentTimeMillis();
        on = true;
    }

    public static void stop() { on = false; }

    /** 每提交一笔调用一次 */
    public static void capture(CanvasView.Stroke s) {
        if (!on || s == null) return;
        STROKES.add(s);
        TIMES.add(System.currentTimeMillis() - t0);
    }

    public static int count() { return STROKES.size(); }
    public static long duration() { return TIMES.isEmpty() ? 0 : TIMES.get(TIMES.size() - 1); }

    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), "recs");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String save(Context c, String name) {
        if (STROKES.isEmpty()) return "err:empty";
        String safe = (name == null || name.trim().isEmpty())
                ? new SimpleDateFormat("MMdd_HHmm", Locale.US).format(new Date())
                : name.trim().replaceAll("[^0-9A-Za-z\\u4e00-\\u9fa5_\\-]", "");
        if (safe.isEmpty()) safe = "rec";
        String base = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + "_" + safe;
        File f = new File(dir(c), base + ".rec");
        DataOutputStream out = null;
        try {
            out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f), 1 << 16));
            out.writeInt(0x494E4B52);          // "INKR"
            out.writeInt(STROKES.size());
            for (int i = 0; i < STROKES.size(); i++) {
                CanvasView.Stroke s = STROKES.get(i);
                out.writeLong(TIMES.get(i));
                out.writeInt(s.kind); out.writeInt(s.brush); out.writeInt(s.alpha); out.writeInt(s.sym);
                out.writeInt(s.color); out.writeFloat(s.width); out.writeBoolean(s.eraser);
                out.writeUTF(s.text == null ? "" : s.text);
                int n = s.pts.size() / 2;      // 点数（pts 里是 x,y 交错的 float）
                out.writeInt(n);
                boolean hasW = s.ws != null && s.ws.size() >= n;
                out.writeBoolean(hasW);
                for (int k = 0; k < n; k++) {
                    out.writeFloat(s.pts.getF(2 * k));
                    out.writeFloat(s.pts.getF(2 * k + 1));
                    if (hasW) out.writeFloat(s.ws.getF(k));
                }
            }
            out.flush();
            return "recs/" + base + ".rec";
        } catch (Exception e) {
            return "err:io:" + e.getMessage();
        } finally {
            try { if (out != null) out.close(); } catch (Exception ignored) { }
        }
    }

    /** 读取一个录制：把笔画和时间戳填进 out/ts */
    public static boolean load(Context c, String id, ArrayList<CanvasView.Stroke> out, ArrayList<Long> ts) {
        File f = resolve(c, id);
        if (f == null || !f.exists()) return false;
        DataInputStream in = null;
        try {
            in = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 16));
            if (in.readInt() != 0x494E4B52) return false;
            int n = in.readInt();
            if (n <= 0 || n > 5000000) return false;
            for (int i = 0; i < n; i++) {
                long t = in.readLong();
                int kind = in.readInt(), brush = in.readInt(), alpha = in.readInt(), sym = in.readInt();
                int color = in.readInt(); float w = in.readFloat(); boolean er = in.readBoolean();
                String text = in.readUTF();
                int np = in.readInt();
                boolean hasW = in.readBoolean();
                CanvasView.Stroke s = new CanvasView.Stroke(color, w, er, kind, brush, alpha, sym);
                s.text = text.length() == 0 ? null : text;
                for (int k = 0; k < np; k++) {
                    float x = in.readFloat();
                    float y = in.readFloat();
                    if (hasW) { float ww = in.readFloat(); s.add(x, y, ww); }
                    else s.add(x, y);
                }
                out.add(s); ts.add(t);
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) { }
        }
    }

    public static File resolve(Context c, String id) {
        String s = id == null ? "" : id.replace("..", "").replace("/", "");
        if (!s.endsWith(".rec")) s = s + ".rec";
        return new File(dir(c), s);
    }

    public static String nameOf(File f) {
        String n = f.getName();
        if (n.endsWith(".rec")) n = n.substring(0, n.length() - 4);
        return n.replaceFirst("^\\d{8}_\\d{6}_", "");   // 去掉时间戳前缀
    }

    public static String listJson(Context c) {
        File[] fs = dir(c).listFiles();
        if (fs == null) return "[]";
        Arrays.sort(fs, new Comparator<File>() {
            public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (File f : fs) {
            if (!f.getName().endsWith(".rec")) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"id\":\"").append(f.getName().replace(".rec", ""))
              .append("\",\"name\":\"").append(nameOf(f))
              .append("\",\"kb\":").append(f.length() / 1024)
              .append(",\"ts\":").append(f.lastModified()).append('}');
        }
        return sb.append(']').toString();
    }
}
