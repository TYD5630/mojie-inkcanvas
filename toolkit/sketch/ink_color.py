#!/usr/bin/env python3
# 彩色排线：按照片色相给每一笔记上色，直接画进墨界
import os, sys, math, random, urllib.request
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter, sobel
import trace as _trace

B = "http://127.0.0.1:8787"
# ---- 预设：PRESET=color_max 会读 presets.json 并覆盖下面的可调项 ----
import os as _os, json as _json
_P = {}
if _os.environ.get("PRESET"):
    try:
        _P = _json.load(open(_os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "presets.json")))[_os.environ["PRESET"]]
        print("preset", _os.environ["PRESET"], _P)
    except Exception as _e:
        print("preset load failed:", _e)
GAP_A, GAP_B = float(os.environ.get("GAP_A", _P.get("gap", [5.0, 3.4])[0])), float(os.environ.get("GAP_B", _P.get("gap", [5.0, 3.4])[1]))
ALPHA_A = float(os.environ.get("ALPHA_A", _P.get("alpha", [85, 150, 0.75])[0])); ALPHA_B = float(os.environ.get("ALPHA_B", _P.get("alpha", [85, 150, 0.75])[1])); ALPHA_P = float(os.environ.get("ALPHA_P", _P.get("alpha", [85, 150, 0.75])[2]))
HATCH_W = float(os.environ.get("HATCH_W", 2))
WHITE_SKIP = float(os.environ.get("WHITE_SKIP", 0.92))
JITTER = float(os.environ.get("JITTER", 1.0))
CHROMA = float(os.environ.get("CHROMA", 1.45))
DEPTH = os.environ.get("DEPTH", "0") == "1"        # 1=用单目深度决定排线方向（形体感）
DEPTH_MIX = float(os.environ.get("DEPTH_MIX", 0.55))  # 深度方向与原方向的混合比
NOWIRE = os.environ.get("NOWIRE", "0") == "1"
UNDER = os.environ.get("UNDER", "0") == "1"   # 有底图：暗部少画，避免糊成墨块   # 有底图时可关掉轮廓线
ANGJ = float(os.environ.get("ANGJ", 0))   # 每块角度抖动，破摩尔纹
GAP_FLOOR = float(os.environ.get("GAP_FLOOR", 1.6))
CROSS = float(os.environ.get("CROSS", 0))          # >0：对暗于该阈值的块追加正交层
OX, OY = 100, 200
LUM = float(os.environ.get('LUM', 0.82))      # 实测出图中位比源图暗 0.12，用它校准
EDGE2 = os.environ.get('EDGE2', '1') == '1'
T_MIN = float(os.environ.get('T_MIN', 0.20))
EDGE_FADE = float(os.environ.get('EDGE_FADE', 0.035))   # 外框渐隐带宽度（占边长比例）

def get(p):
    try: return urllib.request.urlopen(B+p, timeout=15).read().decode()
    except Exception: return ""

def send_batch(urls, per=40, workers=8):
    """走 /batch：一条 HTTP 跑多条命令（新版 App 才有）。失败则退回逐条。"""
    try:
        import http.client
        from urllib.parse import quote
    except Exception:
        return send(urls)
    cmds = [u.lstrip('/') for u in urls if u and not u.startswith('/clear')]
    head = [u for u in urls if u.startswith('/clear')]
    for h in head:
        get(h)
    groups = [cmds[i:i+per] for i in range(0, len(cmds), per)]
    def one(g):
        try:
            con = http.client.HTTPConnection("127.0.0.1", 8787, timeout=30)
            con.request("GET", "/batch?c=" + quote("|".join(g), safe=""))
            r = con.getresponse(); body = r.read().decode()
            con.close()
            return body
        except Exception as e:
            return "ERR"
    with ThreadPoolExecutor(max_workers=workers) as ex:
        res = list(ex.map(one, groups))
    ok = sum(1 for x in res if '"ok":true' in x)
    print("batch %d 组，成功 %d" % (groups.__len__(), ok))
    return res

_BATCH_OK = None

