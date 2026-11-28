package com.dsh.inkcanvas.ui;

import android.content.Context;

/**
 * 设计系统常量。dark 跟随纸张（深色纸 → 深色 chrome），不跟系统主题。
 */
public final class Tokens {

    private Tokens() { }

    public static boolean dark = false;

    /* ---------- 面板与文字 ---------- */
    public static int panel()       { return dark ? 0xF216181A : 0xF2FFFFFF; }
    public static int panelSolid()  { return dark ? 0xFF1B1D20 : 0xFFFFFFFF; }
    public static int line()        { return dark ? 0x26FFFFFF : 0x1A000000; }
    public static int text()        { return dark ? 0xFFF0EFEC : 0xFF1A1A1A; }
    public static int text2()       { return dark ? 0xFFA8A6A2 : 0xFF6E6E6E; }
    public static int accent()      { return dark ? 0xFFE0705F : 0xFFB8453A; }
    public static int onAccent()    { return dark ? 0xFF1A1010 : 0xFFFFFFFF; }
    public static int press()       { return dark ? 0x1AFFFFFF : 0x14000000; }
    public static int subtle()      { return dark ? 0x12FFFFFF : 0x0A000000; }
    public static int scrim()       { return dark ? 0x99000000 : 0x66000000; }
    public static int track()       { return dark ? 0x33FFFFFF : 0x1F000000; }

    /* ---------- 尺寸 ---------- */
    public static final float R_DOCK   = 22f;
    public static final float R_CAP    = 18f;
    public static final float R_BTN    = 14f;
    public static final float R_TILE   = 16f;
    public static final float R_SHEET  = 26f;

    public static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    public static int dpi(Context c, float v) {
        return Math.round(dp(c, v));
    }
}
