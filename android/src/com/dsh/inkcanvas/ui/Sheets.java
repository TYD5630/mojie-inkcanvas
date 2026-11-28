package com.dsh.inkcanvas.ui;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.dsh.inkcanvas.HttpApi;
import com.dsh.inkcanvas.MainActivity;
import com.dsh.inkcanvas.Recorder;
import com.dsh.inkcanvas.WorkStore;

import java.io.File;

/** 9 个抽屉的内容构造。样式全在 Tokens 里，布局全部按 8dp 栅格手搭。 */
public final class Sheets {

    private Sheets() { }

    public static final int[] PALETTE = {
            0xFF1A1A1A, 0xFFE53935, 0xFFFB8C00, 0xFFFFB300, 0xFF43A047,
            0xFF00897B, 0xFF1E88E5, 0xFF3949AB, 0xFF8E24AA, 0xFFD81B60,
            0xFF6D4C41, 0xFF90A4AE, 0xFF000000, 0xFF757575, 0xFFC0CA33,
            0xFF7CB342, 0xFF00ACC1, 0xFF5E35B1, 0xFFF06292, 0xFFA1887F
    };

    /* ================= 菜单 ================= */

    public static void menu(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);
        box.addView(groupLabel(c, "文件"));
        box.addView(row(c, Icons.SAVE, "存稿", "把当前画布存进画稿库", null, new View.OnClickListener() {
            public void onClick(View v) { a.sheets.dismiss(); a.promptSaveWork(); }
        }));
        box.addView(row(c, Icons.FOLDER, "画稿", "打开、删除已存画稿", null, new View.OnClickListener() {
            public void onClick(View v) { a.showWorks(); }
        }));
        box.addView(row(c, Icons.EXPORT, "导出 PNG", "存进相册 Pictures/InkCanvas", null, new View.OnClickListener() {
            public void onClick(View v) { a.sheets.dismiss(); a.exportPng(); }
        }));

        box.addView(groupLabel(c, "录制"));
        box.addView(row(c, Icons.REC, Recorder.on ? "停止录制" : "录制笔画", "记录笔顺，可原速回放", null,
                new View.OnClickListener() {
                    public void onClick(View v) { a.toggleRecord(); }
                }));
        box.addView(row(c, Icons.PLAY, "回放", "选择一段录制重播", null, new View.OnClickListener() {
            public void onClick(View v) { a.showRecs(); }
        }));
        box.addView(row(c, Icons.FRAME, "帧录", "每 1.2 秒存一帧画面", null, new View.OnClickListener() {
            public void onClick(View v) { a.toggleFrameRec(); }
        }));

        box.addView(groupLabel(c, "画布"));
        box.addView(row(c, Icons.BOARD, "画板", "纸张、网格、画布信息", null, new View.OnClickListener() {
            public void onClick(View v) { a.openBoardSheet(); }
        }));
        box.addView(row(c, Icons.ROTATE, "旋转 90°", "以视图中心旋转画布", null, new View.OnClickListener() {
            public void onClick(View v) { a.rotateView(); }
        }));
        box.addView(row(c, Icons.RESET, "复位视图", "缩放回 100%，回到原点", null, new View.OnClickListener() {
            public void onClick(View v) { a.resetView(); }
        }));
        box.addView(row(c, Icons.TRASH, "清空画布", "可撤销恢复", null, new View.OnClickListener() {
            public void onClick(View v) { a.confirmClear(); }
        }));


        box.addView(groupLabel(c, "连接"));
        box.addView(row(c, Icons.EYE, "API 连接", "地址 · 外网开关 · 令牌 · 实时推送", null,
                new View.OnClickListener() {
                    public void onClick(View v) { a.openSheet("conn"); }
                }));

