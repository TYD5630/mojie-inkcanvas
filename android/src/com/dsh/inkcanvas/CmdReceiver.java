package com.dsh.inkcanvas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * adb 广播通道，用法：
 *   adb shell am broadcast -a com.dsh.inkcanvas.CMD --es cmd stroke --es pts "0,0;100,100" --es color FF0000 --es width 8
 *   adb shell am broadcast -a com.dsh.inkcanvas.CMD --es cmd clear
 * 支持 cmd: stroke / line / clear / undo / redo / export / save / reset / color / width / eraser / pan / zoom
 */
public class CmdReceiver extends BroadcastReceiver {

    public static final String ACTION = "com.dsh.inkcanvas.CMD";
    private static final String TAG = "InkCanvasCmd";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        String cmd = intent.getStringExtra("cmd");
        Log.i(TAG, "cmd=" + cmd);
        if (cmd == null) return;

        MainActivity a = MainActivity.current;
        if (a == null) {
            // App 不在前台：拉起界面并把命令排队
            MainActivity.pendingCmd = intent;
            Intent launch = new Intent(context, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
            return;
        }
        a.runCommand(intent);
    }
}
