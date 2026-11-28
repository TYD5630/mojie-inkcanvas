#!/usr/bin/env python3
"""出图后处理：白点拉伸（去掉灰蒙蒙）。

实测墨界导出图的纸白只有 0.965、中位比源图暗 0.09，原因是排线铺到了亮部。
这里做两件事：白点归一到纯白 + 亮部轻微提亮，笔触暗部基本不动。
用法：python3 finish.py 输入.png 输出.png [white=0.962] [gain=1.03]
"""
import sys
import numpy as np
from PIL import Image


def finish(path_in, path_out, white=0.962, gain=1.03):
    im = Image.open(path_in).convert("RGB")
    a = np.asarray(im, dtype=np.float32) / 255.0
    # 1) 白点归一：>= white 的像素压到纯白
    a = np.clip(a / max(1e-6, white), 0, 1)
    # 2) 亮部提亮（暗部保持，避免把笔触洗淡）
    L = 0.299 * a[..., 0] + 0.587 * a[..., 1] + 0.114 * a[..., 2]
    w = np.clip((L - 0.55) / 0.45, 0, 1)[..., None]
    a = np.clip(a * (1.0 + (gain - 1.0) * w), 0, 1)
    Image.fromarray((a * 255 + 0.5).astype(np.uint8)).save(path_out)
    o = np.asarray(Image.open(path_out).convert("L"), dtype=float) / 255
    return {"median": round(float(np.median(o)), 3), "white95": round(float(np.quantile(o, 0.95)), 3)}


if __name__ == "__main__":
    i, o = sys.argv[1], sys.argv[2]
    w = float(sys.argv[3]) if len(sys.argv) > 3 else 0.962
    g = float(sys.argv[4]) if len(sys.argv) > 4 else 1.03
    print(finish(i, o, w, g))
