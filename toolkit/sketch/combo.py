#!/usr/bin/env python3
# 两张并排画进同一个画布：左=站立，右=床上
import sys, os
sys.path.insert(0, '/root/android-kit/projects/sketch')
os.environ['INK_TW'] = os.environ.get('TW','1300')
import ink_color as ic

def draw(src, ox, oy, clear=False, tool=False):
    ic.OX, ic.OY = ox, oy
    items, size = ic.build(src)
    urls = []
    if tool:
        urls += ["/clear", "/tool?t=free&sym=0&brush=hard"]
    urls += ic.push_urls(items) if hasattr(ic, "push_urls") else []
    return items, size

if __name__ == "__main__":
    W = int(os.environ.get("TW","1300"))
    files = [("girl2_a.jpg", 100, 0.055), ("girl2_b.jpg", 100+W+180, 0.0)]
    ic.get("/clear")
    import time as _t, json as _j
    for _ in range(20):
        st = _j.loads(ic.get("/state"))
        if abs(st.get("zoom", 1) - 1.0) < 0.01: break
        ic.get("/zoom?f=1"); _t.sleep(0.3)
    print("zoom", st.get("zoom"))
    all_urls = ["/tool?t=free&sym=0&brush=hard"]
    for f, ox, trim in files:
        ic.OX, ic.OY = ox, 200
        os.environ["TRIM_TOP_PCT"] = str(trim)
        items, size = ic.build(f)
        print(f, len(items), size, "at x=", ox)
        all_urls += ic.build_urls(items)
    n = 0
    for i in range(0, len(all_urls), 150):
        ic.send(all_urls[i:i+150]); n += 1
    print("batches", n)
    print(ic.get("/export"))