def send(urls, workers=8):
    """优先走 /batch（一次请求多条命令，实测快 8 倍），失败自动回退逐条。"""
    global _BATCH_OK
    if _BATCH_OK is None:
        _BATCH_OK = 'unknown endpoint' not in get("/batch?c=/state")
    if _BATCH_OK:
        head = [u for u in urls if u.startswith("/clear") or u.startswith("/tool") or u.startswith("/view")]
        body = [u for u in urls if u not in head]
        for u in head:
            get(u)
        groups = [body[i:i+40] for i in range(0, len(body), 40)]
        try:
            with ThreadPoolExecutor(max_workers=workers) as ex:
                list(ex.map(_post_batch, groups))
            return
        except Exception:
            _BATCH_OK = False
    with ThreadPoolExecutor(max_workers=workers) as ex:
        list(ex.map(get, urls))

def _post_batch(group):
    q = "/batch?c=" + urllib.parse.quote("|".join(group), safe="")
    return get(q)

def detect_face(im_rgb):
    """YuNet 人脸检测（含 5 点 landmark）。失败返回 None。"""
    try:
        import cv2
    except Exception:
        return None
    _cand = [os.path.join(os.environ.get("MODELS_DIR", ""), "yunet.onnx"),
             os.path.join(os.path.dirname(os.path.abspath(__file__)), "yunet.onnx"),
             os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "models", "yunet.onnx")]
    mp = next((x for x in _cand if os.path.exists(x)), _cand[1])
    if not os.path.exists(mp):
        return None
    try:
        det = cv2.FaceDetectorYN.create(mp, "", (320, 320), 0.6, 0.3, 5000)
        bgr = np.asarray(im_rgb)[:, :, ::-1].copy()
        h, w = bgr.shape[:2]
        det.setInputSize((w, h))
        n, faces = det.detect(bgr)
        if faces is None or not len(faces):
            return None
        fc = faces[0]
        x, y, fw, fh = [int(v) for v in fc[:4]]
        lm = [(float(fc[4+2*i]), float(fc[5+2*i])) for i in range(5)]
        return {"box": (x, y, x+fw, y+fh), "lm": lm, "h": h, "w": w}
    except Exception:
        return None

def detect_frame(im, thr=0.42, max_frac=0.10, solid=0.35):
    """只查贴着上/下边的实心暗条（空调、窗框、相机毛边）。左右不动——那是构图。
    返回 (top, bottom) 像素。"""
    w, h = im.size
    sc = 200.0/max(1, w)
    small = im.convert("L").resize((max(1, int(w*sc)), max(1, int(h*sc))))
    d = 1.0 - np.asarray(small, dtype=np.float64)/255.0
    H, W = d.shape

    def band(prof, rows_from_start):
        n = 0
        for i in range(len(prof)):
            if prof[i] > thr:
                n = i+1
            elif n > 0:
                break
        return n

    def solid_frac(rows_slice):
        seg = d[rows_slice]
        return float((seg > solid).mean()) if seg.size else 0.0

    t = 0
    n = band(d.mean(1), True)
    if n >= 3 and solid_frac(slice(0, n)) > 0.45:
        t = n
    b = 0
    n = band(d.mean(1)[::-1], False)
    if n >= 3 and solid_frac(slice(H-n, H)) > 0.45:
        b = n
    lim = int(H*max_frac)
    return int(round(min(t, lim)/sc)), int(round(min(b, lim)/sc))

_DCACHE = {}
def load_depth(src_path, TW, TH):
    """调 depth.py 的单目深度，缩放到画布尺寸；结果缓存到内存 + /tmp。"""
    key = (src_path, TW, TH)
    if key in _DCACHE: return _DCACHE[key]
    try:
        import depth as _d
    except Exception:
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        import depth as _d
    dn, ms, orig = _d.depth_map(src_path)
    im = Image.fromarray((dn * 255).astype(np.uint8)).resize((TW, TH), Image.BILINEAR)
    arr = np.asarray(im, dtype=np.float32) / 255.0
    print("depth %dx%d %.0fms" % (arr.shape[1], arr.shape[0], ms))
    _DCACHE[key] = arr
    return arr


