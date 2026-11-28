package com.dsh.inkcanvas;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 图片录制：按固定间隔把画布导成 PNG 序列，可直接合成视频。 */
public class FrameRec {

    public static boolean on = false;
    private static Handler h;
    private static Runnable task;
    private static File runDir;
    private static int n = 0;
    private static int everyMs = 1200;
    private static int maxW = 1080;
    private static int maxFrames = 400;
    private static CanvasView cv;

    public static File root(Context c) {
        File d = new File(c.getFilesDir(), "frames");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String start(Context c, CanvasView canvas, int every, int width, int max) {
        if (on) return "err:already";
        cv = canvas;
        everyMs = Math.max(200, every);
        maxW = Math.max(240, width);
        maxFrames = Math.max(4, max);
        n = 0;
        runDir = new File(root(c), new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()));
        if (!runDir.exists()) runDir.mkdirs();
        on = true;
        h = new Handler(Looper.getMainLooper());
        task = new Runnable() {
            @Override public void run() {
                if (!on) return;
                grab();
                if (on && n < maxFrames) h.postDelayed(this, everyMs);
                else on = false;
            }
        };
        h.post(task);
        return "frames/" + runDir.getName();
    }

    private static void grab() {
        if (cv == null) { on = false; return; }
        Bitmap b = null, s = null;
        try {
            b = cv.exportBitmap();
            if (b == null) return;
            float k = b.getWidth() > maxW ? (float) maxW / b.getWidth() : 1f;
            if (k < 1f) {
                s = Bitmap.createScaledBitmap(b, Math.max(1, (int) (b.getWidth() * k)),
                        Math.max(1, (int) (b.getHeight() * k)), true);
            } else s = b;
            File f = new File(runDir, String.format(Locale.US, "f_%04d.png", n));
            FileOutputStream fo = new FileOutputStream(f);
            s.compress(Bitmap.CompressFormat.PNG, 100, fo);
            fo.close();
            n++;
        } catch (Throwable t) {
            // 单帧失败不影响后续
        } finally {
            if (s != null && s != b) s.recycle();
            if (b != null) b.recycle();
        }
    }

    public static String stop() {
        on = false;
        if (h != null) { h.removeCallbacksAndMessages(null); h = null; }
        return runDir == null ? "" : "frames/" + runDir.getName() + ":" + n;
    }

    public static int count() { return n; }
    public static boolean isOn() { return on; }
    public static String runId() { return runDir == null ? "" : runDir.getName(); }

    public static File findRun(Context c, String id) {
        String s = id == null ? "" : id.replace("..", "").replace("/", "");
        if (s.startsWith("frames")) s = s.substring(6);
        if (s.startsWith("/")) s = s.substring(1);
        File d = new File(root(c), s);
        return d.isDirectory() ? d : null;
    }

    public static String listJson(Context c) {
        File[] ds = root(c).listFiles();
        if (ds == null) return "[]";
        Arrays.sort(ds, new Comparator<File>() {
            public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (File d : ds) {
            if (!d.isDirectory()) continue;
            String[] fs = d.list();
            if (fs == null || fs.length == 0) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"id\":\"").append(d.getName()).append("\",\"frames\":").append(fs.length)
              .append(",\"ts\":").append(d.lastModified()).append('}');
        }
        return sb.append(']').toString();
    }

    /** 打包一个 run 成 zip，返回字节 */
    public static byte[] zip(Context c, String id) {
        File d = findRun(c, id);
        if (d == null) return null;
        File z = new File(root(c), d.getName() + ".zip");
        try {
            ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(z));
            File[] fs = d.listFiles();
            if (fs != null) {
                Arrays.sort(fs, new Comparator<File>() {
                    public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
                });
                byte[] buf = new byte[1 << 15];
                for (File f : fs) {
                    if (!f.isFile()) continue;
                    zo.putNextEntry(new ZipEntry(f.getName()));
                    java.io.FileInputStream in = new java.io.FileInputStream(f);
                    int r;
                    while ((r = in.read(buf)) > 0) zo.write(buf, 0, r);
                    in.close();
                    zo.closeEntry();
                }
            }
            zo.close();
            byte[] out = new byte[(int) z.length()];
            java.io.FileInputStream in2 = new java.io.FileInputStream(z);
            int off = 0, r2;
            while (off < out.length && (r2 = in2.read(out, off, out.length - off)) > 0) off += r2;
            in2.close();
            z.delete();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }
}
