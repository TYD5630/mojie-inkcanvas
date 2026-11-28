#!/usr/bin/env python3
"""墨界里不靠照片画画：程序化线条作品。本幅：山脊 + 月 + 排线水面 + 排线球"""
import math, random, urllib.request

B = "http://127.0.0.1:8787"
def get(p):
    try: return urllib.request.urlopen(B+p, timeout=15).read().decode()
    except Exception: return ""
def send(urls, step=120):
    for i in range(0, len(urls), step):
        for u in urls[i:i+step]: get(u)
def stroke(pts, color, width=2.0, alpha=200):
    s = ";".join("%d,%d" % (int(x), int(y)) for x, y in pts)
    return ["/color?c=%s&width=%.1f&alpha=%d" % (color, width, alpha), "/stroke?pts="+s]

def ridge(x0, x1, base, amp, seed, n=44):
    """尖顶山脊：|sin|^0.55 造峰，随机起伏断对称"""
    random.seed(seed); pts=[]
    for i in range(n+1):
        u = i/n
        x = x0 + (x1-x0)*u
        peak = abs(math.sin(u*math.pi*random.uniform(2.2,3.4) + seed*0.7)) ** 0.55
        y = base - amp*peak*random.uniform(0.75,1.05)
        pts.append((x, y))
    return pts

def main():
    urls = ["/view?scale=1&tx=0&ty=0", "/unfill", "/clear", "/tool?t=free&sym=0", "/brush?b=hard"]
    W, H = 1500, 900
    horizon = 620

    # 远山三层：越远越淡
    for k, (base, amp, col, al, w) in enumerate([(470, 60, "9A9A9A", 90, 1.6),
                                                (540, 80, "6A6A6A", 130, 2.0),
                                                (610, 55, "2A2A2A", 200, 2.6)]):
        p = ridge(160, 1340, base, amp, 11+k*7)
        urls += stroke(p, col, w, al)
    # 地平线
    urls += stroke([(160, horizon), (1340, horizon)], "1A1A1A", 1.4, 120)

    # 月亮（细线圆，留白）
    cx, cy, R = 1150, 300, 78
    ring = [(cx+R*math.cos(a), cy+R*math.sin(a)) for a in [i*math.pi/30 for i in range(60)]]
    urls += stroke(ring+[ring[0]], "1A1A1A", 2.0, 210)

    # 水面：断续短线，越近越密越深（像倒影碎光）
    random.seed(5)
    y = horizon + 5
    while y < 850:
        t = min(1.0, (y - horizon) / 230.0)
        gap = max(3.5, 13 - 9.5*t)
        al = int(35 + 140*t)
        x = 170 + random.uniform(0, 40)
        while x < 1330:
            ln = random.uniform(25, 110) * (0.5 + t)
            if random.random() < 0.75:
                urls += stroke([(x, y), (x+ln, y + random.uniform(-2, 2))], "202020", 1.5, al)
            x += ln + random.uniform(15, 90) * (1.4 - t)
        y += gap

    # 右侧排线球（体积：沿形体走线）
    sx, sy, SR = 470, 300, 118
    ring2 = [(sx+SR*math.cos(a), sy+SR*math.sin(a)) for a in [i*math.pi/36 for i in range(72)]]
    urls += stroke(ring2+[ring2[0]], "1A1A1A", 2.4, 235)
    Lx, Ly = -0.6, -0.55
    nl = math.hypot(Lx, Ly); Lx, Ly = Lx/nl, Ly/nl
    for i in range(-SR, SR, 4):
        px, py = -Ly*i, Lx*i
        half = math.sqrt(max(0.0, SR*SR - i*i))
        ax, ay = sx+px-Lx*half, sy+py-Ly*half
        bx, by = sx+px+Lx*half, sy+py+Ly*half
        d = (((ax+bx)/2 - sx)*Lx + ((ay+by)/2 - sy)*Ly) / SR
        t = max(0.0, min(1.0, (d+0.15)/1.15))
        if t < 0.12: continue
        urls += stroke([(ax, ay), (bx, by)], "1C1C1C", 1.4, int(24+150*t))

    # 三只飞鸟
    for (bx0, by0, s) in [(880, 210, 1.0), (930, 240, 0.75), (1010, 195, 0.6)]:
        urls += stroke([(bx0-14*s, by0), (bx0, by0-8*s), (bx0+14*s, by0)], "1A1A1A", 1.6, 190)

    send(urls)
    print(get("/export"))

if __name__ == "__main__":
    main()
