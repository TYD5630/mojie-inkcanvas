"""Depth Anything V2 Small (ONNX) 单目深度估计。
用途：给排线提供「形体方向」——沿等深线（跨等高线）排线，比亮度结构张量更懂体积。
用法: python3 depth.py 图.jpg [out_prefix]
"""
import sys, time
import numpy as np
from PIL import Image
import onnxruntime as ort

import os
_here = os.path.dirname(os.path.abspath(__file__))
MODEL = os.environ.get("DEPTH_MODEL") or next(
    (p for p in [os.path.join(os.environ.get("MODELS_DIR", ""), "depth_v2.onnx"),
                  os.path.join(_here, "..", "models", "depth_v2.onnx"),
                  "/root/models/depth_v2.onnx"] if os.path.exists(p)),
    "depth_v2.onnx")
MEAN = np.array([0.485, 0.456, 0.406], dtype=np.float32)
STD = np.array([0.229, 0.224, 0.225], dtype=np.float32)


def load(path, size=518):
    im = Image.open(path).convert("RGB")
    w0, h0 = im.size
    # 保持比例，长边缩到 size，再裁成 14 的倍数
    k = size / max(w0, h0)
    w, h = max(14, int(round(w0 * k / 14)) * 14), max(14, int(round(h0 * k / 14)) * 14)
    im = im.resize((w, h), Image.LANCZOS)
    a = np.asarray(im, dtype=np.float32) / 255.0
    a = (a - MEAN) / STD
    return a.transpose(2, 0, 1)[None], (w0, h0)


def depth_map(path, size=518, sess=None):
    sess = sess or ort.InferenceSession(MODEL, providers=["CPUExecutionProvider"])
    x, orig = load(path, size)
    t0 = time.time()
    d = sess.run(None, {sess.get_inputs()[0].name: x})[0][0]
    ms = (time.time() - t0) * 1000
    d = np.asarray(d, dtype=np.float32)
    lo, hi = np.quantile(d, 0.01), np.quantile(d, 0.99)
    dn = np.clip((d - lo) / max(1e-6, hi - lo), 0, 1)
    return dn, ms, orig


def save_vis(dn, out):
    # 近=亮，远=暗；用 turbo 风格伪彩
    v = (dn * 255).astype(np.uint8)
    rgb = np.stack([v, np.clip(255 - np.abs(v.astype(int) - 128) * 2, 0, 255).astype(np.uint8), 255 - v], -1)
    Image.fromarray(rgb).save(out)


if __name__ == "__main__":
    src = sys.argv[1]
    pre = sys.argv[2] if len(sys.argv) > 2 else "/root/depth_a"
    dn, ms, orig = depth_map(src)
    save_vis(dn, pre + ".png")
    print("depth %s -> %s  %dx%d  %.0f ms  mean %.3f" % (src, pre + ".png", dn.shape[1], dn.shape[0], ms, float(dn.mean())))
