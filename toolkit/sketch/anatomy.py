#!/usr/bin/env python3
"""美术/摄影知识 → 可计算量：光源方向、人脸定位、三分构图、三值压缩。
纯 numpy + scipy + PIL，不依赖 cv2/skimage。
"""
import numpy as np
from scipy.ndimage import gaussian_filter, label, binary_opening, binary_closing, binary_fill_holes


def light_direction(L, blur=9.0):
    """估计画面主光方向（图像平面内）。返回 (dx, dy, 角度°)，dx>0 表示光从右侧来，dy>0 表示光从下方来。"""
    B = gaussian_filter(L, blur)
    gy, gx = np.gradient(B)
    w = np.hypot(gx, gy)
    w = w / (w.max() + 1e-9)
    # 亮度上升方向 ≈ 朝光源方向
    dx = float((gx * w).sum()); dy = float((gy * w).sum())
    n = float(np.hypot(dx, dy)) + 1e-9
    return dx / n, dy / n, float(np.degrees(np.arctan2(dy, dx)))


def skin_mask(P):
    r, g, b = P[..., 0], P[..., 1], P[..., 2]
    mx = P.max(2); mn = P.min(2)
    sat = np.where(mx > 1e-6, (mx - mn) / np.maximum(mx, 1e-6), 0)
    m = (r > 0.30) & (r >= g) & (g >= b) & (r - b > 0.06) & (sat > 0.10) & (sat < 0.75)
    return binary_closing(m, np.ones((5, 5)))


def find_face(P, L):
    """用「肤色大块 + 位于画面偏上」定脸，再用暗块找眼/嘴。返回 dict 或 None。"""
    H, W = L.shape
    sk = skin_mask(P)
    lab, n = label(sk)
    if n == 0:
        return None
    best, best_score = None, -1
    for i in range(1, n + 1):
        ys, xs = np.nonzero(lab == i)
        if len(ys) < 0.001 * H * W:
            continue
        cy = ys.mean() / H
        score = len(ys) * (1.0 - 0.9 * cy)      # 越大、越靠上越像脸
        if score > best_score:
            best_score, best = score, (ys, xs)
    if best is None:
        return None
    ys, xs = best
    # 脸只在候选区域的上部：取最上面 45% 的纵向范围
    y_top, y_bot = ys.min(), ys.max()
    head_y1 = y_top
    head_y2 = y_top + int(0.45 * (y_bot - y_top))
    sel = ys <= head_y2
    if sel.sum() < 200:
        return None
    ys2, xs2 = ys[sel], xs[sel]
    x1, x2 = int(xs2.min()), int(xs2.max())
    y1, y2 = int(ys2.min()), int(ys2.max())
    # 收一点边，避免吃到头发
    fw, fh = x2 - x1, y2 - y1
    x1 += int(0.12 * fw); x2 -= int(0.12 * fw)
    y1 += int(0.10 * fh); y2 -= int(0.05 * fh)
    if x2 - x1 < 12 or y2 - y1 < 12:
        return None
    box = (x1, y1, x2, y2)
    # 眼/嘴：脸框内侧的暗块
    crop = L[y1:y2, x1:x2]
    thr = float(np.quantile(crop, 0.12))
    dark = binary_opening(crop < thr, np.ones((2, 2)))
    lab2, n2 = label(dark)
    blobs = []
    for i in range(1, n2 + 1):
        ys3, xs3 = np.nonzero(lab2 == i)
        if len(ys3) < 6:
            continue
        blobs.append((float(xs3.mean()), float(ys3.mean()), len(ys3)))
    eyes = [b for b in blobs if 0.20 < b[1] / crop.shape[0] < 0.55]
    eyes.sort(key=lambda b: -b[2])
    mouth = [b for b in blobs if b[1] / crop.shape[0] > 0.62]
    mouth.sort(key=lambda b: -b[2])
    return {
        "box": box,
        "eyes": [(x1 + e[0], y1 + e[1]) for e in eyes[:2]],
        "mouth": (x1 + mouth[0][0], y1 + mouth[0][1]) if mouth else None,
        "area": fw * fh,
    }


def thirds(P, face=None):
    """构图建议：返回主体质心相对三分线的位置（-1..1，0 表示在中心）。"""
    L = 0.299 * P[..., 0] + 0.587 * P[..., 1] + 0.114 * P[..., 2]
    sal = 1.0 - L
    if face:
        x1, y1, x2, y2 = face["box"]
        sal[max(0, y1):y2, max(0, x1):x2] *= 2.0
    H, W = L.shape
    ys, xs = np.mgrid[0:H, 0:W]
    m = sal.sum() + 1e-9
    cx = float((xs * sal).sum() / m) / W
    cy = float((ys * sal).sum() / m) / H
    return {"cx": cx, "cy": cy,
            "dx_from_third": cx - 1 / 3.0, "dy_from_third": cy - 1 / 3.0}


def value3(L, lo=0.86, hi=0.28):
    """三值压缩（notan）：亮/中/暗 三档，模拟版画的黑白灰结构。"""
    t = np.full(L.shape, 0.5)
    t[L >= lo] = 0.0
    t[L <= hi] = 1.0
    return t


if __name__ == "__main__":
    import sys
    from PIL import Image
    im = Image.open(sys.argv[1]).convert("RGB")
    im.thumbnail((600, 900))
    P = np.asarray(im, dtype=np.float64) / 255.0
    L = 0.299 * P[..., 0] + 0.587 * P[..., 1] + 0.114 * P[..., 2]
    dx, dy, ang = light_direction(L)
    f = find_face(P, L)
    print("light dir", round(dx, 3), round(dy, 3), round(ang, 1), "deg")
    print("face", f["box"] if f else None, "eyes", f["eyes"] if f else None, "mouth", f["mouth"] if f else None)
    print("composition", {k: round(v, 3) for k, v in thirds(P, f).items()})
