# 先进自动化 AI 绘图：我们差在哪、怎么补

> 2026-11-28 记。结论先行：墨界现有管线是**程序化绘图**（Sobel / XDoG / 结构张量 / 手工阈值），属于"手工艺"；先进路线是**学习型 + 生成型 + 编排型**三层叠加。本机已跑通第一层（单目深度），验证了差距。

## 一、我们现在在第几层

| 环节 | 现在用的 | 性质 | 先进做法 |
|---|---|---|---|
| 轮廓 | XDoG（DoG 差分 + tanh） | 1970s 算子 | 学习型线稿：Informative Drawings / Anime2Sketch；或 ControlNet-lineart 反推 |
| 方向 | 亮度结构张量 + σ=5 圆平均 | 手工特征 | **单目深度 / 法线** 决定形体方向（本次已验证）；或分割后的语义方向 |
| 分区 | 亮度阈值 + 白块跳过 + YuNet 脸框 | 规则堆叠 | SAM / MobileSAM 语义分割 |
| 上色 | 块平均色 + `Lt = 0.10+0.62*lum` | 线性映射 | 参考图色彩迁移 / 扩散模型 img2img |
| 风格 | 无（只有笔刷 7 种） | — | LoRA（彩铅/水墨/铜版画） |
| 调参 | 手工试 | — | Agent 自动搜索 + 打分（CLIP / 美学模型） |

一句话：**我们在"画"，AI 在"理解之后再画"**。

## 二、四层栈

### L1 结构理解（可以在手机上跑）
- **Depth Anything V2 Small**：ONNX FP32 **94–99MB**，输入 518×518，输出相对深度。
  本机实测（aarch64、8 核、无 GPU、onnxruntime 1.32）：**475ms / 758ms** 一帧。参考机型 Pixel 8a 的 ONNX Runtime CPU 为 1283ms（[LiteRT-Models 实测表](https://github.com/john-rocky/LiteRT-Models/blob/v2.0.0/INVESTIGATION.md)）。
- **分割**：SAM2 / MobileSAM 的 ONNX 版本（几十 MB），用于人/衣/背景分层，替掉"白块 >0.92 就跳过"这种 hack。
- **线稿模型**：Informative Drawings、Anime2Sketch —— 注意 Anime2Sketch 训练域是动漫/插画，**照片上效果没有保证**（[评测](https://hysenlabs.com/projects/mukosame-anime2sketch)），要用于照片得自己微调。

### L2 生成（本机做不了，要云端或 PC）
- SD1.5 / SDXL + **ControlNet**（lineart / softedge / depth / seg）+ **LoRA**（风格）是"照片 → 线稿/彩铅"的标准配方，ComfyUI 有现成工作流（[说明](https://comfyui.org/zh/automating-line-art-conversion-with-ai)）。
- 少步采样：SD-Turbo / LCM 4–8 步即可，但手机 CPU 跑 UNet(fp32 ~3.4GB) 不现实 —— 明确跳过。
- 云端：RunPod 的 `worker-comfyui` 镜像（`/run`、`/runsync`），或 Comfy Cloud API。

### L3 编排（真正"自动化"的部分）
- ComfyUI 的 `/prompt` 提交 + WebSocket 等完成 + `/history` 校验（[官方示例](https://docs.comfy.org/development/comfyui-server/api-examples)）。
- 批量铁律：**一个 client_id、一条 WS、逐条阻塞等完成、用 history 核对**；fire-and-forget 是失败主因（[批处理模式](https://github.com/zambav/comfyui-agent-toolkit/blob/755d3f66f4ebb1072a75fc7d8d616489c97bacce/batch-operations.md)）。
- 上层用 LLM 做：选模型、改提示词、调 ControlNet 权重、批量出 N 版后用 CLIP/美学分排序。

### L4 落回笔画（我们的独门后端）
AI 出的是**位图**，墨界要的是**笔画**。所以真正的护城河在最后一段：位图 → 中线/等值线/密度场 → 笔画计划 → `/batch` 推送。别人有扩散模型，我们有"能真的画在无限画布上"的渲染器。

## 三、三条路线怎么选

| 路线 | 能做 | 代价 | 适合 |
|---|---|---|---|
| 全本地（现在） | 深度、分割、线稿小模型 | 无生成能力 | 实时结构辅助，秒级 |
| 手机 + 云混合 | 结构本地、生成上云 | 需要 GPU 额度 / 一台 PC | **推荐主线** |
| 全云 | 全流程 ComfyUI | 延迟、按次计费 | 批量出图服务 |

## 四、本次已验证的一步（深度驱动排线）

`depth.py`（新）+ `ink_color.py` 的 `DEPTH=1 / DEPTH_MIX=` 开关：

```
DEPTH=1 DEPTH_MIX=0.55 T_MIN=0.03 ... python3 ink_color.py 图.jpg --push
```

原理：排线方向取**等深线**（垂直于深度梯度）。人脸上线随颧骨、下颌走；头发随颅顶走；衣服随躯干走。而亮度结构张量在纹理噪声区（头发、背景杂物）会乱，因为它在追"边缘"，不是追"形体"。

实测（`girl3.jpg`，600×1075）：
- 亮度场低相干块（coh<0.10，会退化成"跟主光 ±90°"的假方向）占主体 **1.1%** —— 占比不高，但恰好在头发与背景这类大面积区域，观感差别明显。
- 深度梯度有效覆盖率 **95.8%**（几乎处处有方向）。
- 视觉对比见 `对比图/方向场_AI深度vs传统.png`：左图背景与头发是乱麻，右图线与形体一致。

## 五、接下来的路线（按性价比）

1. **深度用于调子**：用深度做"离镜头越远越淡"的空气透视，出图立刻有纵深（半天）。
2. **分割分层**：MobileSAM 拿到人/衣/背景三段，每段独立 gap/alpha/笔刷 —— 替掉所有白块阈值（1–2 天）。
3. **接 ComfyUI**：云端出彩铅底图 → 我们只在上面铺排线与轮廓（2–3 天，含额度申请）。
4. **Agent 调参**：LLM 读色差/覆盖率指标，自动改参数，跑到指标达标（3–4 天）。
5. **风格 LoRA**：收集 30–50 张目标风格图训练，风格从"参数调出来"变成"学出来"。

## 六、踩到的现实约束

- 本机 15GB 内存已被占满（swap 9.4GB），墨界 App 在推笔画时反复被系统回收 → 大任务要么降尺寸，要么先清内存。
- 装 torch 只能用于离线转模型，**推理走 onnxruntime** 才省内存。
- HF 直连不稳，用 `hf-mirror.com` 下模型。

## 链接
- [ComfyUI 照片转线稿工作流](https://comfyui.org/zh/automating-line-art-conversion-with-ai)
- [ComfyUI Server API 示例](https://docs.comfy.org/development/comfyui-server/api-examples)
- [Depth Anything V2 Android 实测](https://github.com/john-rocky/LiteRT-Models/blob/v2.0.0/INVESTIGATION.md)
- [Anime2Sketch 评测（域限制）](https://hysenlabs.com/projects/mukosame-anime2sketch)
- [ComfyUI 批量作业模式](https://github.com/zambav/comfyui-agent-toolkit/blob/755d3f66f4ebb1072a75fc7d8d616489c97bacce/batch-operations.md)
