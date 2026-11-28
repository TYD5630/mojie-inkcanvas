#!/usr/bin/env python3
"""底片增强：给「逆光 / 高光溢出 / 暗部死黑」的照片做一版更耐看的底图。
用法：python3 enhance.py 原图 [输出.png] [放大倍数=2]
步骤：灰世界白平衡 → 高光滚降 → 暗部提亮 → 局部对比 → 轻锐化 + Lanczos 放大
"""
import sys
import numpy as np
from PIL import Image, ImageFilter
from scipy.ndimage import gaussian_filter


def _lum(a):
    return 0.299 * a[..., 0] + 0.587 * a[..., 1] + 0.114 * a[..., 2]


def white_balance(a, strength=0.6):
    m = a.reshape(-1, 3).mean(0)
    g = m.mean()
    gain = (g / np.maximum(m, 1e-6)) ** strength
    return np.clip(a * gain, 0, 4)


def tone(a, k=0.55, lift=0.03, s_curve=0.22, keep_white=0.985):
    """Reinhard 高光压缩（1 映射到 1，白底不变）+ 暗部轻抬 + 中调 S 曲线。"""
    out = a * (1.0 + k) / (1.0 + k * a)          # 高光滚降且不整体压暗
    L = _lum(out)[..., None]
    L2 = L * (1.0 - s_curve) + s_curve * (L * L * (3 - 2 * L))   # smoothstep 中调
    L2 = L2 + lift * (1.0 - np.clip(L2, 0, 1))    # 暗部轻抬
    ratio = np.where(L > 1e-6, L2 / np.maximum(L, 1e-6), 1.0)
    out = np.clip(out * ratio, 0, 1)
    # 高光肩部：把 0.86~0.99 的“临界白”压下来一点，让皮肤高光重新有层次；纯白仍留白
    L3 = _lum(out)[..., None]
    shoulder = np.clip((L3 - 0.86) / 0.13, 0, 1) * (L3 < keep_white)
    L4 = L3 - 0.10 * shoulder ** 1.5
    out = out * np.where(L3 > 1e-6, L4 / np.maximum(L3, 1e-6), 1.0)
    w = (L > keep_white).astype(np.float32)
    out = out * (1 - w) + np.maximum(out, keep_white) * w
    return np.clip(out, 0, 1)


def local_contrast(a, sigma=14, amount=0.45):
    L = _lum(a)[..., None]
    det = L - gaussian_filter(L, (sigma, sigma, 0))
    # 只在中暗部加对比，亮部别过火
    w = np.clip(1.0 - L * 0.7, 0, 1)
    return np.clip(a + det * amount * w, 0, 1)


def saturate(a, s=1.08):
    L = _lum(a)[..., None]
    return np.clip(L + (a - L) * s, 0, 1)


def enhance(path, out=None, scale=2):
    im = Image.open(path).convert("RGB")
    a = np.asarray(im, dtype=np.float32) / 255.0
    a = white_balance(a, 0.25)
    a = tone(a)
    a = local_contrast(a, 14, 0.30)
    a = saturate(a, 1.05)
    im2 = Image.fromarray((a * 255).astype(np.uint8))
    if scale and scale != 1:
        im2 = im2.resize((im2.width * scale, im2.height * scale), Image.LANCZOS)
        im2 = im2.filter(ImageFilter.UnsharpMask(radius=2, percent=45, threshold=3))
    if out:
        im2.save(out)
    return im2


def stats(path_or_img):
    im = Image.open(path_or_img).convert("RGB") if isinstance(path_or_img, str) else path_or_img
    a = np.asarray(im, dtype=np.float32) / 255.0
    L = _lum(a)
    return {
        "mean": round(float(L.mean()), 3),
        "std": round(float(L.std()), 3),
        "高光溢出%": round(float((L > 0.99).mean() * 100), 2),
        "暗部死黑%": round(float((L < 0.02).mean() * 100), 2),
        "饱和": round(float(np.abs(a.max(2) - a.min(2)).mean()), 3),
    }


if __name__ == "__main__":
    src = sys.argv[1]
    out = sys.argv[2] if len(sys.argv) > 2 else "/root/enh.png"
    sc = int(sys.argv[3]) if len(sys.argv) > 3 else 2
    print("原图 ", stats(src))
    im = enhance(src, out, sc)
    print("增强 ", stats(im), im.size)
    print("输出", out)
