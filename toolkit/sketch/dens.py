#!/usr/bin/env python3
"""密度实验：同一图，多组 (gapfloor,width,cross) 出图并测空隙率。"""
import os, sys, time
import numpy as np
from PIL import Image
TW = int(os.environ.get("TW", "700"))
SRC = sys.argv[1] if len(sys.argv) > 1 else "girl_photo.png"
cases = [(1.6, 2.0, 0), (1.2, 2.6, 0), (1.0, 3.2, 0), (1.2, 3.0, 0.25)]
import importlib, ink_color
for gf, w, cr in cases:
    os.environ["GAP_FLOOR"] = str(gf); os.environ["HATCH_W"] = str(w); os.environ["CROSS"] = str(cr)
    importlib.reload(ink_color)
    ic = ink_color
    items, size = ic.build(SRC, TW)
    ic.get("/view?scale=1&tx=0&ty=0"); ic.get("/clear")
    ic.get("/tool?t=free&sym=0"); ic.get("/brush?b=water")
    t0 = time.time(); ic.send(ic.build_urls(items)); r = ic.get("/export"); dt = time.time()-t0
    p = r.split('"path":"')[-1].split('"')[0]; full = p if p.startswith("/") else "/sdcard/"+p
    tag = "g%.1f_w%.1f_c%.2f" % (gf, w, cr)
    dst = "/root/d_%s.png" % tag
    Image.open(full).convert("RGB").save(dst)
    a = np.asarray(Image.open(dst).convert("L"), dtype=float)/255
    ys, xs = np.nonzero(a < 0.99)
    if len(ys):
        y0,y1,x0,x1 = ys.min(),ys.max(),xs.min(),xs.max()
        box = a[y0:y1, x0:x1]
        void = float((box > 0.965).mean())     # 纸白残留 = 空隙
    else:
        void = 1.0
    print("%-16s %5.1fs 空隙率 %.3f 墨占比 %.3f items %d" % (tag, dt, void, float((a<0.9).mean()), len(items)))