def build(src, TW=int(os.environ.get('INK_TW', _P.get('TW', 1300)))):
    random.seed(9); np.random.seed(9)
    im = Image.open(src).convert("RGB")
    # 去掉贴边的黑条（否则会画成一条"黑边"）
    t, b = detect_frame(im)
    l = r = 0
    if os.environ.get("TRIM", "0") == "1" and (t or b or l or r):
        W0_, H0_ = im.size
        box = (l, t, W0_-r, H0_-b)
        if box[2]-box[0] > 40 and box[3]-box[1] > 40:
            print("trim edges", (t, b, l, r))
            im = im.crop(box)
    # 可选：按比例裁掉顶部黑边（窗框/空调/画框）
    tp = float(os.environ.get("TRIM_TOP_PCT", 0))
    if tp > 0:
        W0_, H0_ = im.size
        im = im.crop((0, int(H0_*tp), W0_, H0_))
        print("trim top %.0f%%" % (tp*100))
    W0, H0 = im.size
    TH = int(round(H0*TW/W0))
    im = im.resize((TW, TH), Image.LANCZOS)
    P = np.asarray(im, dtype=np.float64)/255.0
    r, g, b = P[...,0], P[...,1], P[...,2]
    L = 0.299*r+0.587*g+0.114*b
    d = 1.0-L
    lo, hi = np.quantile(d, 0.02), np.quantile(d, 0.985)
    med = float(np.median(L))
    gam = 1.0 if med < 0.55 else (0.78 if med < 0.75 else 0.62)   # 高调照片提亮暗部
    t = np.clip((d-lo)/max(1e-6, hi-lo), 0, 1)**gam
    PB = gaussian_filter(P, (4.0, 4.0, 0))      # 平滑色场，避免满覆盖时出现马赛克
    face = detect_face(im)
    fx1 = fy1 = fx2 = fy2 = -1
    if face:
        fx1, fy1, fx2, fy2 = face["box"]
        m = 0.35*(fx2-fx1)
        fx1 = int(fx1-m); fx2 = int(fx2+m)
        fy1 = int(fy1-0.45*(fy2-fy1)); fy2 = int(fy2+0.25*(fy2-fy1))
        _fm = np.zeros((TH, TW), dtype=float)
        _fm[max(0, fy1):min(TH, fy2), max(0, fx1):min(TW, fx2)] = 1.0
        facew = gaussian_filter(_fm, 26.0)          # 羽化，避免出现方块接缝
        facew = np.clip(facew / (facew.max() + 1e-9), 0, 1)
        print("face", face["box"], "lm", [(int(a), int(b)) for a, b in face["lm"]])
    # 背景（接近纯白）→ 纸白
    white = (P.min(2) > 0.93) & (P.max(2)-P.min(2) < 0.04)

    # 平滑方向场
    gx = sobel(gaussian_filter(L, 1.2), axis=1); gy = sobel(gaussian_filter(L, 1.2), axis=0)
    Jxx = gaussian_filter(gx*gx, 6); Jyy = gaussian_filter(gy*gy, 6); Jxy = gaussian_filter(gx*gy, 6)
    th = 0.5*np.arctan2(2*Jxy, Jxx-Jyy)
    th = 0.5*np.arctan2(gaussian_filter(np.sin(2*th), 5), gaussian_filter(np.cos(2*th), 5))
    coh = np.sqrt((Jxx-Jyy)**2+4*Jxy**2)/(Jxx+Jyy+1e-9)
    # 无结构区域：让排线跟着主光方向走（美术常识：光从哪来，调子往哪边压）
    gy2, gx2 = np.gradient(gaussian_filter(L, 9.0))
    wgt = np.hypot(gx2, gy2); wgt = wgt/(wgt.max()+1e-9)
    ldx = float((gx2*wgt).sum()); ldy = float((gy2*wgt).sum())
    lang = math.degrees(math.atan2(ldy, ldx + 1e-12))
    print("light %.1f deg" % lang)
    th = np.where(coh < 0.10, math.radians(lang + 90.0), th)
    if DEPTH:
        _dp = load_depth(src, TW, TH)
        _db = gaussian_filter(_dp, 2.5)
        _dgx = sobel(_db, axis=1); _dgy = sobel(_db, axis=0)
        _thd = np.arctan2(_dgy, _dgx)          # 深度梯度方向；排线取其 +90° = 沿等深线（贴形体）
        _mag = np.hypot(_dgx, _dgy)
        _mix = np.clip(DEPTH_MIX + 0.45 * (1.0 - np.clip(_mag / (_mag.max() + 1e-9) * 8, 0, 1)), 0, 1)
        # 环形插值（2θ 空间）避免 ±π 跳变
        _s2 = (1 - _mix) * np.sin(2 * th) + _mix * np.sin(2 * _thd)
        _c2 = (1 - _mix) * np.cos(2 * th) + _mix * np.cos(2 * _thd)
        th = 0.5 * np.arctan2(_s2, _c2)
        print("depth-mix %.2f" % float(_mix.mean()))

    items = []
    BS = int(os.environ.get('BS', 10)); STEP = int(os.environ.get('STEP', 6))
    for by in range(0, TH-BS, STEP):
        for bx in range(0, TW-BS, STEP):
            blk_t = float(t[by:by+BS, bx:bx+BS].mean())
            if float(white[by:by+BS, bx:bx+BS].mean()) > WHITE_SKIP: continue   # 只跳过纯白块，避免挖洞
            if blk_t < T_MIN: continue
            if face:
                w_ = facew[min(TH-1, by+BS//2), min(TW-1, bx+BS//2)]
                if w_ > 0.01:
                    blk_t = blk_t*(1.0 - 0.32*w_)   # 脸上羽化留白，靠线条
            col = PB[by:by+BS, bx:bx+BS].reshape(-1, 3).mean(0)
            lum = 0.299*col[0]+0.587*col[1]+0.114*col[2]
            # 色素：保留色相，压亮度（笔触要能压出调子）
            if UNDER:
                c0 = "%02X%02X%02X" % tuple((np.clip(col, 0, 1)*255).astype(int))
                gap = max(GAP_FLOOR, GAP_A-GAP_B*min(1.0, blk_t))
                a2 = int((ALPHA_A+ALPHA_B*min(1.0, blk_t)**ALPHA_P)*max(0.0, 1.0-1.15*blk_t))
                if a2 > 3:
                    ang0 = math.degrees(th[by+BS//2, bx+BS//2])+90.0
                    items.append(("hatch", bx, by, bx+BS, by+BS, ang0, gap, c0, a2))
                continue
            Lt = 0.10+0.62*lum                         # 目标亮度：跟随照片，压暗
            col = Lt + (col-lum)*CHROMA                  # 保留色相/彩度，只改明度
            col = np.clip((col-0.5)*1.10+0.5, 0, 1)
            col = 0.5 + (col-0.5)*0.98
            c = "%02X%02X%02X" % tuple((col*255).astype(int))
            # 贴边渐隐：靠近画框的笔触逐渐消失，避免出现"黑边"
            if EDGE_FADE > 0:
                cx_, cy_ = bx+BS/2.0, by+BS/2.0
                fx_ = min(cx_/(EDGE_FADE*TW), (TW-cx_)/(EDGE_FADE*TW))
                fy_ = min(cy_/(EDGE_FADE*TH), (TH-cy_)/(EDGE_FADE*TH))
                fade_ = max(0.0, min(1.0, min(fx_, fy_)))
                if fade_ <= 0.02:
                    continue
            ang = math.degrees(th[by+BS//2, bx+BS//2])+90.0
            if ANGJ > 0:
                ang += (random.random()-0.5)*2*ANGJ
            gap = max(GAP_FLOOR, GAP_A-GAP_B*min(1.0, blk_t))
            alpha = int((ALPHA_A+ALPHA_B*min(1.0, blk_t)**ALPHA_P)*LUM*(fade_ if EDGE_FADE > 0 else 1.0))
            items.append(("hatch", bx, by, bx+BS, by+BS, ang, gap, c, alpha))
            if CROSS > 0 and blk_t > CROSS:
                items.append(("hatch", bx, by, bx+BS, by+BS, ang + 90.0,
                              max(GAP_FLOOR, gap * 1.25), c, int(alpha * 0.55)))

    # 轮廓线（深色，压住结构）
    En = 21*gaussian_filter(L, 1.0)-20*gaussian_filter(L, 1.7)
    En = En/(np.abs(En).max()+1e-9)
    e = np.clip(-np.tanh(3.0*(En-0.04)), 0, 1)
    em = gaussian_filter(e, 14)
    edges = e > np.maximum(0.13, em*1.18)
    H, W = edges.shape
    tx, ty = _trace.edge_tangent_flow(L)
    def _keep(pts):
        if len(pts) < 3:
            return 0.0
        xs_ = [p[0] for p in pts]; ys_ = [p[1] for p in pts]
        if max(xs_)-min(xs_) + max(ys_)-min(ys_) < 9:      # 太短=黑点
            return 0.0
        mx_ = sum(xs_)/len(xs_); my_ = sum(ys_)/len(ys_)
        if white[min(int(my_), TH-1), min(int(mx_), TW-1)]:  # 纯白背景上的碎线
            return 0.0
        fx_ = min(mx_/(EDGE_FADE*TW), (TW-mx_)/(EDGE_FADE*TW)) if EDGE_FADE > 0 else 1.0
        fy_ = min(my_/(EDGE_FADE*TH), (TH-my_)/(EDGE_FADE*TH)) if EDGE_FADE > 0 else 1.0
        return max(0.0, min(1.0, min(fx_, fy_)))

    for pts, st in ([] if NOWIRE else _trace.trace_edges(e, edges, tx, ty, budget=2600, valid=coh > 0.18)):
        pts = _trace.simplify(pts, 0.5)
        f = _keep(pts)
        if f <= 0.05:
            continue
        items.append(("line", pts, "1A1A1A", int(165*f), 2))

    # 第二遍：更低阈值再追踪一遍，补斜边与细节
    if EDGE2:
        e2 = e > np.maximum(0.10, em * 1.02)
        for pts, st in _trace.trace_edges(e2.astype(float), e2 & ~edges, tx, ty, budget=1400, thr_keep=0.35, valid=coh > 0.22):
            pts = _trace.simplify(pts, 0.5)
            if len(pts) < 2:
                continue
            items.append(("line", pts, "2E2E2E", 120, 1))

    # 脸部细线：脸框放大 4 倍取 XDoG，landmark 处再加密
    if face and not NOWIRE:
        bx1, by1, bx2, by2 = [max(0, v) for v in (fx1, fy1, fx2, fy2)]
        bx2 = min(bx2, W); by2 = min(by2, H)
        if bx2-bx1 > 12 and by2-by1 > 12:
            crop = im.crop((bx1, by1, bx2, by2)).resize(((bx2-bx1)*4, (by2-by1)*4), Image.LANCZOS)
            Lf = np.asarray(crop.convert("L"), dtype=np.float64)/255.0
            Ef = 21*gaussian_filter(Lf, 1.4)-20*gaussian_filter(Lf, 2.4)
            Ef = Ef/(np.abs(Ef).max()+1e-9)
            ef = np.clip(-np.tanh(3.4*(Ef-0.03)), 0, 1)
            eb = ef > max(0.18, np.quantile(ef, 0.90))
            Hs, Ws = eb.shape
            fs = []
            for yy in range(Hs):
                xx = 0
                while xx < Ws:
                    if eb[yy, xx]:
                        x0 = xx
                        while xx < Ws and eb[yy, xx]: xx += 1
                        if xx-x0 >= 3: fs.append(((x0, yy), (xx-1, yy), xx-x0))
                    else: xx += 1
            for xx in range(Ws):
                yy = 0
                while yy < Hs:
                    if eb[yy, xx]:
                        y0 = yy
                        while yy < Hs and eb[yy, xx]: yy += 1
                        if yy-y0 >= 3: fs.append(((xx, y0), (xx, yy-1), yy-y0))
                    else: yy += 1
            fs.sort(key=lambda q: -q[2])
            for (x0, y0), (x1_, y1_), _ in fs[:900]:
                items.append(("line", [(bx1+x0/4.0, by1+y0/4.0), (bx1+x1_/4.0, by1+y1_/4.0)], "141414", 175, 1))

    return items, (TW, TH)

def build_urls(items):
    urls = []
    buckets = {}
    for it in items:
        if it[0] == "hatch":
            key = (it[-2], it[-1], 2)
        else:
            key = (it[2], it[3], it[4])
        buckets.setdefault(key, []).append(it)
    for (col, alpha, wid), grp in sorted(buckets.items(), key=lambda kv: (kv[0][2], kv[0][1])):
        urls.append("/color?c=%s&width=%d&alpha=%d" % (col, wid, alpha))
        for it in grp:
            if it[0] == "hatch":
                _, x1, y1, x2, y2, ang, gap, _, _ = it
                urls.append("/hatch?x1=%d&y1=%d&x2=%d&y2=%d&angle=%.1f&gap=%.1f&jitter=%.1f&color=%s&width=%.1f&alpha=%d"
                            % (OX+x1, OY+y1, OX+x2, OY+y2, ang, gap, JITTER, col, HATCH_W, alpha))
            else:
                urls.append("/stroke?pts=" + ";".join("%d,%d" % (OX+p[0], OY+p[1]) for p in it[1]))
    return urls

def push(items):
    urls = ["/view?scale=1&tx=0&ty=0", "/clear", "/tool?t=free&sym=0&brush=hard"] + build_urls(items)
    for i in range(0, len(urls), 140):
        send(urls[i:i+140])
    return get("/export")

if __name__ == "__main__":
    items, size = build(sys.argv[1])
    print("items", len(items), size)
    if "--push" in sys.argv:
        print(push(items))
