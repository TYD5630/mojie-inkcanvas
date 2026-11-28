# 模型放这里

权重文件较大（95MB），不进仓库，用时自己下：

```bash
# 单目深度（Depth Anything V2 Small，ONNX FP32）
curl -L -o depth_v2.onnx \
  https://hf-mirror.com/onnx-community/depth-anything-v2-small/resolve/main/onnx/model.onnx

# 人脸检测（YuNet，可选，用于脸部细线）
curl -L -o yunet.onnx \
  https://hf-mirror.com/opencv/face_detection_yunet/resolve/main/face_detection_yunet_2023mar.onnx
```

`mojie.py depth` / `draw --depth` 会自动在 `toolkit/models/` 找这两个文件；
不在就退回纯亮度方向场（能画，但线不贴形体）。
