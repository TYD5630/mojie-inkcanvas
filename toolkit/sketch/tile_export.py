#!/usr/bin/env python3
"""分块导出：把墨界画布按块渲染再拼成大图，突破 exportBitmap 的 3000px 上限。

用法：
    python3 tile_export.py out.png [scale=1.0] [tile=1400] [pad=0]
说明：
    scale=1.0 表示 1 世界像素 = 1 输出像素；要 2 倍清晰度用 scale=2。
    最终尺寸 = 内容包围盒 × scale，只受手机的每块位图内存与拼接端内存限制。
"""
import sys, json, time, urllib.request, os
from PIL import Image

B = "http://127.0.0.1:8787"


def get(p, t=120):
    return json.loads(urllib.request.urlopen(B + p, timeout=t).read().decode())


def tile(x, y, w, h, scale=1.0, dst=None):
    r = get("/tile?x=%d&y=%d&w=%d&h=%d&scale=%.3f" % (x, y, w, h, scale))
    if not r.get("ok"):
        raise RuntimeError("tile 失败: %s（App 需为 3.2+ 才有 /tile）" % r)
    path = r["path"]
    if not path.startswith("/"):
        path = "/sdcard/" + path
    # App 侧文件名只精确到秒，同一秒内多块会重名 → 立刻改名搬走，避免读到上一块
    if dst:
        import shutil
        shutil.move(path, dst)
        return dst
    return path


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "/root/tiled.png"
    scale = float(sys.argv[2]) if len(sys.argv) > 2 else 1.0
    TS = int(sys.argv[3]) if len(sys.argv) > 3 else 1400      # 每块世界像素
    pad = int(sys.argv[4]) if len(sys.argv) > 4 else 24
    OV = 24                                                  # 块间重叠，消接缝

    r = get("/rect")
    if not r.get("ok"):
        print("画布为空"); return
    x0 = r["x"] - pad; y0 = r["y"] - pad
    W = r["w"] + 2 * pad; H = r["h"] + 2 * pad
    cols = (W + TS - 1) // TS
    rows = (H + TS - 1) // TS
    ow, oh = int(W * scale), int(H * scale)
    print("内容 %dx%d → 输出 %dx%d，%d×%d=%d 块，每块 %dpx" %
          (W, H, ow, oh, cols, rows, cols * rows, TS))
    os.makedirs("/root/tiles", exist_ok=True)
    canvas = Image.new("RGB", (ow, oh), (250, 249, 246))
    t0 = time.time()
    for cy in range(rows):
        for cx in range(cols):
            wx, wy = x0 + cx * TS, y0 + cy * TS
            ww = min(TS + OV, x0 + W - wx); hh = min(TS + OV, y0 + H - wy)
            dst = "/root/tiles/t_%d_%d.png" % (cx, cy)
            p = tile(wx, wy, ww, hh, scale, dst)
            im = Image.open(p).convert("RGB")
            canvas.paste(im, (int((wx - x0) * scale), int((wy - y0) * scale)))
            print("  块 %d,%d  %dx%d  -> %s" % (cx, cy, ww, hh, os.path.basename(p)))
    canvas.save(out, optimize=False)
    print("完成 %s  %dx%d  %.1fMB  用时 %.1fs" %
          (out, ow, oh, os.path.getsize(out) / 1e6, time.time() - t0))


if __name__ == "__main__":
    main()
