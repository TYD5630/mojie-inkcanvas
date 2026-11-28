#!/data/data/com.termux/files/usr/bin/bash
# 墨界整合包 · 一键安装（Android proot Ubuntu / Termux 通用）
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
echo "== 墨界整合包安装 =="
echo "目录: $HERE"

echo "-- 1/4 检查 python3"
command -v python3 >/dev/null || { echo "缺 python3"; exit 1; }
python3 -V

echo "-- 2/4 安装依赖（numpy / pillow / scipy / onnxruntime）"
PIPM="-i https://pypi.tuna.tsinghua.edu.cn/simple"
python3 -c "import numpy" 2>/dev/null || pip install -q numpy $PIPM
python3 -c "import PIL" 2>/dev/null || pip install -q pillow $PIPM
python3 -c "import scipy" 2>/dev/null || pip install -q scipy $PIPM
python3 -c "import onnxruntime" 2>/dev/null || pip install -q onnxruntime $PIPM

echo "-- 3/4 检查模型"
for f in depth_v2.onnx yunet.onnx; do
  [ -f "$HERE/models/$f" ] && echo "   ✓ $f" || echo "   ✗ 缺 models/$f（从压缩包内恢复）"
done

echo "-- 4/4 自检"
python3 "$HERE/mojie.py" doctor

cat <<'EOF'

下一步：
  1) 装 App:  adb install -r -t app/InkCanvas_3.4.apk   （或在文件管理器里点开安装）
  2) 打开「墨界」，回到这里跑:
       python3 mojie.py doctor          # 应显示 zoom 1.000
       python3 mojie.py draw samples/girl3.jpg --tw 800 --push
  3) 出图在 /sdcard/Pictures/InkCanvas/，收尾校正:
       python3 mojie.py finish 导出图.png out.png
EOF
