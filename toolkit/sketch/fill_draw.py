#!/usr/bin/env python3
"""底图填充 + 排线：把照片作为 App 底层填充（零空隙），再在上面叠排线。
用法：python3 fill_draw.py 图.jpg [TW]
需要 App 3.3+（/fill 端点）。
"""
import os, sys, shutil, urllib.request, json
import numpy as np
from PIL import Image

B = "http://127.0.0.1:8787"
APPDIR = "/sdcard/Android/data/com.dsh.inkcanvas/files"


def get(p):
    try:
        return urllib.request.urlopen(B + p, timeout=20).read().decode()
    except Exception as e:
        return "ERR " + str(e)


def main():
    src = sys.argv[1]
    TW = int(sys.argv[2]) if len(sys.argv) > 2 else 1300
    import ink_color as ic

    items, size = ic.build(src, TW)
    TWp, THp = size
    # 1) 底图：把源图缩到与画布同尺寸，放进 App 私有目录
    im = Image.open(src).convert("RGB").resize((TWp, THp), Image.LANCZOS)
    a = np.asarray(im, dtype=np.float32) / 255.0
    a = float(__import__("os").environ.get("BASE_MIN", 0.22)) + a * (1.0 - float(__import__("os").environ.get("BASE_MIN", 0.22)))
    im = Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8))
    import io, http.client
    buf = io.BytesIO(); im.save(buf, "PNG"); data = buf.getvalue()
    conn = http.client.HTTPConnection("127.0.0.1", 8787, timeout=60)
    conn.request("POST", "/fill?x=%d&y=%d&w=%d&h=%d" % (ic.OX, ic.OY, TWp, THp), body=data,
                 headers={"Content-Type": "image/png", "Content-Length": str(len(data))})
    r = conn.getresponse().read().decode(); conn.close()
    print("/fill", len(data), "bytes ->", r)
    if '"ok":true' not in r:
        print("填充失败，App 需要 3.3+")
        return

    # 3) 排线（密度可以适当降低，因为底图已经铺满）
    ic.get("/view?scale=1&tx=0&ty=0")
    ic.get("/clear")            # 注意：clear 不会清底图
    ic.get("/tool?t=free&sym=0"); ic.get("/brush?b=pencil")
    urls = ic.build_urls(items)
    urls = [u for u in urls if not u.startswith("/clear")]
    ic.send(urls)
    print("导出", get("/export"))


if __name__ == "__main__":
    main()
