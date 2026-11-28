#!/usr/bin/env python3
"""ETF（边缘切向流）追踪：把边缘画成沿切线走的折线，能覆盖斜边/曲线边。
横竖扫描只能吃到水平/垂直线，这是覆盖率卡在 80% 的原因。
"""
import numpy as np
from scipy.ndimage import gaussian_filter


def edge_tangent_flow(L, sigma=1.2, smooth=2.0, iters=3):
    """返回单位切向量场 (tx, ty)（沿边缘方向走）。"""
    gx = gaussian_filter(L, sigma, order=(0, 1))
    gy = gaussian_filter(L, sigma, order=(1, 0))
    mag = np.hypot(gx, gy) + 1e-9
    # 梯度垂直于边缘，切线 = 梯度旋转 90°
    tx, ty = -gy / mag, gx / mag
    for _ in range(iters):
        sx = gaussian_filter(tx, smooth)
        sy = gaussian_filter(ty, smooth)
        n = np.hypot(sx, sy) + 1e-9
        sx, sy = sx / n, sy / n
        # 符号对齐，避免相消
        flip = (sx * tx + sy * ty) < 0
        sx[flip] *= -1
        sy[flip] *= -1
        tx, ty = sx, sy
    return tx, ty


def _sample(field, x, y):
    H, W = field.shape
    xi = int(round(x)); yi = int(round(y))
    if xi < 0 or yi < 0 or xi >= W or yi >= H:
        return 0.0
    return float(field[yi, xi])


def trace_edges(e, edges, tx, ty, thr_keep=0.45, min_len=8, max_len=70, step=1.0, budget=2600, valid=None):
    """从强边缘点出发沿切线追踪折线。返回 [(pts_list, strength), ...]。"""
    H, W = e.shape
    visited = np.zeros((H, W), dtype=bool)
    if valid is not None:
        edges = edges & valid
    ys, xs = np.nonzero(edges)
    order = np.argsort(-e[ys, xs])
    ys, xs = ys[order], xs[order]
    out = []
    for y0, x0 in zip(ys, xs):
        if visited[y0, x0]:
            continue
        strength = float(e[y0, x0])
        keep = thr_keep * max(0.05, strength)
        pts = [(float(x0), float(y0))]
        for sgn in (1.0, -1.0):
            x, y = float(x0), float(y0)
            for _ in range(max_len):
                u = _sample(tx, x, y) * sgn
                v = _sample(ty, x, y) * sgn
                n = (u * u + v * v) ** 0.5
                if n < 1e-6:
                    break
                x += step * u / n
                y += step * v / n
                if x < 1 or y < 1 or x >= W - 1 or y >= H - 1:
                    break
                if _sample(e, x, y) < keep:
                    break
                if sgn > 0:
                    pts.append((x, y))
                else:
                    pts.insert(0, (x, y))
        if len(pts) < min_len:
            continue
        # 标记附近已用，避免重复描同一条边
        for (px, py) in pts:
            xi, yi = int(round(px)), int(round(py))
            visited[max(0, yi - 1):yi + 2, max(0, xi - 1):xi + 2] = True
        out.append((pts, strength))
        if len(out) >= budget:
            break
    return out


def simplify(pts, tol=0.6):
    """Douglas-Peucker 抽稀，减少点数（笔顺/请求都省）。"""
    if len(pts) < 3:
        return pts
    import math
    def dp(a, b):
        if b - a < 2:
            return [a, b]
        x1, y1 = pts[a]; x2, y2 = pts[b]
        dx, dy = x2 - x1, y2 - y1
        L = math.hypot(dx, dy) + 1e-9
        dmax, idx = -1, a
        for i in range(a + 1, b):
            px, py = pts[i]
            d = abs(dy * (px - x1) - dx * (py - y1)) / L
            if d > dmax:
                dmax, idx = d, i
        if dmax > tol:
            return dp(a, idx)[:-1] + dp(idx, b)
        return [a, b]
    idxs = dp(0, len(pts) - 1)
    return [pts[i] for i in idxs]


if __name__ == "__main__":
    import sys
    from PIL import Image
    im = Image.open(sys.argv[1]).convert("L").resize((300, 420))
    L = np.asarray(im, dtype=np.float64) / 255.0
    En = 21 * gaussian_filter(L, 1.0) - 20 * gaussian_filter(L, 1.7)
    En /= np.abs(En).max() + 1e-9
    e = np.clip(-np.tanh(3.0 * (En - 0.04)), 0, 1)
    edges = e > np.maximum(0.13, gaussian_filter(e, 14) * 1.18)
    tx, ty = edge_tangent_flow(L)
    pl = trace_edges(e, edges, tx, ty)
    print("polylines", len(pl), "点数", sum(len(p) for p, _ in pl))
