#!/usr/bin/env python3
# 墨界 v10：v1 的调子覆盖 + 平滑方向场（去方块感）+ 泳装青色 + 自适应轮廓
import sys, math, random, urllib.request
from concurrent.futures import ThreadPoolExecutor
from collections import Counter
import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter, sobel, binary_dilation

B = "http://127.0.0.1:8787"
OX, OY = 100, 200
CY = "2E9FB8"      # 泳装青

def get(p):
    try: return urllib.request.urlopen(B+p, timeout=15).read().decode()
    except Exception: return ""

def send(urls, workers=8):
    with ThreadPoolExecutor(max_workers=workers) as ex:
        list(ex.map(get, urls))

def build(src, TW=430):
    random.seed(5); np.random.seed(5)
    im = Image.open(src).convert("RGB")
    W0, H0 = im.size
    TH = int(round(H0*TW/W0))
    im = im.resize((TW, TH), Image.LANCZOS)
    a = np.asarray(im, dtype=np.float64)/255.0
    r, g, b = a[...,0], a[...,1], a[...,2]
    L = 0.299*r+0.587*g+0.114*b
    mx = a.max(2); mn = a.min(2)
    sat = np.where(mx > 1e-6, (mx-mn)/np.maximum(mx, 1e-6), 0)
    cyan = (b > r+0.05) & (b > 0.45) & (sat > 0.24)
    cyf = gaussian_filter(cyan.astype(float), 4.0)

    d = 1.0-L
    big = gaussian_filter(d, 18)
    loc = d-big
    def qn(x, lo, hi):
        a0, a1 = float(np.quantile(x[::3,::3], lo)), float(np.quantile(x[::3,::3], hi))
        return np.clip((x-a0)/max(1e-6, a1-a0), 0, 1)
    tg = qn(d, 0.03, 0.975)
    tl = qn(loc, 0.02, 0.98)

    # 平滑方向场
    gx = sobel(gaussian_filter(L, 1.2), axis=1); gy = sobel(gaussian_filter(L, 1.2), axis=0)
    Jxx = gaussian_filter(gx*gx, 7); Jyy = gaussian_filter(gy*gy, 7); Jxy = gaussian_filter(gx*gy, 7)
    th = 0.5*np.arctan2(2*Jxy, Jxx-Jyy)
    th = 0.5*np.arctan2(gaussian_filter(np.sin(2*th), 5), gaussian_filter(np.cos(2*th), 5))
    coh = np.sqrt((Jxx-Jyy)**2+4*Jxy**2)/(Jxx+Jyy+1e-9)
    th = np.where(coh < 0.10, math.radians(-42), th)

    # 自适应轮廓
    En = 21*gaussian_filter(L, 1.0)-20*gaussian_filter(L, 1.7)
    En = En/(np.abs(En).max()+1e-9)
    edge = np.clip(-np.tanh(3.4*(En-0.03)), 0, 1)
    em = gaussian_filter(edge, 14)
    edges = edge > np.maximum(0.15, em*1.30)
    cyb = binary_dilation(cyan, iterations=1) & ~cyan
    edges = edges | cyb

    ys, xs = np.nonzero(cyan)
    cy_top = int(ys.min()); cx0 = int(np.median(xs[ys < cy_top+50]))
    fx1, fx2 = cx0-58, cx0+58
    fy1, fy2 = max(0, cy_top-150), cy_top-6
    def in_face(bx, by, BS):
        return fx1 <= bx+BS//2 <= fx2 and fy1 <= by+BS//2 <= fy2

    items = []
    BS, STEP = 11, 6
    for by in range(0, TH-BS, STEP):
        for bx in range(0, TW-BS, STEP):
            blk = a[by:by+BS, bx:bx+BS]
            Lm = float(L[by:by+BS, bx:bx+BS].mean()); Ls = float(L[by:by+BS, bx:bx+BS].std())
            if Lm > 0.94: continue
            if Lm > 0.90 and Ls < 0.03: continue
            md = 0.34*float(tg[by:by+BS, bx:bx+BS].mean()) + 0.66*float(tl[by:by+BS, bx:bx+BS].mean())
            is_cy = float(cyf[by:by+BS, bx:bx+BS].mean()) > 0.35
            if is_cy: md = max(md, 0.34)
            if in_face(bx, by, BS):
                md *= 0.55                      # 脸上留白，靠线条
            if md < 0.16 and not is_cy: continue
            ang = math.degrees(th[by+BS//2, bx+BS//2])+90.0
            gap = max(1.7, 6.0-4.0*min(1.0, md))
            alpha = int(18+150*min(1.0, md)**1.25)
            v = int(188-160*min(1.0, md))
            items.append(("hatch", bx, by, bx+BS, by+BS, ang, gap,
                          CY if is_cy else "%02X%02X%02X" % (v, v, v), alpha))

    segs = []
    H, W = edges.shape
    for y in range(H):
        x = 0
        while x < W:
            if edges[y, x]:
                x0 = x
                while x < W and edges[y, x]: x += 1
                if x-x0 >= 4: segs.append(((x0, y), (x-1, y), x-x0))
            else: x += 1
    for x in range(W):
        y = 0
        while y < H:
            if edges[y, x]:
                y0 = y
                while y < H and edges[y, x]: y += 1
                if y-y0 >= 4: segs.append(((x, y0), (x, y-1), y-y0))
            else: y += 1
    segs.sort(key=lambda s: -s[2])
    for (x0, y0), (x1, y1), _ in segs[:2200]:
        mxp = (x0+x1)/2.0; myp = (y0+y1)/2.0
        if fx1-2 <= mxp <= fx2+2 and fy1-2 <= myp <= fy2+2:
            items.append(("line", [(x0, y0), (x1, y1)], "111111", 135, 1))
            continue
        items.append(("line", [(x0, y0), (x1, y1)], "1A1A1A", 165, 2))

    # 脸部细线：局部放大 3x 再取 XDoG 细轮廓，补眉眼神情
    if fx2 > fx1 and fy2 > fy1:
        from PIL import Image as _I
        crop = im.crop((fx1, fy1, fx2, fy2)).resize(((fx2-fx1)*6, (fy2-fy1)*6), _I.LANCZOS)
        Lf = np.asarray(crop.convert("L"), dtype=np.float64)/255.0
        Ef = 21*gaussian_filter(Lf, 1.6)-20*gaussian_filter(Lf, 2.6)
        Ef = Ef/(np.abs(Ef).max()+1e-9)
        ef = np.clip(-np.tanh(3.6*(Ef-0.02)), 0, 1)
        eb = ef > max(0.16, np.quantile(ef, 0.90))
        Hs, Ws = eb.shape
        fsegs = []
        for y in range(Hs):
            x = 0
            while x < Ws:
                if eb[y, x]:
                    x0 = x
                    while x < Ws and eb[y, x]: x += 1
                    if x-x0 >= 3: fsegs.append(((x0, y), (x-1, y), x-x0))
                else: x += 1
        for x in range(Ws):
            y = 0
            while y < Hs:
                if eb[y, x]:
                    y0 = y
                    while y < Hs and eb[y, x]: y += 1
                    if y-y0 >= 3: fsegs.append(((x, y0), (x, y-1), y-y0))
                else: y += 1
        fsegs.sort(key=lambda t: -t[2])
        fsegs = fsegs[:2000]
        short = []
        for (x0, y0), (x1, y1), ln in fsegs:
            if x0 == x1:   # 竖段：保留纵向但切短
                for yy in range(y0, y1, 10):
                    short.append(((x0, yy), (x0, min(y1, yy+9))))
            else:
                for xx in range(x0, x1, 14):
                    short.append(((xx, y0), (min(x1, xx+13), y0)))
        for (x0, y0), (x1, y1) in short:
            e = float(eb[min(max(int(y0),0), Hs-1), min(max(int(x0),0), Ws-1)])
            al = 120 if e < 0.45 else (180 if e < 0.75 else 225)
            items.append(("line", [(fx1+x0/6.0, fy1+y0/6.0), (fx1+x1/6.0, fy1+y1/6.0)], "111111", al, 1))
    return items, (TW, TH)

def preview(items, size, path, pad=12):
    W, H = size
    img = Image.new("RGB", (W+2*pad, H+2*pad), "white")
    dr = ImageDraw.Draw(img)
    for it in items:
        col = it[2] if it[0] == "line" else it[-2]
        alpha = it[3] if it[0] == "line" else it[-1]
        c = tuple(int(col[i:i+2], 16) for i in (0, 2, 4))
        c = tuple(int(255+(v-255)*alpha/255) for v in c)
        if it[0] == "hatch":
            _, x1, y1, x2, y2, ang, gap, _, _ = it
            a0 = math.radians(ang-90)
            cx, cy = (x1+x2)/2, (y1+y2)/2
            dx, dy = math.cos(a0), math.sin(a0)
            for k in range(-6, 7):
                px, py = cx-dy*k*gap, cy+dx*k*gap
                qx, qy = px+dx*9, py+dy*9
                dr.line([(max(x1, min(x2, px))+pad, max(y1, min(y2, py))+pad),
                         (max(x1, min(x2, qx))+pad, max(y1, min(y2, qy))+pad)], fill=c, width=1)
        else:
            dr.line([(p[0]+pad, p[1]+pad) for p in it[1]], fill=c, width=int(it[-1]*0.6) if len(it) > 4 else 1)
    img.save(path)

def push(items):
    urls = ["/clear", "/tool?t=free&sym=0&brush=hard"]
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
                urls.append("/hatch?x1=%d&y1=%d&x2=%d&y2=%d&angle=%.1f&gap=%.1f&jitter=1.1&color=%s&width=2&alpha=%d"
                            % (OX+x1, OY+y1, OX+x2, OY+y2, ang, gap, col, alpha))
            else:
                urls.append("/stroke?pts=" + ";".join("%d,%d" % (OX+p[0], OY+p[1]) for p in it[1]))
    for i in range(0, len(urls), 140):
        send(urls[i:i+140])
    return get("/export")

if __name__ == "__main__":
    src = sys.argv[1]
    items, size = build(src)
    print("items", len(items), Counter(i[0] for i in items), size)
    preview(items, size, "/root/prev_v16.png")
    if "--push" in sys.argv:
        print(push(items))
