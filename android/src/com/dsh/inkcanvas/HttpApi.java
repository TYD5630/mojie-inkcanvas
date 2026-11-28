package com.dsh.inkcanvas;

import android.graphics.Bitmap;
import java.io.File;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 极简 HTTP 控制接口，只监听 127.0.0.1，供本机 AI / 脚本驱动画布。
 *
 * GET  /state                       当前状态
 * GET  /stroke?pts=x,y;x,y&color=&width=&eraser=0
 * GET  /line?x1=&y1=&x2=&y2=        两点直线
 * GET  /clear | /undo | /redo | /save | /export | /reset
 * GET  /color?c=FF0000 | /width?w=8 | /eraser?on=1 | /pan?on=1
 * GET  /zoom?f=1.5                  以屏幕中心缩放
 * GET  /view?scale=&tx=&ty=         直接设定视图矩阵
 *
 * 所有命令都会切到主线程执行，返回 JSON 文本。
 */
public class HttpApi {
    private final java.util.concurrent.ExecutorService pool =
            java.util.concurrent.Executors.newFixedThreadPool(8);
    private static volatile boolean quiet = false;


    /** 默认端口；被占用时会自动往后挪（8787→8794） */
    public static final int PORT_DEFAULT = 8787;
    public static volatile int PORT = PORT_DEFAULT;
    private static final String TAG = "InkCanvasApi";

    /** 对外监听（0.0.0.0）：局域网 / 外部链接可直接访问 */
    public static volatile boolean lan = true;
    /** 非本机请求的令牌；空 = 不校验 */
    public static volatile String token = "";

    /** 连接统计 */
    public static final long START_AT = System.currentTimeMillis();
    public static final java.util.concurrent.atomic.AtomicInteger REQ = new java.util.concurrent.atomic.AtomicInteger();
    public static final java.util.concurrent.atomic.AtomicInteger WS = new java.util.concurrent.atomic.AtomicInteger();
    public static volatile String LAST_IP = "";
    /** 服务端启动失败原因（界面可见，便于排障） */
    public static volatile String LAST_ERR = "";
    public static volatile boolean LISTENING = false;
    public static volatile long LAST_AT = 0L;

    private final MainActivity activity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ServerSocket server;
    private Thread thread;
    private volatile boolean running;

    public HttpApi(MainActivity a) {
        this.activity = a;
        android.content.SharedPreferences p = a.getSharedPreferences("mojie", 0);
        lan = p.getBoolean("lan", false);   // 默认只监听本机，要用外部连接时在「API 连接」里手动打开
        PORT = p.getInt("port", PORT_DEFAULT);
        token = p.getString("token", "");
    }

