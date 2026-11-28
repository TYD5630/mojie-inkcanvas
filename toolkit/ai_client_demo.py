#!/usr/bin/env python3
"""最小 AI 客户端：只读 /openapi.json，然后自己构图。
教训：/hatch 不吃 color 参数，颜色必须先用 /color 设好。"""
import json, math, sys, urllib.request

def find_base():
    for p in (8787, 8788, 8789, 8790, 8791):
        try:
            urllib.request.urlopen(f"http://127.0.0.1:{p}/state", timeout=1); return f"http://127.0.0.1:{p}"
        except Exception: pass
    sys.exit("找不到服务")

B = find_base()
def call(p):
    with urllib.request.urlopen(B + p, timeout=25) as r: return json.loads(r.read().decode())

spec = call("/openapi.json")
print(f"[发现] {spec['info']['title']} v{spec['info']['version']} · {len(spec['paths'])} 端点")

call("/view?scale=1&tx=0&ty=0")
for i in range(3): call(f"/layer?i={i}"); call("/clear")
call("/layer?i=0")
print("[准备] 已清空", call("/state")["strokes"], "笔")

_cur = None
def ink(color):
    global _cur
    if color != _cur: call(f"/color?c={color}"); _cur = color

def L(pts, color, w=2):
    ink(color)
    s = ";".join(f"{x:.0f},{y:.0f}" for x, y in pts)
    call(f"/stroke?pts={s}&width={w}")

def seg(x1, y1, x2, y2, color, w=2):
    """直线：/stroke 会平滑多段折线，直角必须走 /line"""
    ink(color)
    call(f"/line?x1={x1:.0f}&y1={y1:.0f}&x2={x2:.0f}&y2={y2:.0f}&width={w}")

def rect(x0, y0, x1, y1, color, w=3):
    ink(color)
    call(f"/shape?kind=rect&x1={x0:.0f}&y1={y0:.0f}&x2={x1:.0f}&y2={y1:.0f}&width={w}")

def fill_disc(cx, cy, r, color, gap=10, ang=-25, w=1.5):
    """圆内平行弦填充（/hatch 不吃颜色，自己算）"""
    a = math.radians(ang); dx, dy = math.cos(a), math.sin(a)
    t = -r
    while t <= r:
        ox, oy = cx - dy * t, cy + dx * t
        h = math.sqrt(max(0.0, r*r - t*t)) - 1.5
        if h > 2: seg(ox - dx*h, oy - dy*h, ox + dx*h, oy + dy*h, color, w)
        t += gap

INK, SUN, RIDGE, BARK, WALL, ROOF = "1A1A1A", "C25A24", "4A5F52", "3A2E24", "A88B6A", "7A4B3A"

print("[绘制] 月…", end=" ", flush=True)
fill_disc(1120, 430, 118, SUN, gap=9, ang=35)
print("山…", end=" ", flush=True)
far  = [(40, 900), (300, 640), (470, 820), (640, 560), (860, 830), (1090, 700), (1400, 940)]
near = [(40, 1010), (250, 860), (520, 980), (800, 830), (1120, 960), (1400, 880)]
L(far, INK, 3); L(near, INK, 2.4)
for k in range(1, 5):                       # 山体等高线（稀疏排线感）
    off = k * 26
    L([(x, y + off) for x, y in far], RIDGE, 1.2)
    L([(x, y + off * 0.7) for x, y in near], RIDGE, 1.2)
print("地面…", end=" ", flush=True)
seg(40, 1040, 1400, 1020, INK, 3)
y = 1080
while y < 1560:
    seg(60, y, 1380, y - 6, RIDGE, 1.0); y += 46
print("屋…", end=" ", flush=True)
rect(500, 1180, 900, 1470, INK, 3)
seg(470, 1180, 700, 1000, INK, 3); seg(700, 1000, 930, 1180, INK, 3)
rect(818, 915, 866, 1035, INK, 2)   # 烟囱（矩形，别用三点折线）
seg(640, 1470, 640, 1300, INK, 2.4); seg(640, 1300, 770, 1300, INK, 2.4); seg(770, 1300, 770, 1470, INK, 2.4)
rect(530, 1235, 610, 1295, INK, 2)
for x in range(515, 895, 22):                # 墙面竖排线
    seg(x, 1195, x, 1455, WALL, 1.0)
print("树…", end=" ", flush=True)
for cx, cy, r in ((300, 1200, 92), (1140, 1240, 74)):
    fill_disc(cx, cy - r * 1.25, r, "2E4632", gap=8, ang=15)
    seg(cx, cy - r * 0.35, cx, cy + 110, BARK, 4)
print("云与鸟…", end=" ", flush=True)
for bx, by in ((360, 600), (450, 545), (545, 620), (980, 560), (1060, 610)):
    L([(bx - 26, by + 9), (bx, by - 8), (bx + 26, by + 9)], INK, 2)

st = call("/state"); print(f"\n[完成] {st['strokes']} 笔 · zoom {st['zoom']:.3f}")
print("[导出]", call("/export").get("path"))
