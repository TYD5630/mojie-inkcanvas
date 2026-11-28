package com.dsh.inkcanvas;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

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
import java.util.Date;
import java.util.Locale;

/**
 * 画稿存取：把当前画布存成 .ink（二进制笔画流）+ .png 缩略图，可列出、加载、删除。
 * 目录：getFilesDir()/works/
 * 文件：<时间戳>_<安全名>.ink 与同名 .png
 */
public class WorkStore {

    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), "works");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String safe(String s) {
        if (s == null || s.trim().length() == 0) s = "画稿";
        StringBuilder b = new StringBuilder();
        for (char ch : s.trim().toCharArray()) {
            if (Character.isLetterOrDigit(ch) || ch == '-' || ch == '_' || ch > 127) b.append(ch);
            else b.append('_');
        }
        String out = b.toString();
        if (out.length() > 24) out = out.substring(0, 24);
        return out;
    }

    /** 保存画布；返回相对路径（works/xxx.ink），失败返回 err:... */
    public static String save(Context c, CanvasView cv, String name) {
        if (cv.strokeCount() == 0) return "err:empty";
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String base = ts + "_" + safe(name);
        File ink = new File(dir(c), base + ".ink");
        try {
            FileOutputStream fo = new FileOutputStream(ink);
            cv.saveTo(fo);
            fo.close();
        } catch (Exception e) {
            return "err:io:" + e.getMessage();
        }
        // 缩略图：内容包围盒等比缩到长边 320
        try {
            Bitmap full = cv.exportBitmap();
            if (full != null) {
                int w = full.getWidth(), h = full.getHeight();
                float k = 320f / Math.max(w, h);
                if (k > 1f) k = 1f;
                int tw = Math.max(1, (int) (w * k)), th = Math.max(1, (int) (h * k));
                Bitmap thumb = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
                Canvas cc = new Canvas(thumb);
                cc.drawBitmap(full, null, new android.graphics.Rect(0, 0, tw, th), new Paint(Paint.FILTER_BITMAP_FLAG));
                FileOutputStream to = new FileOutputStream(new File(dir(c), base + ".png"));
                thumb.compress(Bitmap.CompressFormat.PNG, 90, to);
                to.close();
                thumb.recycle();
                full.recycle();
            }
        } catch (Throwable ignore) { }
        return "works/" + base + ".ink";
    }

    /** 加载画稿；返回 ok 或 err:... */
    public static String load(Context c, CanvasView cv, String id) {
        File f = resolve(c, id);
        if (f == null || !f.exists()) return "err:notfound";
        try {
            FileInputStream fi = new FileInputStream(f);
            boolean ok = cv.loadFrom(fi);
            fi.close();
            return ok ? "ok" : "err:badformat";
        } catch (Exception e) {
            return "err:io:" + e.getMessage();
        }
    }

    public static boolean delete(Context c, String id) {
        File f = resolve(c, id);
        if (f == null) return false;
        boolean ok = f.delete();
        String n = f.getName();
        if (n.endsWith(".ink")) {
            new File(dir(c), n.substring(0, n.length() - 4) + ".png").delete();
        }
        return ok;
    }

    private static File resolve(Context c, String id) {
        if (id == null) return null;
        id = id.replace("..", "").replace("/", "");
        if (!id.endsWith(".ink")) id = id + ".ink";
        return new File(dir(c), id);
    }

    /** 列出所有画稿：[{id,name,ts,kb,thumb}]，按时间倒序 */
    public static String listJson(Context c) {
        File[] fs = dir(c).listFiles();
        if (fs == null) return "[]";
        Arrays.sort(fs, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        StringBuilder b = new StringBuilder("[");
        boolean first = true;
        for (File f : fs) {
            String n = f.getName();
            if (!n.endsWith(".ink")) continue;
            String base = n.substring(0, n.length() - 4);
            int us = base.indexOf('_');
            String ts = us > 0 ? base.substring(0, us) : "";
            String name = us > 0 && base.length() > us + 1 ? base.substring(us + 1) : base;
            String thumb = new File(dir(c), base + ".png").exists() ? "works/" + base + ".png" : "";
            if (!first) b.append(',');
            first = false;
            b.append("{\"id\":\"").append(base).append("\",\"name\":\"").append(name)
             .append("\",\"ts\":\"").append(ts).append("\",\"kb\":").append(f.length() / 1024)
             .append(",\"thumb\":\"").append(thumb).append("\"}");
        }
        return b.append("]").toString();
    }
}