    public void start() {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    InetAddress bind = InetAddress.getByName(lan ? "0.0.0.0" : "127.0.0.1");
                    try {
                        server = new ServerSocket(PORT, 16, bind);
                    } catch (IOException busy) {
                        Log.w(TAG, "port " + PORT + " busy, fallback to " + PORT_DEFAULT);
                        server = new ServerSocket(PORT_DEFAULT, 16, bind);
                        PORT = PORT_DEFAULT;
                    }
                    A().getSharedPreferences("mojie", 0).edit()
                            .putInt("port", PORT).apply();
                    LISTENING = true;
                    LAST_ERR = "";
                    Log.i(TAG, "listening on " + (lan ? "0.0.0.0" : "127.0.0.1") + ":" + PORT
                            + " token=" + (token.length() == 0 ? "off" : "on"));
                    while (running) {
                        final Socket s = server.accept();
                        pool.execute(new Runnable() {
                            @Override public void run() {
                                try {
                                    s.setSoTimeout(20000);
                                    handle(s);
                                } catch (Exception e) {
                                    Log.w(TAG, "request failed: " + e);
                                } finally {
                                    try { s.close(); } catch (IOException ignored) { }
                                }
                            }
                        });
                    }
                } catch (Exception e) {
                    LAST_ERR = e.getClass().getSimpleName() + ": " + e.getMessage();
                    Log.e(TAG, "server stop: " + e);
                } finally {
                    LISTENING = false;
                    // 关键：线程无论怎么死都复位 running，否则 start() 会永远早返回、端口彻底失联
                    running = false;
                }
            }
        }, "inkcanvas-http");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) { }
    }

    // ---------- HTTP 解析 ----------

    private void handle(Socket s) throws Exception {
        InputStream in = new BufferedInputStream(s.getInputStream());
        while (true) {
            if (!handleOne(s, in)) return;
        }
    }

    private boolean handleOne(Socket s, InputStream in) throws Exception {
        String requestLine = readLine(in);
        if (requestLine == null || requestLine.isEmpty()) return false;
        boolean keepAlive = true;

        int contentLength = 0;
        String hdrToken = null;
        String hdrKey = null;
        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            int c = line.toLowerCase().indexOf("content-length:");
            if (c == 0) {
                try { contentLength = Integer.parseInt(line.substring(15).trim()); } catch (Exception ignored) { }
            }
            int t = line.toLowerCase().indexOf("x-token:");
            if (t == 0) hdrToken = line.substring(8).trim();
            int w = line.toLowerCase().indexOf("sec-websocket-key:");
            if (w == 0) hdrKey = line.substring(18).trim();
            if (line.toLowerCase().startsWith("connection:") && line.toLowerCase().contains("close")) keepAlive = false;
        }
        String body = "";
        byte[] raw = null;
        if (contentLength > 0) {
            byte[] buf = new byte[contentLength];
            int off = 0;
            while (off < contentLength) {
                int n = in.read(buf, off, contentLength - off);
                if (n < 0) break;
                off += n;
            }
            if (off != contentLength) { byte[] t = new byte[off]; System.arraycopy(buf, 0, t, 0, off); buf = t; }
            raw = buf;
            body = new String(buf, 0, buf.length, "UTF-8");
        }

        String[] parts = requestLine.split(" ");
        String path = parts.length > 1 ? parts[1] : "/";
        String query = "";
        int q = path.indexOf('?');
        if (q >= 0) {
            query = path.substring(q + 1);
            path = path.substring(0, q);
        }
        if (!body.isEmpty() && body.indexOf('=') >= 0) {
            query = query.isEmpty() ? body : query + "&" + body;
        }

        REQ.incrementAndGet();
        if (s.getInetAddress() != null) LAST_IP = s.getInetAddress().getHostAddress();
        LAST_AT = System.currentTimeMillis();

        if ("/ws".equals(path) && hdrKey != null) {
            handshakeWs(s, hdrKey);
            return false;                      // 这个 socket 已被 WS 接管
        }

        if ("OPTIONS".equalsIgnoreCase(requestLine.split(" ")[0])) {
            write(s.getOutputStream(), "{\"ok\":true}", keepAlive);
            return keepAlive;
        }

        boolean localReq = s.getInetAddress() != null && s.getInetAddress().isLoopbackAddress();
        if (!localReq) {
            String given = hdrToken != null ? hdrToken : arg(query, "token");
            if (token.length() > 0 && !token.equals(given)) {
                write(s.getOutputStream(), "{\"ok\":false,\"error\":\"token\"}", false);
                return false;
            }
        }

        if ("/frames".equals(path) && "zip".equals(arg(query, "act"))) {
            byte[] z = FrameRec.zip(A(), arg(query, "id"));
            if (z == null) { write(s.getOutputStream(), "{\"ok\":false,\"error\":\"notfound\"}", keepAlive); return keepAlive; }
            writeBytes(s.getOutputStream(), z, "application/zip", keepAlive);
            return keepAlive;
        }
        if ("/frame".equals(path)) {
            java.io.File d = FrameRec.findRun(A(), arg(query, "id"));
            int idx = (int) fl(arg(query, "i"), 0f);
            java.io.File f = d == null ? null : new java.io.File(d, String.format(java.util.Locale.US, "f_%04d.png", idx));
            if (f == null || !f.exists()) { write(s.getOutputStream(), "{\"ok\":false,\"error\":\"noframe\"}", keepAlive); return keepAlive; }
            byte[] b = new byte[(int) f.length()];
            java.io.FileInputStream fin = new java.io.FileInputStream(f);
            int off = 0, r;
            while (off < b.length && (r = fin.read(b, off, b.length - off)) > 0) off += r;
            fin.close();
            writeBytes(s.getOutputStream(), b, "image/png", keepAlive);
            return keepAlive;
        }

        if (raw != null && requestLine.startsWith("POST") && "/fill".equals(path)) {
            Bitmap bm = null;
            try { bm = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length); }
            catch (Throwable t) { bm = null; }
            String res;
            if (bm == null) {
                res = "{\"ok\":false,\"error\":\"decode\"}";
            } else {
                final Bitmap b2 = bm;
                final float fx = fl(arg(query, "x"), 0f), fy = fl(arg(query, "y"), 0f);
                final float fw = fl(arg(query, "w"), 0f), fh = fl(arg(query, "h"), 0f);
                final RectF r2 = new RectF(fx, fy,
                        fx + (fw > 1 ? fw : b2.getWidth()), fy + (fh > 1 ? fh : b2.getHeight()));
                main.post(new Runnable() { @Override public void run() { A().canvas.setUnderlay(b2, r2); } });
                res = "{\"ok\":true,\"w\":" + b2.getWidth() + ",\"h\":" + b2.getHeight() + "}";
            }
            write(s.getOutputStream(), res, keepAlive);
            return keepAlive;
        }

        String result;
        try {
            result = dispatch(path, query);
        } catch (Exception e) {
            result = "{\"ok\":false,\"error\":\"" + escape(String.valueOf(e.getMessage())) + "\"}";
        }
        write(s.getOutputStream(), result, keepAlive);
        return keepAlive;
    }

    // ---------- WebSocket（实时连接） ----------

    /** 完成 101 握手，然后进入「收命令 / 推状态」循环 */
    private void handshakeWs(Socket s, String key) {
        try {
            String accept;
            try {
                java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
                md.update((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes("UTF-8"));
                accept = android.util.Base64.encodeToString(md.digest(), android.util.Base64.NO_WRAP);
            } catch (Exception e) {
                return;
            }
            OutputStream out = s.getOutputStream();
            String head = "HTTP/1.1 101 Switching Protocols\r\n"
                    + "Upgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: " + accept + "\r\n"
                    + "Access-Control-Allow-Origin: *\r\n\r\n";
            out.write(head.getBytes("UTF-8"));
            out.flush();

            WS.incrementAndGet();
            InputStream in = new BufferedInputStream(s.getInputStream());
            wsSend(out, "{\"type\":\"hello\",\"ok\":true,\"state\":" + A().stateJson() + "}");
            String last = A().stateJson();
            s.setSoTimeout(700);
            while (running) {
                String msg = null;
                try {
                    msg = wsRead(in);
                } catch (java.net.SocketTimeoutException te) {
                    String now = A().stateJson();
                    if (!now.equals(last)) {
                        last = now;
                        wsSend(out, "{\"type\":\"state\",\"state\":" + now + "}");
                    }
                    continue;
                }
                if (msg == null) break;                       // 关闭
                if (msg.startsWith("{")) {
                    String path = jsonStr(msg, "path");
                    if (path != null) {
                        String result;
                        try { result = dispatch(path.split("\\?")[0], path.contains("?") ? path.split("\\?", 2)[1] : ""); }
                        catch (Exception e) { result = "{\"ok\":false,\"error\":\"" + escape(String.valueOf(e.getMessage())) + "\"}"; }
                        wsSend(out, "{\"type\":\"result\",\"req\":" + escape(path) + ",\"result\":" + result + "}");
                        last = A().stateJson();
                        wsSend(out, "{\"type\":\"state\",\"state\":" + last + "}");
                    } else {
                        wsSend(out, "{\"type\":\"error\",\"error\":\"need path\"}");
                    }
                } else if ("state".equals(msg)) {
                    wsSend(out, "{\"type\":\"state\",\"state\":" + A().stateJson() + "}");
                }
            }
        } catch (Throwable ignored) {
        } finally {
            WS.decrementAndGet();
            try { s.close(); } catch (Throwable ignored) { }
        }
    }

    private static void wsSend(OutputStream out, String text) throws IOException {
        byte[] b = text.getBytes("UTF-8");
        ByteArrayOutputStream o = new ByteArrayOutputStream(b.length + 10);
        o.write(0x81);                                   // FIN + text
        if (b.length < 126) {
            o.write(b.length);
        } else if (b.length < 65536) {
            o.write(126); o.write((b.length >> 8) & 0xFF); o.write(b.length & 0xFF);
        } else {
            o.write(127);
            for (int i = 7; i >= 0; i--) o.write((int) (((long) b.length) >> (8 * i)) & 0xFF);
        }
        o.write(b);
        out.write(o.toByteArray());
        out.flush();
    }

    /** 读一帧文本；返回 null 表示对端关闭 */
    private static String wsRead(InputStream in) throws IOException {
        int b0 = in.read();
        if (b0 < 0) return null;
        int b1 = in.read();
        if (b1 < 0) return null;
        int opcode = b0 & 0x0F;
        long len = b1 & 0x7F;
        if (len == 126) {
            len = (in.read() << 8) | in.read();
        } else if (len == 127) {
            len = 0;
            for (int i = 0; i < 8; i++) len = (len << 8) | in.read();
        }
        boolean masked = (b1 & 0x80) != 0;
        byte[] mask = new byte[4];
        if (masked) { for (int i = 0; i < 4; i++) mask[i] = (byte) in.read(); }
        byte[] data = new byte[(int) len];
        int off = 0;
        while (off < len) {
            int r = in.read(data, off, (int) len - off);
            if (r < 0) return null;
            off += r;
        }
        if (masked) for (int i = 0; i < len; i++) data[i] ^= mask[i & 3];
        if (opcode == 8) return null;                     // close
        if (opcode == 9) return "";                       // ping → 交给上层忽略
        return new String(data, "UTF-8");
    }

    /** 极简 JSON 取值：{"path":"/line?...", ...} */
    private static String jsonStr(String json, String key) {
        String k = "\"" + key + "\"";
        int i = json.indexOf(k);
        if (i < 0) return null;
        int c = json.indexOf(':', i + k.length());
        if (c < 0) return null;
        int q1 = json.indexOf('"', c);
        if (q1 < 0) return null;
        StringBuilder sb = new StringBuilder();
        for (int j = q1 + 1; j < json.length(); j++) {
            char ch = json.charAt(j);
            if (ch == '\\' && j + 1 < json.length()) { sb.append(json.charAt(++j)); continue; }
            if (ch == '"') break;
            sb.append(ch);
        }
        return sb.toString();
    }

    /** 连接概况 */
    private String connJson() {
        long up = System.currentTimeMillis() - START_AT;
        return "{\"ok\":true,\"uptime_s\":" + (up / 1000)
                + ",\"requests\":" + REQ.get()
                + ",\"ws_clients\":" + WS.get()
                + ",\"last_ip\":\"" + escape(LAST_IP) + "\""
                + ",\"last_ms\":" + (LAST_AT == 0 ? -1 : (System.currentTimeMillis() - LAST_AT))
                + ",\"port\":" + PORT
                + ",\"lan\":" + lan
                + ",\"token\":" + (token.length() == 0 ? "\"\"" : "\"set\"")
                + ",\"ws\":\"ws://HOST:" + PORT + "/ws\"}";
    }

    /** 切换监听范围；端口需要重绑，稍后异步重启 */
    public void setLan(boolean on) {
        lan = on;
        A().getSharedPreferences("mojie", 0).edit().putBoolean("lan", on).apply();
        rebind();
    }

    /** 换端口 / 换监听范围：整窗重建，保证服务端干净重启（原地重绑太容易出竞态） */
    public void rebind() {
        final MainActivity act = A();
        act.runOnUiThread(new Runnable() {
            public void run() {
                try { act.recreate(); } catch (Throwable t) {
                    Log.w(TAG, "recreate failed: " + t);
                }
            }
        });
    }

    /** 所有可用的外部访问地址（给界面用） */
    public static java.util.List<String> urls() {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        try {
            java.util.Enumeration<java.net.NetworkInterface> en =
                    java.net.NetworkInterface.getNetworkInterfaces();
            while (en.hasMoreElements()) {
                java.net.NetworkInterface ni = en.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                java.util.Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a instanceof java.net.Inet4Address) {
                        out.add("http://" + a.getHostAddress() + ":" + PORT);
                    }
                }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    /** 运行时长（秒） */
    public static long uptimeSec() {
        return (System.currentTimeMillis() - START_AT) / 1000;
    }

    /** 所有可用的外部访问地址 */
    private String lanJson() {
        StringBuilder ips = new StringBuilder();
        try {
            java.util.Enumeration<java.net.NetworkInterface> en =
                    java.net.NetworkInterface.getNetworkInterfaces();
            while (en.hasMoreElements()) {
                java.net.NetworkInterface ni = en.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                java.util.Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a instanceof java.net.Inet4Address) {
                        if (ips.length() > 0) ips.append(",");
                        ips.append("\"http://").append(a.getHostAddress()).append(":").append(PORT).append("\"");
                    }
                }
            }
        } catch (Throwable ignored) { }
        String q = token.length() == 0 ? "" : "?token=" + token;
        return "{\"ok\":true,\"lan\":" + lan + ",\"port\":" + PORT
                + ",\"token\":" + (token.length() == 0 ? "\"\"" : "\"set\"")
                + ",\"open\":" + (lan && token.length() == 0)
                + ",\"urls\":[" + ips + "]"
                + ",\"local\":\"http://127.0.0.1:" + PORT + q + "\"}";
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') bo.write(c);
        }
        if (c == -1 && bo.size() == 0) return null;
        return bo.toString("UTF-8");
    }

    private static void writeBytes(OutputStream out, byte[] data, String ctype, boolean keepAlive) throws IOException {
        String head = "HTTP/1.1 200 OK\r\nContent-Type: " + ctype + "\r\nContent-Length: " + data.length
                + "\r\nConnection: " + (keepAlive ? "keep-alive" : "close")
                + "\r\nAccess-Control-Allow-Origin: *"
                + "\r\nAccess-Control-Allow-Headers: X-Token, Content-Type"
                + "\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\n\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(data);
        out.flush();
    }

    private static void write(OutputStream out, String text, boolean keepAlive) throws IOException {
        byte[] b = text.getBytes("UTF-8");
        String head = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Connection: " + (keepAlive ? "keep-alive" : "close")
                + "\r\nAccess-Control-Allow-Origin: *"
                + "\r\nAccess-Control-Allow-Headers: X-Token, Content-Type"
                + "\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\n\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(b);
        out.flush();
    }

    // ---------- 路由 ----------

    private String dispatch(String path, String query) throws Exception {
        String p = path.replaceAll("/+$", "");
        if (p.isEmpty()) p = "/";

        if (p.equals("/") || p.equals("/help")) {
            return "{\"ok\":true,\"api\":\"InkCanvas\",\"endpoints\":["
                    + "\"GET /state\",\"GET /stroke?pts=x,y;x,y&color=FF0000&width=6&eraser=0\","
                    + "\"GET /line?x1=0&y1=0&x2=100&y2=100\",\"GET /clear\",\"GET /undo\",\"GET /redo\","
                    + "\"GET /save\",\"GET /export\",\"GET /reset\",\"GET /color?c=FF0000\","
                    + "\"GET /width?w=8\",\"GET /eraser?on=1\",\"GET /pan?on=1\",\"GET /zoom?f=1.5\"]}";
        }
        if (p.equals("/state")) return stateJson();

        final String pts = arg(query, "pts");
        final String color = arg(query, "color");
        final String width = arg(query, "width");
        final String eraser = arg(query, "eraser");
        final String c = arg(query, "c");
        final String w = arg(query, "w");
        final String on = arg(query, "on");
        final String f = arg(query, "f");
        final String x1 = arg(query, "x1"), y1 = arg(query, "y1");
        final String x2 = arg(query, "x2"), y2 = arg(query, "y2");
        final String scale = arg(query, "scale"), tx = arg(query, "tx"), ty = arg(query, "ty");

        if (p.equals("/stroke")) {
            if (pts == null) return "{\"ok\":false,\"error\":\"missing pts\"}";
            return onUi(new Runnable() {
                @Override public void run() {
                    applyStyle(color, width, eraser);
                    A().canvas.drawPolyline(pts);
                }
            }, null);
        }
        if (p.equals("/line")) {
            return onUi(new Runnable() {
                @Override public void run() {
                    applyStyle(color, width, eraser);
                    float ax = fl(x1, 0), ay = fl(y1, 0), bx = fl(x2, 100), by = fl(y2, 100);
                    A().canvas.drawPolyline(ax + "," + ay + ";" + bx + "," + by);
                }
            }, null);
        }
        if (p.equals("/tool")) {
            String t = arg(query, "t");
            int tv = "line".equals(t) ? 1 : "rect".equals(t) ? 2 : "oval".equals(t) ? 3
                    : "text".equals(t) ? 4 : "eraser".equals(t) ? 5 : "pan".equals(t) ? 6 : 0;
            final int ft = tv;
            return onUi(new Runnable() { @Override public void run() { A().canvas.setTool(ft); } }, null);
        }
        if (p.equals("/brush")) {
            String b = arg(query, "b");
            final int fb = "soft".equals(b) ? 1 : "neon".equals(b) ? 2 : "pencil".equals(b) ? 3 : "marker".equals(b) ? 4 : "water".equals(b) ? 5 : "air".equals(b) ? 6 : (b != null && b.matches("[0-6]") ? Integer.parseInt(b) : 0);
            return onUi(new Runnable() { @Override public void run() { A().canvas.setBrush(fb); } }, null);
        }
        if (p.equals("/alpha")) {
            final int fa = (int) fl(arg(query, "a"), 255);
            return onUi(new Runnable() { @Override public void run() { A().canvas.setAlpha(fa); } }, null);
        }
        if (p.equals("/sym")) {
            String sv = arg(query, "m");
            int sm = "h".equals(sv) ? 1 : "v".equals(sv) ? 2 : "both".equals(sv) ? 3 : (int) fl(sv, 0);
            final int fs = sm;
            return onUi(new Runnable() { @Override public void run() { A().canvas.setSym(fs); } }, null);
        }
        if (p.equals("/hatch")) {
            final float hx1 = fl(arg(query, "x1"), 100), hy1 = fl(arg(query, "y1"), 100);
            final float hx2 = fl(arg(query, "x2"), 500), hy2 = fl(arg(query, "y2"), 500);
            final float ang = fl(arg(query, "angle"), 45);
            final float gp = fl(arg(query, "gap"), 8);
            final float jt = fl(arg(query, "jitter"), 1.5f);
            if (query != null && query.contains("color=")) A().canvas.setColor(0xFF000000 | parseHex(arg(query, "color")));
            if (query != null && query.contains("width=")) A().canvas.setWidth(fl(arg(query, "width"), 2));
            if (query != null && query.contains("alpha=")) A().canvas.setAlpha((int) fl(arg(query, "alpha"), 255));
            return onUi(new Runnable() { @Override public void run() { A().canvas.hatch(hx1, hy1, hx2, hy2, ang, gp, jt); } }, null);
        }
        if (p.equals("/shape")) {
            String k = arg(query, "kind");
            final int kind = "rect".equals(k) ? 2 : "oval".equals(k) ? 3 : 1;
            final float sx1 = fl(arg(query, "x1"), 0), sy1 = fl(arg(query, "y1"), 0);
            final float sx2 = fl(arg(query, "x2"), 100), sy2 = fl(arg(query, "y2"), 100);
            if (query != null && query.contains("color=")) A().canvas.setColor(0xFF000000 | parseHex(arg(query, "color")));
            if (query != null && query.contains("width=")) A().canvas.setWidth(fl(arg(query, "width"), 6));
            if (query != null && query.contains("alpha=")) A().canvas.setAlpha((int) fl(arg(query, "alpha"), 255));
            return onUi(new Runnable() { @Override public void run() { A().canvas.drawShape(kind, sx1, sy1, sx2, sy2); } }, null);
        }
        if (p.equals("/text")) {
            final String txt = arg(query, "t");
            final float txx = fl(arg(query, "x"), 0), tyy = fl(arg(query, "y"), 120);
            if (query != null && query.contains("color=")) A().canvas.setColor(0xFF000000 | parseHex(arg(query, "color")));
            if (query != null && query.contains("size=")) A().canvas.setWidth(fl(arg(query, "size"), 8));
            return onUi(new Runnable() { @Override public void run() { A().canvas.setTextAt(txt, txx, tyy); } }, null);
        }
        if (p.equals("/framerec")) {
            String act = arg(query, "act");
            if ("start".equals(act)) {
                final int every = (int) fl(arg(query, "every"), 1200f);
                final int wid = (int) fl(arg(query, "w"), 1080f);
                final int mx = (int) fl(arg(query, "max"), 400f);
                final String[] out = new String[1];
                onUi(new Runnable() { @Override public void run() {
                    out[0] = FrameRec.start(A(), A().canvas, every, wid, mx);
                }}, "{\"ok\":true}");
                return "{\"ok\":" + (out[0] != null && !out[0].startsWith("err")) + ",\"path\":\"" + escape(out[0] == null ? "" : out[0]) + "\"}";
            }
            if ("stop".equals(act)) {
                String r = FrameRec.stop();
                return "{\"ok\":true,\"result\":\"" + escape(r) + "\",\"frames\":" + FrameRec.count() + "}";
            }
            if ("status".equals(act)) {
                return "{\"ok\":true,\"on\":" + FrameRec.isOn() + ",\"frames\":" + FrameRec.count()
                        + ",\"id\":\"" + FrameRec.runId() + "\"}";
            }
            if ("list".equals(act)) return FrameRec.listJson(A());
            return "{\"ok\":false,\"error\":\"bad act\"}";
        }

        if (p.equals("/rec")) {
            String act = arg(query, "act");
            if ("start".equals(act)) {
                if (Recorder.on) return "{\"ok\":false,\"error\":\"already\"}";
                return onUi(new Runnable() { @Override public void run() { A().toggleRecord(); } }, null);
            }
            if ("stop".equals(act)) {
                if (!Recorder.on) return "{\"ok\":false,\"error\":\"idle\"}";
                return onUi(new Runnable() { @Override public void run() { A().toggleRecord(); } }, null);
            }
            if ("status".equals(act)) {
                return "{\"ok\":true,\"recording\":" + Recorder.on + ",\"strokes\":" + Recorder.count()
                        + ",\"ms\":" + Recorder.duration() + ",\"playing\":" + A().canvas.isPlaying() + "}";
            }
            if ("list".equals(act)) return Recorder.listJson(A());
            if ("play".equals(act)) {
                final String id = arg(query, "id");
                final float sp = fl(arg(query, "speed"), 1f);
                final java.util.ArrayList<CanvasView.Stroke> list = new java.util.ArrayList<CanvasView.Stroke>();
                final java.util.ArrayList<Long> ts = new java.util.ArrayList<Long>();
                if (!Recorder.load(A(), id, list, ts))
                    return "{\"ok\":false,\"error\":\"notfound\"}";
                main.post(new Runnable() { @Override public void run() {
                    A().canvas.startPlayback(list, ts, sp <= 0 ? 1f : sp);
                }});
                return "{\"ok\":true,\"strokes\":" + list.size() + "}";
            }
            if ("playstop".equals(act)) {
                main.post(new Runnable() { @Override public void run() { A().canvas.stopPlayback(); } });
                return "{\"ok\":true}";
            }
            return "{\"ok\":false,\"error\":\"bad act\"}";
        }

        if (p.equals("/fill")) {
            // /fill?src=文件名&x&y&w&h  —— 从 App 私有外部目录读图做底层填充
            final String src = arg(query, "src");
            final float fx = fl(arg(query, "x"), 0f), fy = fl(arg(query, "y"), 0f);
            final float fw = fl(arg(query, "w"), 0f), fh = fl(arg(query, "h"), 0f);
            if (src == null) return "{\"ok\":false,\"error\":\"need src\"}";
            final File base = A().getExternalFilesDir(null);
            final File ff = new File(base, src);
            if (!ff.exists()) return "{\"ok\":false,\"error\":\"not found\",\"path\":\"" + escape(ff.getAbsolutePath()) + "\"}";
            final Bitmap[] bm = new Bitmap[1];
            try {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                bm[0] = android.graphics.BitmapFactory.decodeFile(ff.getAbsolutePath(), o);
            } catch (Throwable t) { bm[0] = null; }
            if (bm[0] == null) return "{\"ok\":false,\"error\":\"decode\"}";
            final RectF r = new RectF(fx, fy, fx + (fw > 1 ? fw : bm[0].getWidth()),
                                      fy + (fh > 1 ? fh : bm[0].getHeight()));
            final int w0 = bm[0].getWidth(), h0 = bm[0].getHeight();
            main.post(new Runnable() {
                @Override public void run() { A().canvas.setUnderlay(bm[0], r); }
            });
            return "{\"ok\":true,\"w\":" + w0 + ",\"h\":" + h0 + "}";
        }
        if (p.equals("/unfill")) {
            main.post(new Runnable() { @Override public void run() { A().canvas.clearUnderlay(); } });
            return "{\"ok\":true}";
        }
        if (p.equals("/works")) {
            return WorkStore.listJson(A());
        }
        if (p.equals("/savework")) {
            final String nm = arg(query, "name");
            final String[] res = new String[1];
            final CountDownLatch l3 = new CountDownLatch(1);
            main.post(new Runnable() {
                @Override public void run() {
                    try { res[0] = WorkStore.save(A(), A().canvas, nm == null ? "" : nm); }
                    catch (Throwable t) { res[0] = "err:" + t; }
                    finally { l3.countDown(); }
                }
            });
            l3.await(60, TimeUnit.SECONDS);
            String r0 = res[0] == null ? "err:null" : res[0];
            boolean ok0 = !r0.startsWith("err:");
            return "{\"ok\":" + ok0 + ",\"path\":\"" + escape(r0) + "\"}";
        }
        if (p.equals("/loadwork")) {
            final String wid = arg(query, "id");
            final String[] res = new String[1];
            final CountDownLatch l4 = new CountDownLatch(1);
            main.post(new Runnable() {
                @Override public void run() {
                    try { res[0] = WorkStore.load(A(), A().canvas, wid); }
                    catch (Throwable t) { res[0] = "err:" + t; }
                    finally { l4.countDown(); }
                }
            });
            l4.await(60, TimeUnit.SECONDS);
            String r1 = res[0] == null ? "err:null" : res[0];
            boolean ok1 = r1.equals("ok");
            return "{\"ok\":" + ok1 + ",\"result\":\"" + escape(r1) + "\"}";
        }
        if (p.equals("/delwork")) {
            boolean ok2 = WorkStore.delete(A(), arg(query, "id"));
            return "{\"ok\":" + ok2 + "}";
        }
        if (p.equals("/tile")) {                        // 分块渲染：/tile?x&y&w&h&scale=1
            final float tx0 = fl(arg(query, "x"), 0), ty0 = fl(arg(query, "y"), 0);
            final float tw = fl(arg(query, "w"), 1000), thh = fl(arg(query, "h"), 1000);
            final float ts = Math.max(0.1f, Math.min(4f, fl(arg(query, "scale"), 1)));
            final String[] saved = new String[1];
            final CountDownLatch done = new CountDownLatch(1);
            main.post(new Runnable() {
                @Override public void run() {
                    try {
                        Bitmap b = A().canvas.exportRegion(tx0, ty0, tw, thh, ts);
                        saved[0] = A().savePngBitmap(b, "tile");
                    } catch (Throwable t) { saved[0] = "err:" + t; }
                    finally { done.countDown(); }
                }
            });
            done.await(60, TimeUnit.SECONDS);
            String tp = saved[0] == null ? "" : saved[0];
            boolean tok = tp.length() > 0 && !tp.startsWith("err:");
            return "{\"ok\":" + tok + ",\"path\":\"" + escape(tp) + "\"}";
        }
        if (p.equals("/rect")) {                        // 内容包围盒
            final RectF[] rr = new RectF[1];
            final CountDownLatch d2 = new CountDownLatch(1);
            main.post(new Runnable() {
                @Override public void run() {
                    try { rr[0] = A().canvas.contentRect(); } catch (Throwable t) { rr[0] = null; }
                    finally { d2.countDown(); }
                }
            });
            d2.await(5, TimeUnit.SECONDS);
            if (rr[0] == null) return "{\"ok\":false,\"error\":\"empty\"}";
            return "{\"ok\":true,\"x\":" + (int) rr[0].left + ",\"y\":" + (int) rr[0].top
                 + ",\"w\":" + (int) rr[0].width() + ",\"h\":" + (int) rr[0].height() + "}";
        }
        if (p.equals("/batch")) {                       // 批量：/batch?c=cmd1|cmd2|...（一条 HTTP 跑多条命令）
            String cmds = arg(query, "c");
            if (cmds == null || cmds.isEmpty()) return "{\"ok\":false,\"error\":\"need c=cmd1|cmd2\"}";
            try { cmds = java.net.URLDecoder.decode(cmds, "UTF-8"); } catch (Throwable ignored) { }
            A().canvas.setThrottle(true);
            quiet = true;
            int done = 0, failed = 0;
            try {
                for (String one : cmds.split("\\|")) {
                    if (one.isEmpty()) continue;
                    int qi = one.indexOf('?');
                    String sp = qi >= 0 ? one.substring(0, qi) : one;
                    String sq = qi >= 0 ? one.substring(qi + 1) : "";
                    try { dispatch(sp, sq); done++; } catch (Throwable t) { failed++; }
                }
            } finally {
                quiet = false;
                A().canvas.setThrottle(false);
            }
            return "{\"ok\":true,\"done\":" + done + ",\"failed\":" + failed + "}";
        }
        if (p.equals("/clear")) return onUi(new Runnable() { @Override public void run() { A().canvas.clear(); } }, null);
        if (p.equals("/undo")) return onUi(new Runnable() { @Override public void run() { A().canvas.undo(); } }, null);
        if (p.equals("/redo")) return onUi(new Runnable() { @Override public void run() { A().canvas.redo(); } }, null);
        if (p.equals("/reset")) return onUi(new Runnable() { @Override public void run() { A().canvas.resetView(); } }, null);
        if (p.equals("/save")) return onUi(new Runnable() { @Override public void run() { A().saveNow(); } }, null);
        if (p.equals("/export")) {
            final String[] saved = new String[1];
            final CountDownLatch done = new CountDownLatch(1);
            main.post(new Runnable() {
                @Override public void run() {
                    try { saved[0] = A().exportPng(); }
                    catch (Throwable t) { saved[0] = "err:" + t; }
                    finally { done.countDown(); }
                }
            });
            done.await(20, TimeUnit.SECONDS);
            String outPath = saved[0] == null ? "" : saved[0];
            boolean ok = outPath.length() > 0 && !outPath.startsWith("err:");
            return "{\"ok\":" + ok + ",\"path\":\"" + escape(outPath) + "\"}";
        }
        if (p.equals("/layer")) {                        // 切换当前图层
            final int li = (int) fl(arg(query, "i"), 0);
            return onUi(new Runnable() { @Override public void run() { A().canvas.setLayer(li); } }, null);
        }
        if (p.equals("/layers")) {                       // 各层笔数 / 可见性
            StringBuilder sb = new StringBuilder("{\"ok\":true,\"count\":");
            final int n = A().canvas.layerCount();
            sb.append(n).append(",\"current\":").append(A().canvas.getLayer()).append(",\"layers\":[");
            for (int i = 0; i < n; i++) {
                if (i > 0) sb.append(",");
                sb.append("{\"i\":").append(i)
                  .append(",\"strokes\":").append(A().canvas.layerStrokeCount(i))
                  .append(",\"visible\":").append(A().canvas.isLayerVisible(i)).append("}");
            }
            return sb.append("]}").toString();
        }
        if (p.equals("/layerhide")) {                    // 显隐某层 on=0/1（省略则切换）
            final int li = (int) fl(arg(query, "i"), 0);
            final String vis = arg(query, "on");
            return onUi(new Runnable() { @Override public void run() {
                boolean cur = A().canvas.isLayerVisible(li);
                boolean want = vis == null ? !cur : "1".equals(vis) || "true".equals(vis);
                if (want != cur) A().canvas.toggleLayerVisible(li);
            } }, null);
        }
        if (p.equals("/rotate")) {                       // 旋转 90°（可多次）
            final int times = Math.max(1, Math.min(4, (int) fl(arg(query, "n"), 1)));
            return onUi(new Runnable() { @Override public void run() {
                for (int i = 0; i < times; i++) A().canvas.rotate90();
            } }, null);
        }
        if (p.equals("/conn")) return connJson();        // 连接概况
        if (p.equals("/lan")) {                          // 外部链接状态 / 开关 / 令牌
            String lanOn = arg(query, "on");
            String tk = arg(query, "token");
            if (tk != null) {
                token = tk;
                A().getSharedPreferences("mojie", 0).edit().putString("token", tk).apply();
            }
            String portArg = arg(query, "port");
            if (portArg != null) {
                int want = (int) fl(portArg, PORT);
                if (want >= 1024 && want <= 65535) {
                    PORT = want;
                    A().getSharedPreferences("mojie", 0).edit().putInt("port", want).apply();
                    rebind();
                } else {
                    return "{\"ok\":false,\"error\":\"bad port\"}";
                }
            }
            if (lanOn != null) setLan("1".equals(lanOn) || "true".equals(lanOn));
            return lanJson();
        }
        if (p.equals("/sheet")) {                        // 打开/关闭抽屉：?name=menu|brush|color|layers|board|works|recs|close
            final String nm = arg(query, "name");
            return onUi(new Runnable() { @Override public void run() { A().openSheet(nm); } }, null);
        }
        if (p.equals("/paper")) {                        // 0 纸白 1 米黄 2 格纸 3 深色
            final int pp = (int) fl(arg(query, "p"), 0);
            return onUi(new Runnable() { @Override public void run() { A().setPaperIdx(pp); } }, null);
        }
        if (p.equals("/grid")) {                         // on=0/1
            final String gv = arg(query, "on");
            return onUi(new Runnable() { @Override public void run() {
                A().canvas.setShowGrid(gv == null || "1".equals(gv) || "true".equals(gv));
            } }, null);
        }
        if (p.equals("/color")) {
            return onUi(new Runnable() {
                @Override public void run() { if (c != null) { A().canvas.setColor(0xFF000000 | parseHex(c)); A().canvas.setEraser(false); } }
            }, null);
        }
        if (p.equals("/width")) {
            return onUi(new Runnable() {
                @Override public void run() { if (w != null) A().canvas.setWidth(fl(w, 6)); }
            }, null);
        }
        if (p.equals("/eraser")) {
            return onUi(new Runnable() {
                @Override public void run() { A().canvas.setEraser("1".equals(on) || "true".equals(on)); }
            }, null);
        }
        if (p.equals("/pan")) {
            return onUi(new Runnable() {
                @Override public void run() { A().canvas.setPanMode("1".equals(on) || "true".equals(on)); }
            }, null);
        }
        if (p.equals("/zoom")) {
            return onUi(new Runnable() {
                @Override public void run() { A().canvas.zoomTo(fl(f, 1.5f)); }
            }, null);
        }
        if (p.equals("/view")) {
            return onUi(new Runnable() {
                @Override public void run() {
                    if (scale != null) A().canvas.setView(fl(scale, 1f), fl(tx, 0), fl(ty, 0));
                }
            }, null);
        }
        return "{\"ok\":false,\"error\":\"unknown endpoint " + escape(p) + "\"}";
    }

    private void applyStyle(String color, String width, String eraser) {
        if (color != null) { A().canvas.setColor(0xFF000000 | parseHex(color)); A().canvas.setEraser(false); }
        if (width != null) A().canvas.setWidth(fl(width, 6));
        if ("1".equals(eraser) || "true".equals(eraser)) A().canvas.setEraser(true);
        else if ("0".equals(eraser)) A().canvas.setEraser(false);
    }

    private String stateJson() {
        final String[] out = new String[1];
        final CountDownLatch latch = new CountDownLatch(1);
        main.post(new Runnable() {
            @Override public void run() { out[0] = A().stateJson(); latch.countDown(); }
        });
        try { latch.await(2, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        return out[0] == null ? "{\"ok\":false,\"error\":\"timeout\"}" : out[0];
    }

    /** 始终操作当前前台 Activity 实例（Activity 重建后旧引用会画到看不见的 CanvasView 上） */
    private MainActivity A() {
        MainActivity cur = MainActivity.current;
        return cur != null ? cur : activity;
    }

    private String onUi(final Runnable r, String okJson) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] state = new String[1];
        main.post(new Runnable() {
            @Override public void run() {
                try {
                    r.run();
                    state[0] = A().stateJson();
                } catch (Throwable t) {
                    state[0] = "{\"ok\":false,\"error\":\"" + escape(String.valueOf(t)) + "\"}";
                } finally { latch.countDown(); }
            }
        });
        latch.await(4, TimeUnit.SECONDS);
        if (quiet) return "{\"ok\":true}";
        if (state[0] != null) return state[0];
        return okJson != null ? okJson : "{\"ok\":false,\"error\":\"timeout\"}";
    }

    // ---------- 工具 ----------

    static String arg(String query, String key) {
        if (query == null) return null;
        for (String kv : query.split("&")) {
            int i = kv.indexOf('=');
            if (i <= 0) continue;
            if (kv.substring(0, i).equals(key)) {
                try { return java.net.URLDecoder.decode(kv.substring(i + 1), "UTF-8"); }
                catch (Exception e) { return kv.substring(i + 1); }
            }
        }
        return null;
    }

    static int parseHex(String s) {
        String t = s.startsWith("#") ? s.substring(1) : s;
        if (t.length() > 6) t = t.substring(t.length() - 6);
        try { return (int) Long.parseLong(t, 16); } catch (Exception e) { return 0x1A1A1A; }
    }

    static float fl(String s, float def) {
        if (s == null || s.isEmpty()) return def;
        try { return Float.parseFloat(s); } catch (Exception e) { return def; }
    }

    static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
