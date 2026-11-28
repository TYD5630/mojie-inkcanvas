#!/usr/bin/env python3
"""色差一致性检查：源图 vs 转绘图（或两版转绘之间）的 CIEDE2000 色差、色相偏移、分区统计。

用法：
  python3 colorcheck.py 源图 转绘图 [--out heat.png]
  python3 colorcheck.py 版A.png 版B.png            # 两版一致性对比
只依赖 numpy + PIL。
"""
import sys, json
import numpy as np
from PIL import Image


def srgb_to_lab(rgb):
    """rgb: float 0..1 (H,W,3) -> Lab (H,W,3)"""
    c = np.where(rgb <= 0.04045, rgb / 12.92, ((rgb + 0.055) / 1.055) ** 2.4)
    r_, g_, b_ = c[..., 0], c[..., 1], c[..., 2]
    X = 0.4124564 * r_ + 0.3575761 * g_ + 0.1804375 * b_
    Y = 0.2126729 * r_ + 0.7151522 * g_ + 0.0721750 * b_
    Z = 0.0193339 * r_ + 0.1191920 * g_ + 0.9503041 * b_
    xyz = np.stack([X / 0.95047, Y / 1.0, Z / 1.08883], -1)
    f = np.where(xyz > 0.008856, np.cbrt(xyz), (7.787 * xyz) + 16.0 / 116.0)
    L = 116 * f[..., 1] - 16
    a = 500 * (f[..., 0] - f[..., 1])
    b = 200 * (f[..., 1] - f[..., 2])
    return np.stack([L, a, b], -1)


def de2000(lab1, lab2):
    """CIEDE2000，逐像素"""
    L1, a1, b1 = lab1[..., 0], lab1[..., 1], lab1[..., 2]
    L2, a2, b2 = lab2[..., 0], lab2[..., 1], lab2[..., 2]
    C1 = np.hypot(a1, b1); C2 = np.hypot(a2, b2)
    Cm = (C1 + C2) / 2.0
    G = 0.5 * (1 - np.sqrt(Cm ** 7 / (Cm ** 7 + 25 ** 7)))
    a1p = (1 + G) * a1; a2p = (1 + G) * a2
    C1p = np.hypot(a1p, b1); C2p = np.hypot(a2p, b2)
    h1p = np.degrees(np.arctan2(b1, a1p)) % 360
    h2p = np.degrees(np.arctan2(b2, a2p)) % 360
    dLp = L2 - L1
    dCp = C2p - C1p
    dhp = h2p - h1p
    dhp = np.where(dhp > 180, dhp - 360, np.where(dhp < -180, dhp + 360, dhp))
    dhp = np.where(C1p * C2p == 0, 0, dhp)
    dHp = 2 * np.sqrt(C1p * C2p) * np.sin(np.radians(dhp) / 2)
    Lpm = (L1 + L2) / 2
    Cpm = (C1p + C2p) / 2
    hsum = h1p + h2p
    hdiff = np.abs(h1p - h2p)
    hpm = np.where(C1p * C2p == 0, hsum,
                   np.where(hdiff <= 180, hsum / 2, np.where(hsum < 360, (hsum + 360) / 2, (hsum - 360) / 2)))
    T = (1 - 0.17 * np.cos(np.radians(hpm - 30)) + 0.24 * np.cos(np.radians(2 * hpm))
         + 0.32 * np.cos(np.radians(3 * hpm + 6)) - 0.20 * np.cos(np.radians(4 * hpm - 63)))
    dtheta = 30 * np.exp(-(((hpm - 275) / 25) ** 2))
    Rc = 2 * np.sqrt(Cpm ** 7 / (Cpm ** 7 + 25 ** 7))
    Sl = 1 + (0.015 * (Lpm - 50) ** 2) / np.sqrt(20 + (Lpm - 50) ** 2)
    Sc = 1 + 0.045 * Cpm
    Sh = 1 + 0.015 * Cpm * T
    Rt = -np.sin(np.radians(2 * dtheta)) * Rc
    return np.sqrt((dLp / Sl) ** 2 + (dCp / Sc) ** 2 + (dHp / Sh) ** 2
                   + Rt * (dCp / Sc) * (dHp / Sh))


def prep(path, W=520):
    im = Image.open(path).convert("RGB")
    h = max(1, int(round(im.height * W / im.width)))
    return im.resize((W, h), Image.LANCZOS)


def hue_shift(lab1, lab2, mask):
    c1 = np.hypot(lab1[..., 1], lab1[..., 2]); c2 = np.hypot(lab2[..., 1], lab2[..., 2])
    mask = mask & (c1 > 8) & (c2 > 8)      # 近中性像素色相不稳定，不计入
    h1 = np.degrees(np.arctan2(lab1[..., 2], lab1[..., 1]))
    h2 = np.degrees(np.arctan2(lab2[..., 2], lab2[..., 1]))
    d = (h2 - h1 + 180) % 360 - 180
    return float(np.median(np.abs(d[mask]))) if mask.any() else float("nan")


def check(a_path, b_path, out=None):
    A = prep(a_path); B = prep(b_path).resize(A.size, Image.LANCZOS)
    a = np.asarray(A, dtype=np.float64) / 255.0
    b = np.asarray(B, dtype=np.float64) / 255.0
    labA = srgb_to_lab(a); labB = srgb_to_lab(b)
    dE = de2000(labA, labB)

    La = labA[..., 0] / 100.0
    mx = a.max(2); mn = a.min(2)
    sat = np.where(mx > 1e-6, (mx - mn) / np.maximum(mx, 1e-6), 0)
    paper = (La > 0.96) & (sat < 0.06)                      # 纸白/背景
    ink = ~paper
    skin = (sat > 0.12) & (La > 0.35) & (La < 0.92) & ink
    hair = (La < 0.22) & ink
    bg = paper

    def stat(m):
        if not m.any(): return None
        v = dE[m]
        return {"px": int(m.sum()), "median": round(float(np.median(v)), 2),
                "mean": round(float(v.mean()), 2), "p95": round(float(np.quantile(v, 0.95)), 2)}

    res = {
        "pairs": [a_path, b_path],
        "overall": stat(np.ones_like(dE, dtype=bool)),
        "ink": stat(ink), "paper": stat(paper),
        "skin": stat(skin), "hair": stat(hair),
        "hue_shift_deg": {"ink": round(hue_shift(labA, labB, ink), 1),
                          "skin": round(hue_shift(labA, labB, skin), 1),
                          "hair": round(hue_shift(labA, labB, hair), 1)},
        "chroma_ratio": round(float(np.median(np.hypot(labB[..., 1], labB[..., 2])[ink]
                                             / np.maximum(1e-6, np.hypot(labA[..., 1], labA[..., 2])[ink]))), 3),
        "lightness_ratio": round(float(np.median(labB[..., 0][ink] / np.maximum(1e-6, labA[..., 0][ink]))), 3),
    }
    if out:
        v = np.clip(dE / 20.0, 0, 1)
        img = np.zeros((*v.shape, 3))
        img[..., 0] = v                # 红=色差大
        img[..., 1] = 1 - v
        img[..., 2] = 0.15
        Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8)).save(out)
        res["heatmap"] = out
    return res


if __name__ == "__main__":
    a, b = sys.argv[1], sys.argv[2]
    out = None
    if "--out" in sys.argv:
        out = sys.argv[sys.argv.index("--out") + 1]
    print(json.dumps(check(a, b, out), ensure_ascii=False, indent=1))
