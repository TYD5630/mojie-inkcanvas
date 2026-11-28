package com.dsh.inkcanvas;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Toast;

import com.dsh.inkcanvas.ui.Chrome;
import com.dsh.inkcanvas.ui.Sheets;
import com.dsh.inkcanvas.ui.SheetLayer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 4.0 界面：全屏纸张 + 顶部条 + 左侧工具轨 + 底部 dock + 抽屉面板。
 * 业务（存稿 / 导出 / 录制 / HTTP / 广播）沿用 3.6。
 */
public class MainActivity extends Activity implements CanvasView.Listener, Chrome.Listener {

    /** 广播通道用：当前前台实例 */
    public static MainActivity current;
    /** App 不在前台时排队的命令 */
    public static Intent pendingCmd;

    public CanvasView canvas;
    public Chrome chrome;
    public SheetLayer sheets;

    private File stateFile;
    private HttpApi api;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        canvas = (CanvasView) findViewById(R.id.canvas);
        chrome = (Chrome) findViewById(R.id.chrome);
        sheets = (SheetLayer) findViewById(R.id.sheets);
        prefs = getSharedPreferences("mojie", MODE_PRIVATE);

        setupWindow();

        chrome.setListener(this);
        canvas.setListener(this);

        final View root = findViewById(R.id.root);
        if (root != null) {
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                    int top = in.getSystemWindowInsetTop();
                    int bottom = in.getSystemWindowInsetBottom();
                    chrome.setInsets(top, bottom);
                    sheets.setInsets(top, bottom);
                    return in;
                }
            });
        }

        stateFile = new File(getFilesDir(), "canvas_state.dat");
        canvas.loadState(stateFile);

        chrome.setRailCollapsed(false, false);   // 工具轨始终以展开态启动，避免状态漂移
        chrome.setTool(canvas.getTool());
        chrome.setColor(canvas.getColor());
        chrome.setWidth(canvas.getBrushWidth());
        chrome.setRec(recMode());
        applyPaper(canvas.getPaper());
        syncAll();

        current = this;
        api = new HttpApi(this);
        api.start();
    }

    /* ---------------- 窗口：全屏纸张 ---------------- */

    private void setupWindow() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 21) {
            w.setStatusBarColor(Color.TRANSPARENT);
        }
        applySystemUi(canvas != null && canvas.getPaper() == 3);
    }

    private void applySystemUi(boolean dark) {
        int vis = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (!dark) vis |= 0x00002000;          // SYSTEM_UI_FLAG_LIGHT_STATUS_BAR (API 23)
        getWindow().getDecorView().setSystemUiVisibility(vis);
    }

    /** 纸张 → 画布 + chrome 反色 + 导航栏，唯一入口 */
    public void applyPaper(int p) {
        canvas.setPaper(p);
        boolean dark = p == 3;
        chrome.applyDark(dark);
        applySystemUi(dark);
        getWindow().setNavigationBarColor(
                p == 1 ? 0xFFF3EAD6 : dark ? 0xFF262A2E : 0xFFFAF9F6);
    }

    /* ---------------- 生命周期 ---------------- */

    @Override
    protected void onResume() {
        super.onResume();
        current = this;
        if (pendingCmd != null) {
            Intent i = pendingCmd;
            pendingCmd = null;
            runCommand(i);
        }
        if (api != null) api.start();
        syncAll();
    }

    @Override
    protected void onPause() {
        super.onPause();
        canvas.saveState(stateFile);
    }

    @Override
    protected void onDestroy() {
        if (api != null) api.stop();
        if (current == this) current = null;
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (sheets != null && sheets.isOpen()) {
            sheets.dismiss();
            return;
        }
        super.onBackPressed();
    }

    /* ---------------- Chrome.Listener ---------------- */

    public void onMenu() { Sheets.menu(this); }

    public void onLayers() { Sheets.layers(this); }

    public void onTool(int tool) {
        canvas.setTool(tool);
        sheetCloseIfOpen();
        syncAll();
    }

    public void onUndo() { canvas.undo(); syncAll(); }

    public void onRedo() { canvas.redo(); syncAll(); }

    public void onColor() { Sheets.color(this); }

    public void onBrush() { Sheets.brush(this); }

    public void onExport() { exportPng(); }

    public void onWidth(float w) {
        canvas.setWidth(w);
        chrome.setWidth(canvas.getBrushWidth());
    }

    public void onStatusTap() {
        canvas.resetView();
        toast("视图已复位 · 100%");
    }

    public void onStatusLong() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("mojie-state", stateJson()));
            toast("状态 JSON 已复制");
        }
    }

    public void onRailToggle(boolean collapsed) {
        android.util.Log.d("MoJie", "rail collapsed=" + collapsed);
    }

    /* ---------------- CanvasView.Listener ---------------- */

    @Override
    public void onNeedText(float wx, float wy) {
        Sheets.text(this, wx, wy);
    }

    public void onStrokesChanged(boolean canUndo, boolean canRedo) {
        chrome.setUndoEnabled(canUndo);
        chrome.setRedoEnabled(canRedo);
        chrome.setExportEnabled(canvas.strokeCount() > 0);
    }

    @Override
    public void onZoomChanged(float scalePercent) {
        chrome.setZoom(Math.round(scalePercent));
    }

    /* ---------------- 供 Sheets 调用 ---------------- */

    public void setColorInt(int c) {
        canvas.setColor(c);
        if (canvas.getTool() == 5) canvas.setTool(0);
        syncAll();
    }

    public void setWidthF(float w) {
        canvas.setWidth(w);
        chrome.setWidth(canvas.getBrushWidth());
    }

    public void setAlphaVal(int a) { canvas.setAlpha(a); }

    public void setSymIdx(int s) { canvas.setSym(s); }

    public void setBrushIdx(int b) { canvas.setBrush(b); }

    public void setLayerIdx(int i) {
        canvas.setLayer(i);
        syncAll();
    }

    public void setLayerVisible(int i, boolean on) {
        if (canvas.isLayerVisible(i) != on) canvas.toggleLayerVisible(i);
        syncAll();
    }

    public void setPaperIdx(int p) {
        applyPaper(p);
        syncAll();
    }

    public void setGrid(boolean on) { canvas.setShowGrid(on); }

    public void rotateView() {
        canvas.rotate90();
        toast("已旋转 90°");
        syncAll();
    }

    public void resetView() {
        canvas.resetView();
        toast("视图已复位 · 100%");
        syncAll();
    }

    public void confirmClear() {
        Sheets.confirm(this, "清空画布", "当前所有笔画会被移除，可以用撤销找回。", new Runnable() {
            public void run() {
                canvas.clear();
                syncAll();
                toast("已清空（可撤销恢复）");
            }
        });
    }

    public void confirm(String title, String msg, final Runnable ok) {
        Sheets.confirm(this, title, msg, ok);
    }

    public void openBoardSheet() { Sheets.board(this); }

    /** API 外网开关（会重绑端口） */
    public void setLanEnabled(boolean on) {
        if (on && (HttpApi.token == null || HttpApi.token.length() == 0)) {
            // 首次开放外网时自动上锁：没有令牌的局域网等于谁都能画
            String t = Long.toHexString(new java.util.Random().nextLong()).substring(0, 10);
            setApiToken(t);
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("mojie-token", t));
            } catch (Throwable ignored) { }
            toast("已开放局域网访问，自动生成令牌并复制：" + t);
        } else {
            toast(on ? "同 WiFi 的设备可以连了" : "已限制为仅本机");
        }
        if (api != null) api.setLan(on);
    }

    /** 换监听端口（会重绑） */
    public void setApiPort(int p) {
        if (p < 1024 || p > 65535) { toast("端口范围 1024–65535"); return; }
        HttpApi.PORT = p;
        prefs.edit().putInt("port", p).apply();
        if (api != null) api.rebind();
        toast("端口已切到 " + p);
    }

    /** 设置访问令牌；传空串即清除 */
    public void setApiToken(String t) {
        HttpApi.token = t == null ? "" : t.trim();
        prefs.edit().putString("token", HttpApi.token).apply();
        toast(HttpApi.token.length() == 0 ? "令牌已清除" : "令牌已设置");
    }

    /** 广播 / 自动化通道打开的抽屉：menu brush color layers board works recs close */
    public void openSheet(String name) {
        if (name == null) return;
        sheets.opened = name;
        if ("menu".equals(name)) Sheets.menu(this);
        else if ("brush".equals(name)) Sheets.brush(this);
        else if ("color".equals(name)) Sheets.color(this);
        else if ("layers".equals(name)) Sheets.layers(this);
        else if ("board".equals(name)) Sheets.board(this);
        else if ("works".equals(name)) Sheets.works(this);
        else if ("recs".equals(name)) Sheets.recs(this);
    else if ("conn".equals(name)) Sheets.conn(this);
        else if ("close".equals(name)) sheets.dismiss();
        android.util.Log.d("MoJie", "openSheet " + name);
    }

    public void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void sheetCloseIfOpen() {
        if (sheets != null && sheets.isOpen()) sheets.dismiss();
    }

    private int recMode() {
        if (Recorder.on) return 1;
        if (FrameRec.isOn()) return 2;
        return 0;
    }

    public void syncAll() {
        chrome.setTool(canvas.getTool());
        chrome.setColor(canvas.getColor());
        chrome.setWidth(canvas.getBrushWidth());
        chrome.setLayer(canvas.getLayer(), canvas.layerCount(),
                canvas.isLayerVisible(canvas.getLayer()));
        chrome.setZoom(Math.round(canvas.getScale() * 100));
        chrome.setUndoEnabled(canvas.canUndo());
        chrome.setRedoEnabled(canvas.canRedo());
        chrome.setExportEnabled(canvas.strokeCount() > 0);
        chrome.setRec(recMode());
    }

    /* ---------------- 存稿 / 画稿 / 录制 ---------------- */

    public void promptSaveWork() {
        if (canvas.strokeCount() == 0) { toast("画布是空的"); return; }
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setHint("画稿名字");
        et.setText(new SimpleDateFormat("MMdd_HHmm", Locale.US).format(new Date()));
        new android.app.AlertDialog.Builder(this)
                .setTitle("存画稿")
                .setView(et)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String r = WorkStore.save(MainActivity.this, canvas, et.getText().toString());
                        toast(r.startsWith("err:") ? "存稿失败 " + r : "已存稿 " + r);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    public void showWorks() {
        Sheets.works(this);
    }

    public void showRecs() {
        Sheets.recs(this);
    }

    public void playRec(File f) {
        final java.util.ArrayList<CanvasView.Stroke> list = new java.util.ArrayList<CanvasView.Stroke>();
        final java.util.ArrayList<Long> ts = new java.util.ArrayList<Long>();
        if (!Recorder.load(this, f.getName(), list, ts) || list.isEmpty()) {
            toast("读取失败");
            return;
        }
        sheets.dismiss();
        long dur = ts.get(ts.size() - 1);
        float sp = dur > 60000 ? 6f : (dur > 20000 ? 3f : 1f);
        canvas.startPlayback(list, ts, sp);
        toast("回放 " + list.size() + " 笔 · 速度 " + sp + "x");
    }

    public void toggleRecord() {
        if (Recorder.on) {
            Recorder.stop();
            String p = Recorder.save(this, null);
            toast(p.startsWith("err") ? "保存失败：" + p : "已保存录制 · " + Recorder.count() + " 笔");
        } else {
            Recorder.start();
            toast("开始录制，再点一次结束");
        }
        chrome.setRec(recMode());
    }

    public void toggleFrameRec() {
        if (FrameRec.isOn()) {
            FrameRec.stop();
            toast("图片录制已停：" + FrameRec.count() + " 帧");
        } else {
            String r = FrameRec.start(this, canvas, 1200, 1080, 400);
            toast(r.startsWith("err") ? r : "开始图片录制（1.2 秒一帧），再点停止");
        }
        chrome.setRec(recMode());
    }

    /* ---------------- 导出 ---------------- */

    public String savePngBitmap(Bitmap bmp, String tag) {
        if (bmp == null) return "err:null";
        String name = "InkCanvas_" + tag + "_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/InkCanvas");
                Uri uri = getContentResolver()
                        .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return "err:mediastore-insert-null";
                OutputStream os = getContentResolver().openOutputStream(uri);
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
                os.flush();
                os.close();
                return "Pictures/InkCanvas/" + name;
            } else {
                File dir = new File(getExternalFilesDir(null), "exports");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, name);
                FileOutputStream fo = new FileOutputStream(f);
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fo);
                fo.close();
                return f.getAbsolutePath();
            }
        } catch (Exception e) {
            return "err:" + e.getClass().getSimpleName();
        } finally {
            bmp.recycle();
        }
    }

    public String exportPng() {
        Bitmap bmp = canvas.exportBitmap();
        if (bmp == null) {
            toast("画布还是空的");
            return "err:empty";
        }
        String name = "InkCanvas_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/InkCanvas");
                Uri uri = getContentResolver()
                        .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) {
                    toast("导出失败：无法创建相册条目");
                    return "err:mediastore-insert-null";
                }
                OutputStream os = getContentResolver().openOutputStream(uri);
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
                os.flush();
                os.close();
                toast("已导出到相册 Pictures/InkCanvas/\n" + name);
                return "Pictures/InkCanvas/" + name;
            } else {
                File dir = new File(getExternalFilesDir(null), "exports");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, name);
                FileOutputStream fo = new FileOutputStream(f);
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fo);
                fo.close();
                toast("已导出 " + f.getAbsolutePath());
                return f.getAbsolutePath();
            }
        } catch (Exception e) {
            toast("导出失败: " + e.getClass().getSimpleName());
            return "err:" + e.getClass().getSimpleName() + ":" + e.getMessage();
        } finally {
            bmp.recycle();
        }
    }

    /* ---------------- 状态 / 广播 ---------------- */

    public String stateJson() {
        int n = canvas.strokeCount();
        return "{\"ok\":true,\"strokes\":" + n
                + ",\"zoom\":" + String.format(Locale.US, "%.3f", canvas.getScale())
                + ",\"color\":\"" + String.format("#%06X", canvas.getColor() & 0xFFFFFF) + "\""
                + ",\"width\":" + String.format(Locale.US, "%.1f", canvas.getBrushWidth())
                + ",\"eraser\":" + canvas.isEraser()
                + ",\"pan\":" + canvas.isPanMode()
                + ",\"canUndo\":" + canvas.canUndo()
                + ",\"canRedo\":" + canvas.canRedo()
                + ",\"tool\":" + canvas.getTool()
                + ",\"paper\":" + canvas.getPaper()
                + ",\"grid\":" + canvas.isShowGrid()
                + ",\"brush\":" + canvas.getBrush()
                + ",\"sym\":" + canvas.getSym()
                + ",\"alpha\":" + canvas.getAlphaValue()
                + ",\"layer\":" + canvas.getLayer()
                + ",\"sheet\":\"" + (sheets == null || sheets.opened == null ? "" : sheets.opened) + "\"}";
    }

    public void saveNow() {
        canvas.saveState(stateFile);
    }

    public void runCommand(Intent i) {
        String cmd = i.getStringExtra("cmd");
        if (cmd == null) return;
        String color = i.getStringExtra("color");
        String width = i.getStringExtra("width");
        String pts = i.getStringExtra("pts");
        if (color != null) {
            canvas.setColor(0xFF000000 | HttpApi.parseHex(color));
            canvas.setEraser(false);
        }
        if (width != null) canvas.setWidth(HttpApi.fl(width, 6));
        if ("stroke".equals(cmd) && pts != null) {
            canvas.drawPolyline(pts);
        } else if ("line".equals(cmd)) {
            canvas.drawPolyline(HttpApi.fl(i.getStringExtra("x1"), 0) + ","
                    + HttpApi.fl(i.getStringExtra("y1"), 0) + ";"
                    + HttpApi.fl(i.getStringExtra("x2"), 100) + ","
                    + HttpApi.fl(i.getStringExtra("y2"), 100));
        } else if ("clear".equals(cmd)) {
            canvas.clear();
        } else if ("undo".equals(cmd)) {
            canvas.undo();
        } else if ("redo".equals(cmd)) {
            canvas.redo();
        } else if ("reset".equals(cmd)) {
            canvas.resetView();
        } else if ("save".equals(cmd)) {
            canvas.saveState(stateFile);
        } else if ("export".equals(cmd)) {
            exportPng();
        } else if ("eraser".equals(cmd)) {
            canvas.setEraser("1".equals(i.getStringExtra("on")));
        } else if ("pan".equals(cmd)) {
            canvas.setPanMode("1".equals(i.getStringExtra("on")));
        } else if ("zoom".equals(cmd)) {
            canvas.zoomTo(HttpApi.fl(i.getStringExtra("f"), 1.5f));
        } else if ("sheet".equals(cmd)) {
            openSheet(i.getStringExtra("name"));
        } else if ("paper".equals(cmd)) {
            setPaperIdx((int) HttpApi.fl(i.getStringExtra("p"), 0));
        } else if ("grid".equals(cmd)) {
            setGrid("1".equals(i.getStringExtra("on")));
        } else if ("rec".equals(cmd)) {
            boolean want = "1".equals(i.getStringExtra("on"));
            if (want != Recorder.on) toggleRecord();
        } else if ("frec".equals(cmd)) {
            boolean want = "1".equals(i.getStringExtra("on"));
            if (want != FrameRec.isOn()) toggleFrameRec();
        }
        syncAll();
    }
}
