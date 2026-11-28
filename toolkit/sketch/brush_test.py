#!/usr/bin/env python3
"""同一张图、同参数，只换笔刷，出一张对比图。
用法：python3 brush_test.py 图.jpg [TW]
"""
import sys, os, time
os.environ.setdefault("INK_TW", sys.argv[2] if len(sys.argv) > 2 else "700")
import ink_color as ic
import finish
from PIL import Image, ImageDraw, ImageFont

SRC = sys.argv[1]
TW = int(os.environ.get("INK_TW"))
BRUSHES = [("hard", "硬笔"), ("soft", "软笔"), ("neon", "霓虹"), ("pencil", "铅笔"),
           ("marker", "马克笔"), ("water", "水彩"), ("air", "喷枪")]

print("构建笔画…")
items, size = ic.build(SRC, TW)
print("items", len(items), size)

outs = []
for key, cn in BRUSHES:
    ic.get("/view?scale=1&tx=0&ty=0")
    ic.get("/clear")
    ic.get("/tool?t=free&sym=0"); ic.get("/brush?b=" + key)
    t0 = time.time()
    urls = ic.build_urls(items)
    ic.send(urls)
    r = ic.get("/export")
    dt = time.time() - t0
    path = r.split('"path":"')[-1].split('"')[0] if '"path"' in r else ""
    full = "/sdcard/" + path if path and not path.startswith("/") else path
    dst = "/root/br_%s.png" % key
    if os.path.exists(full):
        Image.open(full).convert("RGB").save(dst)
        finish.finish(dst, dst, 0.965, 1.035)
        outs.append((dst, cn, dt))
        print("  %-7s %.1fs -> %s" % (cn, dt, dst))
    else:
        print("  %-7s 导出失败 %s" % (cn, r[:80]))

# 拼图：3 列
IMW = 380
cols = 3
rows = (len(outs) + cols - 1) // cols
thumbs = []
for p, cn, dt in outs:
    im = Image.open(p)
    k = IMW / im.width
    thumbs.append((im.resize((IMW, int(im.height * k)), Image.LANCZOS), cn, dt))
lab = 26
cellH = max(t[0].height for t in thumbs) + lab
sheet = Image.new("RGB", (cols * (IMW + 10) + 10, rows * (cellH + 10) + 10), "white")
dr = ImageDraw.Draw(sheet)
try:
    fnt = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 15)
except Exception:
    fnt = None
for i, (t, cn, dt) in enumerate(thumbs):
    cx = 10 + (i % cols) * (IMW + 10)
    cy = 10 + (i // cols) * (cellH + 10)
    sheet.paste(t, (cx, cy))
    label = "%d %s  %.1fs" % (i + 1, cn, dt)
    dr.text((cx + 4, cy + t.height + 4), label, fill=(30, 30, 30), font=fnt)
sheet.save("/root/brush_sheet.png")
print("对比图 /root/brush_sheet.png", sheet.size)