        TextView foot = new TextView(c);
        foot.setText("墨界 4.0 · 画布 API 127.0.0.1:8787");
        foot.setTextSize(11f);
        foot.setTextColor(Tokens.text2());
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, Tokens.dpi(c, 6), 0, Tokens.dpi(c, 4));
        box.addView(foot);

        a.sheets.show("墨界", box);
    }

    /* ================= 笔 ================= */

    public static void brush(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);

        final StrokePreview pv = new StrokePreview(c);
        pv.set(a.canvas.getColor(), a.canvas.getBrushWidth(), a.canvas.getAlphaValue(), a.canvas.getBrush());
        GradientDrawable pg = new GradientDrawable();
        pg.setColor(Tokens.subtle());
        pg.setCornerRadius(Tokens.dp(c, 14));
        pv.setBackground(pg);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 76));
        plp.setMargins(Tokens.dpi(c, 16), Tokens.dpi(c, 2), Tokens.dpi(c, 16), Tokens.dpi(c, 8));
        box.addView(pv, plp);

        box.addView(groupLabel(c, "笔刷"));
        final String[] names = {"硬笔", "软笔", "霓虹", "铅笔", "马克", "水彩", "喷枪"};
        final int[] icons = {Icons.PEN, Icons.SOFT, Icons.NEON, Icons.PEN,
                Icons.CHISEL, Icons.WATER, Icons.SPRAY};
        LinearLayout g1 = grid(c, 4);
        LinearLayout g2 = grid(c, 4);
        final LinearLayout[] holders = new LinearLayout[7];
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            LinearLayout t = tile(c, icons[i], names[i], new View.OnClickListener() {
                public void onClick(View v) {
                    a.setBrushIdx(idx);
                    for (int k = 0; k < 7; k++) selectTile(holders[k], k == idx);
                    pv.set(a.canvas.getColor(), a.canvas.getBrushWidth(),
                            a.canvas.getAlphaValue(), a.canvas.getBrush());
                }
            });
            selectTile(t, i == a.canvas.getBrush());
            holders[i] = t;
            if (i < 4) g1.addView(t);
            else g2.addView(t);
        }
        box.addView(g1);
        View spacer = new View(c);
        spacer.setVisibility(View.INVISIBLE);
        g2.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        box.addView(g2);

        box.addView(groupLabel(c, "笔宽"));
        final TextView wv = valueLabel(c, Math.round(a.canvas.getBrushWidth()) + " px");
        box.addView(wv);
        MiniSlider ws = new MiniSlider(c).range(2, 40).step(1)
                .value(a.canvas.getBrushWidth())
                .onValue(new MiniSlider.OnValue() {
                    public void onValue(float v) {
                        a.setWidthF(v);
                        wv.setText(Math.round(v) + " px");
                        pv.set(a.canvas.getColor(), v, a.canvas.getAlphaValue(), a.canvas.getBrush());
                    }
                });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 40));
        slp.setMargins(Tokens.dpi(c, 16), 0, Tokens.dpi(c, 16), 0);
        box.addView(ws, slp);

        box.addView(groupLabel(c, "透明度"));
        final TextView av = valueLabel(c, Math.round(a.canvas.getAlphaValue() / 255f * 100f) + " %");
        box.addView(av);
        MiniSlider as = new MiniSlider(c).range(16, 255).step(1)
                .value(a.canvas.getAlphaValue())
                .onValue(new MiniSlider.OnValue() {
                    public void onValue(float v) {
                        a.setAlphaVal((int) v);
                        av.setText(Math.round(v / 255f * 100f) + " %");
                        pv.set(a.canvas.getColor(), a.canvas.getBrushWidth(), (int) v, a.canvas.getBrush());
                    }
                });
        box.addView(as, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 40)));

        box.addView(groupLabel(c, "对称"));
        LinearLayout symRow = new LinearLayout(c);
        symRow.setOrientation(LinearLayout.HORIZONTAL);
        symRow.setPadding(Tokens.dpi(c, 16), 0, Tokens.dpi(c, 16), Tokens.dpi(c, 4));
        final String[] symName = {"关", "左右", "上下", "四向"};
        final TextView[] symTags = new TextView[4];
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView t = seg(c, symName[i], i == a.canvas.getSym());
            symTags[i] = t;
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    a.setSymIdx(idx);
                    for (int k = 0; k < 4; k++) styleSeg(symTags[k], k == idx);
                }
            });
            symRow.addView(t);
        }
        box.addView(symRow);

        a.sheets.show("笔与笔刷", box);
    }

    /* ================= 颜色 ================= */

    public static void color(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 2), Tokens.dpi(c, 20), Tokens.dpi(c, 8));

        final TextView hex = new TextView(c);
        hex.setText(String.format("#%06X", a.canvas.getColor() & 0xFFFFFF));
        hex.setTextSize(13f);
        hex.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        hex.setTextColor(Tokens.text2());
        hex.setPadding(Tokens.dpi(c, 12), 0, 0, 0);

        View chip = new View(c);
        GradientDrawable cg = new GradientDrawable();
        cg.setShape(GradientDrawable.OVAL);
        cg.setColor(a.canvas.getColor());
        cg.setStroke(Tokens.dpi(c, 1), Tokens.line());
        chip.setBackground(cg);
        head.addView(chip, new LinearLayout.LayoutParams(Tokens.dpi(c, 34), Tokens.dpi(c, 34)));
        head.addView(hex, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(head);

        final View chipRef = chip;
        Grid g = new Grid(c, 5, 56);
        for (int i = 0; i < PALETTE.length; i++) {
            final int colr = PALETTE[i];
            View sw = new View(c) { };
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(colr);
            d.setStroke(Tokens.dpi(c, 1), Tokens.line());
            sw.setBackground(d);
            sw.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    a.setColorInt(colr);
                    GradientDrawable gd = (GradientDrawable) chipRef.getBackground();
                    gd.setColor(colr);
                    hex.setText(String.format("#%06X", colr & 0xFFFFFF));
                }
            });
            LinearLayout cell = new LinearLayout(c);
            cell.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams swp = new LinearLayout.LayoutParams(
                    Tokens.dpi(c, 40), Tokens.dpi(c, 40));
            cell.addView(sw, swp);
            g.add(cell);
        }
        box.addView(g.view());

        TextView tip = new TextView(c);
        tip.setText("点色块即换色；划一笔的颜色会同步到 dock 左侧的色点。");
        tip.setTextSize(11f);
        tip.setTextColor(Tokens.text2());
        tip.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 6), Tokens.dpi(c, 20), 0);
        box.addView(tip);

        a.sheets.show("颜色", box);
    }

    /* ================= 图层 ================= */

    public static void layers(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);
        final int n = a.canvas.layerCount();
        for (int i = 0; i < n; i++) {
            final int idx = i;
            boolean cur = i == a.canvas.getLayer();
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Tokens.dpi(c, 16), 0, Tokens.dpi(c, 12), 0);
            GradientDrawable rg = new GradientDrawable();
            rg.setCornerRadius(Tokens.dp(c, 14));
            rg.setColor(cur ? (Tokens.dark ? 0x1FFFFFFF : 0x0F000000) : 0);
            row.setBackground(rg);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    a.setLayerIdx(idx);
                    layers(a);
                }
            });

            IconView ic = new IconView(c).icon(cur ? Icons.CHECK : Icons.LAYERS)
                    .tint(cur ? Tokens.accent() : Tokens.text2()).ratio(0.5f);
            row.addView(ic, new LinearLayout.LayoutParams(Tokens.dpi(c, 28), Tokens.dpi(c, 28)));

            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(Tokens.dpi(c, 10), 0, 0, 0);
            TextView t1 = new TextView(c);
            t1.setText("第 " + (i + 1) + " 层" + (cur ? " · 当前" : ""));
            t1.setTextSize(14f);
            t1.setTextColor(cur ? Tokens.accent() : Tokens.text());
            t1.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            TextView t2 = new TextView(c);
            t2.setText(a.canvas.layerStrokeCount(i) + " 笔");
            t2.setTextSize(11f);
            t2.setTextColor(Tokens.text2());
            texts.addView(t1);
            texts.addView(t2);
            row.addView(texts, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ToggleView tg = new ToggleView(c).on(a.canvas.isLayerVisible(i));
            tg.onToggle(new ToggleView.OnToggle() {
                public void onToggle(boolean on) { a.setLayerVisible(idx, on); }
            });
            LinearLayout.LayoutParams tgp = new LinearLayout.LayoutParams(
                    Tokens.dpi(c, 44), Tokens.dpi(c, 26));
            tgp.setMargins(0, Tokens.dpi(c, 8), 0, Tokens.dpi(c, 8));
            row.addView(tg, tgp);

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 60));
            rlp.setMargins(Tokens.dpi(c, 12), 0, Tokens.dpi(c, 12), Tokens.dpi(c, 4));
            box.addView(row, rlp);
        }
        TextView tip = new TextView(c);
        tip.setText("每一层独立撤销；隐藏层不参与导出。");
        tip.setTextSize(11f);
        tip.setTextColor(Tokens.text2());
        tip.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 4), Tokens.dpi(c, 20), 0);
        box.addView(tip);
        a.sheets.show("图层", box);
    }

    /* ================= 画板 ================= */

    public static void board(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);
        box.addView(groupLabel(c, "纸张"));
        final String[] pn = {"纸白", "米黄", "格纸", "深色"};
        final int[] pc = {0xFFFAF9F6, 0xFFF3EAD6, 0xFFFFFDF5, 0xFF262A2E};
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Tokens.dpi(c, 12), 0, Tokens.dpi(c, 12), Tokens.dpi(c, 4));
        final View[] cards = new View[4];
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER);
            GradientDrawable cgd = new GradientDrawable();
            cgd.setCornerRadius(Tokens.dp(c, Tokens.R_TILE));
            cgd.setColor(idx == a.canvas.getPaper() ? Tokens.accent() : Tokens.subtle());
            cgd.setStroke(Tokens.dpi(c, 1), Tokens.line());
            card.setBackground(cgd);
            cards[i] = card;

            View chip = new View(c);
            GradientDrawable chipBg = new GradientDrawable();
            chipBg.setCornerRadius(Tokens.dp(c, 8));
            chipBg.setColor(pc[i]);
            chipBg.setStroke(Tokens.dpi(c, 1), 0x33000000);
            chip.setBackground(chipBg);
            LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                    Tokens.dpi(c, 30), Tokens.dpi(c, 30));
            chlp.setMargins(0, Tokens.dpi(c, 10), 0, Tokens.dpi(c, 6));
            card.addView(chip, chlp);

            TextView t = new TextView(c);
            t.setText(pn[i]);
            t.setTextSize(11f);
            t.setTextColor(idx == a.canvas.getPaper() ? Tokens.onAccent() : Tokens.text2());
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.setMargins(0, 0, 0, Tokens.dpi(c, 8));
            card.addView(t, tlp);

            card.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    a.setPaperIdx(idx);
                    board(a);
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(Tokens.dpi(c, 4), 0, Tokens.dpi(c, 4), 0);
            row.addView(card, clp);
        }
        box.addView(row);

        box.addView(groupLabel(c, "显示"));
        ToggleView grid = new ToggleView(c).on(a.canvas.isShowGrid());
        grid.onToggle(new ToggleView.OnToggle() {
            public void onToggle(boolean on) { a.setGrid(on); }
        });
        box.addView(row(c, Icons.GRID, "网格", "显示辅助网格与原点轴线", grid, null));

        box.addView(groupLabel(c, "画布信息"));
        TextView info = new TextView(c);
        info.setText("笔画 " + a.canvas.strokeCount() + " 条 · 可见 "
                + a.canvas.totalStrokes() + " 条\n图层 " + a.canvas.layerCount()
                + " 层 · 缩放 " + Math.round(a.canvas.getScale() * 100) + "%");
        info.setTextSize(12f);
        info.setTextColor(Tokens.text2());
        info.setLineSpacing(Tokens.dp(c, 4), 1f);
        info.setPadding(Tokens.dpi(c, 20), 0, Tokens.dpi(c, 20), Tokens.dpi(c, 4));
        box.addView(info);

        a.sheets.show("画板", box);
    }

    /* ================= 画稿 ================= */

    public static void works(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);
        File[] files = WorkStore.dir(a).listFiles();
        if (files == null) files = new File[0];
        java.util.ArrayList<File> inks = new java.util.ArrayList<File>();
        for (File f : files) if (f.getName().endsWith(".ink")) inks.add(f);
        java.util.Collections.sort(inks, new java.util.Comparator<File>() {
            public int compare(File x, File y) { return Long.compare(y.lastModified(), x.lastModified()); }
        });
        if (inks.isEmpty()) {
            TextView empty = new TextView(c);
            empty.setText("还没有画稿。点 dock 里的「笔」画两笔，再用菜单 → 存稿。");
            empty.setTextSize(12.5f);
            empty.setTextColor(Tokens.text2());
            empty.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 6), Tokens.dpi(c, 20), Tokens.dpi(c, 10));
            box.addView(empty);
            a.sheets.show("画稿", box);
            return;
        }
        for (int i = 0; i < inks.size(); i++) {
            final File f = inks.get(i);
            String base = f.getName().substring(0, f.getName().length() - 4);
            int sp = f.getName().indexOf('_');
            String name = sp > 0 ? f.getName().substring(sp + 1).replace(".ink", "") : base;

            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Tokens.dpi(c, 12), Tokens.dpi(c, 6), Tokens.dpi(c, 12), Tokens.dpi(c, 6));

            ImageView iv = new ImageView(c);
            iv.setBackgroundColor(Tokens.subtle());
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            File th = new File(WorkStore.dir(a), base + ".png");
            if (th.exists()) {
                try { iv.setImageBitmap(BitmapFactory.decodeFile(th.getAbsolutePath())); }
                catch (Throwable ignore) { }
            }
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    Tokens.dpi(c, 56), Tokens.dpi(c, 56));
            row.addView(iv, ilp);

            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(Tokens.dpi(c, 12), 0, 0, 0);
            TextView t1 = new TextView(c);
            t1.setText(name);
            t1.setTextSize(14f);
            t1.setTextColor(Tokens.text());
            TextView t2 = new TextView(c);
            t2.setText((f.length() / 1024) + " KB");
            t2.setTextSize(11f);
            t2.setTextColor(Tokens.text2());
            texts.addView(t1);
            texts.addView(t2);
            row.addView(texts, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final String id = base;
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String r = WorkStore.load(a, a.canvas, id);
                    a.sheets.dismiss();
                    a.toast(r.equals("ok") ? "已打开画稿" : "打开失败 " + r);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    a.confirm("删除画稿？", id, new Runnable() {
                        public void run() {
                            WorkStore.delete(a, id);
                            works(a);
                        }
                    });
                    return true;
                }
            });
            box.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 68)));
        }
        TextView tip = new TextView(c);
        tip.setText("点开加载 · 长按删除");
        tip.setTextSize(11f);
        tip.setTextColor(Tokens.text2());
        tip.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 6), 0, 0);
        box.addView(tip);
        a.sheets.show("画稿", box);
    }

    /* ================= 回放列表 ================= */

    public static void recs(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);
        File[] fs = Recorder.dir(a).listFiles();
        if (fs == null) fs = new File[0];
        java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
            public int compare(File x, File y) { return Long.compare(y.lastModified(), x.lastModified()); }
        });
        int shown = 0;
        for (final File f : fs) {
            if (!f.getName().endsWith(".rec")) continue;
            shown++;
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Tokens.dpi(c, 16), 0, Tokens.dpi(c, 16), 0);

            IconView ic = new IconView(c).icon(Icons.PLAY).tint(Tokens.accent()).ratio(0.5f);
            row.addView(ic, new LinearLayout.LayoutParams(Tokens.dpi(c, 28), Tokens.dpi(c, 28)));

            TextView t = new TextView(c);
            t.setText(Recorder.nameOf(f) + "    " + (f.length() / 1024) + " KB");
            t.setTextSize(13.5f);
            t.setTextColor(Tokens.text());
            t.setPadding(Tokens.dpi(c, 10), 0, 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    a.playRec(f);
                }
            });
            box.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 56)));
        }
        if (shown == 0) {
            TextView empty = new TextView(c);
            empty.setText("还没有录制。菜单 → 录制，画几笔再停。");
            empty.setTextSize(12.5f);
            empty.setTextColor(Tokens.text2());
            empty.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 6), Tokens.dpi(c, 20), Tokens.dpi(c, 8));
            box.addView(empty);
        }
        a.sheets.show("回放", box);
    }

    /* ================= API 连接 ================= */

    public static void conn(final MainActivity a) {
        final Context c = a;
        LinearLayout box = col(c);

        box.addView(groupLabel(c, "地址"));
        if (!HttpApi.lan) {
            box.addView(row(c, Icons.EYE_OFF, "外网未开启", "下面这些地址现在连不上；要连就把「局域网访问」打开", null, null));
        }
        java.util.List<String> urls = HttpApi.urls();
        for (int i = 0; i < urls.size(); i++) {
            final String u = urls.get(i);
            String tag = i == 0 ? "局域网（手机以外）" : "备用网卡";
            box.addView(row(c, Icons.EYE, u, tag, null, new View.OnClickListener() {
                public void onClick(View v) {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            c.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(
                            android.content.ClipData.newPlainText("mojie-api", u));
                    warn(c, "已复制 " + u);
                }
            }));
        }
        box.addView(row(c, Icons.RESET, "http://127.0.0.1:" + HttpApi.PORT, "本机（脚本用这个）", null,
                new View.OnClickListener() {
                    public void onClick(View v) {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                c.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText(
                                "mojie-api", "http://127.0.0.1:" + HttpApi.PORT));
                        warn(c, "已复制本机地址");
                    }
                }));

        box.addView(groupLabel(c, "实时连接"));
        TextView ws = new TextView(c);
        ws.setText("ws://<地址>:" + HttpApi.PORT + "/ws\n连上就收到当前状态，之后每次改动主动推送；\n发 {\"path\":\"/line?x1=0&y1=0&x2=200&y2=100\"} 可直接画。");
        ws.setTextSize(12f);
        ws.setTextColor(Tokens.text2());
        ws.setLineSpacing(Tokens.dp(c, 3), 1f);
        ws.setPadding(Tokens.dpi(c, 20), 0, Tokens.dpi(c, 20), Tokens.dpi(c, 6));
        box.addView(ws);

        box.addView(groupLabel(c, "端口"));
        if (!HttpApi.LISTENING) {
            box.addView(row(c, Icons.CLOSE, "服务端未启动",
                    HttpApi.LAST_ERR.length() == 0 ? "点「端口」行重试一次" : HttpApi.LAST_ERR, null, null));
        }
        box.addView(row(c, Icons.MOVE, "端口 " + HttpApi.PORT,
                "点一下换到下一个（8787→8788…）；手机被别的服务占用时会自动避让", null,
                new View.OnClickListener() {
                    public void onClick(View v) { a.setApiPort(HttpApi.PORT + 1); conn(a); }
                }));

        box.addView(groupLabel(c, "局域网访问"));
        ToggleView lanT = new ToggleView(c).on(HttpApi.lan);
        lanT.onToggle(new ToggleView.OnToggle() {
            public void onToggle(boolean on) { a.setLanEnabled(on); }
        });
        box.addView(row(c, Icons.EYE, HttpApi.lan ? "已开放" : "仅本机",
                "同一 WiFi 下的设备能连；关掉只剩本机，重绑约 0.3 秒", lanT, null));

        box.addView(groupLabel(c, "令牌"));
        boolean hasToken = HttpApi.token.length() > 0;
        box.addView(row(c, Icons.CHECK, hasToken ? "已设置" : "未设置",
                hasToken ? "外部请求必须带 ?token=… 或 X-Token 头" : "任何能连上的人都能画",
                null, null));
        LinearLayout btns = new LinearLayout(c);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(Tokens.dpi(c, 16), Tokens.dpi(c, 4), Tokens.dpi(c, 16), Tokens.dpi(c, 6));
        TextView gen = button(c, hasToken ? "换一个" : "生成令牌", true, new View.OnClickListener() {
            public void onClick(View v) {
                String t = Long.toHexString(new java.util.Random().nextLong()).substring(0, 10);
                a.setApiToken(t);
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        c.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(
                        android.content.ClipData.newPlainText("mojie-token", t));
                conn(a);
            }
        });
        TextView clr = button(c, "清除", false, new View.OnClickListener() {
            public void onClick(View v) { a.setApiToken(""); conn(a); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, Tokens.dpi(c, 42), 1f);
        blp.setMargins(Tokens.dpi(c, 4), 0, Tokens.dpi(c, 4), 0);
        btns.addView(gen, blp);
        btns.addView(clr, blp);
        box.addView(btns);

        box.addView(groupLabel(c, "运行情况"));
        long up = (System.currentTimeMillis() - HttpApi.START_AT) / 1000;
        TextView st = new TextView(c);
        st.setText("运行 " + (up / 60) + " 分 " + (up % 60) + " 秒 · 请求 " + HttpApi.REQ.get()
                + " 次\nWebSocket 客户端 " + HttpApi.WS.get() + " 个 · 最近来源 "
                + (HttpApi.LAST_IP.length() == 0 ? "—" : HttpApi.LAST_IP));
        st.setTextSize(12f);
        st.setTextColor(Tokens.text2());
        st.setLineSpacing(Tokens.dp(c, 3), 1f);
        st.setPadding(Tokens.dpi(c, 20), 0, Tokens.dpi(c, 20), Tokens.dpi(c, 8));
        box.addView(st);

        tip(c, box, "命令行：python3 mojie.py lan · mojie.py ui sheet conn");
        a.sheets.show("API 连接", box);
    }

    /* ================= 确认 ================= */

    public static void confirm(final MainActivity a, String title, String message, final Runnable ok) {
        final Context c = a;
        LinearLayout box = col(c);
        TextView t = new TextView(c);
        t.setText(message);
        t.setTextSize(13.5f);
        t.setTextColor(Tokens.text2());
        t.setLineSpacing(Tokens.dp(c, 3), 1f);
        t.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 2), Tokens.dpi(c, 20), Tokens.dpi(c, 14));
        box.addView(t);

        LinearLayout btns = new LinearLayout(c);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(Tokens.dpi(c, 16), 0, Tokens.dpi(c, 16), Tokens.dpi(c, 6));
        TextView cancel = button(c, "取消", false, new View.OnClickListener() {
            public void onClick(View v) { a.sheets.dismiss(); }
        });
        TextView go = button(c, "确认", true, new View.OnClickListener() {
            public void onClick(View v) {
                a.sheets.dismiss();
                ok.run();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                0, Tokens.dpi(c, 46), 1f);
        blp.setMargins(Tokens.dpi(c, 4), 0, Tokens.dpi(c, 4), 0);
        btns.addView(cancel, blp);
        btns.addView(go, blp);
        box.addView(btns);

        a.sheets.show(title, box);
    }

    /* ================= 文字输入（顶部停靠，避开键盘） ================= */

    public static void text(final MainActivity a, final float wx, final float wy) {
        final Context c = a;
        LinearLayout box = col(c);
        final EditText et = new EditText(c);
        et.setHint("在画布上写点什么");
        et.setHintTextColor(Tokens.text2());
        et.setTextColor(Tokens.text());
        et.setTextSize(15f);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setBackground(null);
        et.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 8), Tokens.dpi(c, 20), Tokens.dpi(c, 8));
        box.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 48)));

        TextView go = button(c, "写上", true, new View.OnClickListener() {
            public void onClick(View v) {
                String s = et.getText().toString();
                a.sheets.dismiss();
                if (s.length() > 0) a.canvas.setTextAt(s, wx, wy);
            }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 46));
        glp.setMargins(Tokens.dpi(c, 16), Tokens.dpi(c, 4), Tokens.dpi(c, 16), Tokens.dpi(c, 6));
        box.addView(go, glp);

        a.sheets.show("文字", box, SheetLayer.TOP);
        et.postDelayed(new Runnable() {
            public void run() {
                et.requestFocus();
                android.view.inputmethod.InputMethodManager ime =
                        (android.view.inputmethod.InputMethodManager)
                                c.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (ime != null) ime.showSoftInput(et, 0);
            }
        }, 260);
    }

    /* ================= 基础零件 ================= */

    /** 可换行网格：每行 cols 个，行高固定 */
    static final class Grid {
        private final Context c;
        private final int cols;
        private final int rowH;
        private final LinearLayout box;
        private LinearLayout row;
        private int n;

        Grid(Context c, int cols, int rowHdp) {
            this.c = c;
            this.cols = cols;
            this.rowH = Tokens.dpi(c, rowHdp);
            box = new LinearLayout(c);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Tokens.dpi(c, 10), 0, Tokens.dpi(c, 10), 0);
        }

        void add(View cell) {
            if (row == null || n % cols == 0) {
                row = new LinearLayout(c);
                row.setOrientation(LinearLayout.HORIZONTAL);
                box.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, rowH));
            }
            row.addView(cell, new LinearLayout.LayoutParams(0, rowH, 1f));
            n++;
        }

        View view() { return box; }
    }

    private static LinearLayout col(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, Tokens.dpi(c, 4));
        return box;
    }

    static TextView groupLabel(Context c, String t) {
        TextView tv = new TextView(c);
        tv.setText(t);
        tv.setTextSize(11f);
        tv.setLetterSpacing(0.06f);
        tv.setTextColor(Tokens.text2());
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 12), Tokens.dpi(c, 20), Tokens.dpi(c, 4));
        return tv;
    }

    private static TextView valueLabel(Context c, String t) {
        TextView tv = new TextView(c);
        tv.setText(t);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(Tokens.accent());
        tv.setPadding(Tokens.dpi(c, 20), 0, Tokens.dpi(c, 20), 0);
        return tv;
    }

    static LinearLayout grid(Context c, int cols) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Tokens.dpi(c, 10), 0, Tokens.dpi(c, 10), 0);
        return row;
    }

    static LinearLayout tile(Context c, int icon, String text, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setOnClickListener(l);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Tokens.dp(c, Tokens.R_TILE));
        t.setBackground(g);
        styleTile(t, false);

        IconView iv = new IconView(c).icon(icon).ratio(0.52f);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Tokens.dpi(c, 34), Tokens.dpi(c, 34));
        ilp.topMargin = Tokens.dpi(c, 6);
        t.addView(iv, ilp);

        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Tokens.dpi(c, 2);
        tlp.bottomMargin = Tokens.dpi(c, 6);
        t.addView(tv, tlp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(Tokens.dpi(c, 3), 0, Tokens.dpi(c, 3), Tokens.dpi(c, 4));
        t.setLayoutParams(lp);
        return t;
    }

    private static void styleTile(LinearLayout t, boolean selected) {
        GradientDrawable g = (GradientDrawable) t.getBackground();
        g.setColor(selected ? Tokens.accent() : Tokens.subtle());
        if (t.getChildCount() > 1) {
            View iv = t.getChildAt(0);
            if (iv instanceof IconView) {
                ((IconView) iv).tint(selected ? Tokens.onAccent() : Tokens.text2());
                iv.invalidate();
            }
            View tv = t.getChildAt(1);
            if (tv instanceof TextView) ((TextView) tv).setTextColor(selected ? Tokens.onAccent() : Tokens.text2());
        }
    }

    /** tile() 之后用来同步选中态：Android 的 setSelected 不触发重绘，这里手动刷。 */
    public static void selectTile(LinearLayout t, boolean sel) {
        styleTile(t, sel);
    }

    static LinearLayout row(Context c, int icon, String title, String sub, View trailing,
                           View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Tokens.dpi(c, 16), 0, Tokens.dpi(c, 16), 0);
        if (l != null) {
            row.setClickable(true);
            row.setOnClickListener(l);
        }

        IconView ic = new IconView(c).icon(icon).tint(Tokens.text2()).ratio(0.5f);
        row.addView(ic, new LinearLayout.LayoutParams(Tokens.dpi(c, 30), Tokens.dpi(c, 30)));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Tokens.dpi(c, 12), 0, 0, 0);
        TextView t1 = new TextView(c);
        t1.setText(title);
        t1.setTextSize(14f);
        t1.setTextColor(Tokens.text());
        texts.addView(t1);
        if (sub != null) {
            TextView t2 = new TextView(c);
            t2.setText(sub);
            t2.setTextSize(11f);
            t2.setTextColor(Tokens.text2());
            texts.addView(t2);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (trailing != null) row.addView(trailing, new LinearLayout.LayoutParams(
                Tokens.dpi(c, 44), Tokens.dpi(c, 26)));

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tokens.dpi(c, 54));
        row.setLayoutParams(rlp);
        return row;
    }

    static TextView seg(Context c, String t, boolean active) {
        TextView tv = new TextView(c);
        tv.setText(t);
        tv.setTextSize(12.5f);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, Tokens.dpi(c, 36), 1f);
        lp.setMargins(Tokens.dpi(c, 3), 0, Tokens.dpi(c, 3), 0);
        tv.setLayoutParams(lp);
        styleSeg(tv, active);
        return tv;
    }

    static void styleSeg(TextView tv, boolean active) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Tokens.dp(tv.getContext(), 12));
        g.setColor(active ? Tokens.accent() : Tokens.subtle());
        tv.setBackground(g);
        tv.setTextColor(active ? Tokens.onAccent() : Tokens.text2());
    }

    static TextView button(Context c, String t, boolean primary, View.OnClickListener l) {
        TextView tv = new TextView(c);
        tv.setText(t);
        tv.setTextSize(14f);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Tokens.dp(c, 14));
        g.setColor(primary ? Tokens.accent() : Tokens.subtle());
        tv.setBackground(g);
        tv.setTextColor(primary ? Tokens.onAccent() : Tokens.text());
        tv.setClickable(true);
        tv.setOnClickListener(l);
        return tv;
    }

    static void tip(Context c, LinearLayout box, String s) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(11f);
        tv.setTextColor(Tokens.text2());
        tv.setPadding(Tokens.dpi(c, 20), Tokens.dpi(c, 6), Tokens.dpi(c, 20), 0);
        box.addView(tv);
    }

    static void warn(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }
}
