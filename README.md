# 墨界 InkCanvas

一台安卓手机上的**无限画布 + 照片转绘**工具。App 是纯 framework API 手写的原生 Android 应用（无 AndroidX、无 Gradle），
Python 侧把照片变成矢量笔画，通过本机 HTTP / WebSocket 推进画布，再导出成图。

| 界面（4.0） | 排线成图 |
|---|---|
| ![UI](docs/UI_before_after.png) | ![example](docs/example_hatching.png) |

- **画布**：无限画布、双指缩放平移、7 种笔刷、3 图层、对称、透明度、4 种纸张、撤销重做、存稿/画稿、录制回放
- **转绘**：亮度结构张量测方向 → 分块排线 → 批量推笔画（可选单目深度驱动，让线贴着形体走）
- **控制**：本机 HTTP `127.0.0.1:8787`、WebSocket `/ws` 实时推送、`am broadcast` 广播三条通道

## 装

```bash
# 直接装（推荐）
adb install -r -t dist/InkCanvas_4.0_UI.apk

# 或者从源码构建（不需要 Gradle）
git clone <this-repo> && cd mojie-inkcanvas
# 需要 JDK17 / aapt2 / d8 / apksigner，见 docs/UI设计说明.md
```

转绘脚本：

```bash
cd toolkit
bash install.sh                     # 装依赖 + 自检
python3 mojie.py doctor             # 检查模型 / 画布 API
python3 mojie.py draw 照片.jpg --tw 900 --push
python3 mojie.py finish 导出.png 成品.png
```

**模型要单独下**（`toolkit/models/` 里只有说明文件，权重不进仓库）：

```bash
cd toolkit/models
curl -L -o depth_v2.onnx \
  https://hf-mirror.com/onnx-community/depth-anything-v2-small/resolve/main/onnx/model.onnx
```

## 常用命令

| 命令 | 作用 |
|---|---|
| `doctor` | 依赖 / 模型 / 画布 API 自检 |
| `draw` | 彩铅排线（`--tw` 目标宽度、`--depth` 用深度场、`--preset`） |
| `pencil` / `pair` / `fill` | 铅笔版 / 双图并排 / 底图填充 |
| `depth` | 只出深度图 |
| `tile` | 分块导出，突破单次 3000px |
| `finish` | 白点校正（导出后必做） |
| `ui` | 界面状态：`sheet menu` / `paper 3` / `grid 1` / `rec start` |
| `lan` | 局域网访问：查地址 / `0` 关 / `1` 开 / `token=xxx` / `port=9000` |
| `conn` | 连接概况：运行时长、请求数、WS 客户端数 |
| `ws` | WebSocket 客户端：连上收状态，`--send` 发命令 |

## API

```bash
# HTTP（默认只监听本机；「菜单 → 连接 → API 连接」里可开局域网并自动上锁）
curl 127.0.0.1:8787/state
curl "127.0.0.1:8787/stroke?pts=10,10;100,80;200,40"
curl "127.0.0.1:8787/sheet?name=color"
curl "127.0.0.1:8787/paper?p=3"          # 深色纸，界面整套反色
curl 127.0.0.1:8787/lan                   # 地址 / 端口 / 令牌 / 开关

# WebSocket：连上先收状态，之后每次改动主动推
python3 toolkit/mojie.py ws --send '{"path":"/line?x1=0&y1=0&x2=200&y2=100"}'

# 广播（targetSdk 34 必须带 -n 显式组件，否则收不到）
adb shell am broadcast -n com.dsh.inkcanvas/.CmdReceiver \
  -a com.dsh.inkcanvas.CMD --es cmd sheet --es name menu
```

完整端点见 [docs/墨界知识库.md](docs/墨界知识库.md)，机器可读版直接抓：

```bash
curl http://127.0.0.1:8787/openapi.json     # OpenAPI 3，30 个端点，带参数取值范围
```

## 让 AI 直接连上

没有 SDK —— 它就是一台本地 HTTP 服务，任何会发请求的模型都能画：

- **同机**：`http://127.0.0.1:8787`，什么都不用配
- **同 WiFi**：打开「局域网访问」，自动生成令牌，`http://<手机IP>:8787?token=xxx`
- **公网**：`cloudflared tunnel --url http://127.0.0.1:8787`，把 https 地址给云端 LLM

把 `/openapi.json` 丢给模型，它自己就知道怎么调。可直接粘进 system prompt 的提示词、
function calling 的瘦身版工具定义（两个工具搞定 30 个端点）、实时通道、排错顺序：
[docs/AI接入.md](docs/AI接入.md)（附可跑的示例脚本 `toolkit/ai_client_demo.py`）

## 结构

```
android/    App 源码（AndroidManifest.xml + res/ + src/）—— aapt2 → javac → d8 → apksigner 四步构建
dist/       编译好的 APK
toolkit/    mojie.py 命令行 + sketch/ 渲染脚本 + samples/ 测试图
docs/       知识库 / UI 设计说明 / 转绘经验 / 美术摄影 / 色差报告 / 开源与二次开发
LICENSE     MIT
```

## 三条硬规则

1. **推笔画前 zoom 必须 1.000**：`python3 mojie.py api zoom`。否则笔画会被视图变换缩放。
2. **大任务推完立刻导出**：App 在十万笔级别会被系统回收，`/sdcard/Pictures/InkCanvas` 会被清空。
3. **`/clear` 只清当前层**：要清干净得逐层 `layer?i=N` + `clear`。

## 开源与二次开发

- **代码**（`android/` `toolkit/` `dist/`）：[MIT](LICENSE) —— 可商用、可改、可闭源分发，保留版权声明即可
- **文档**（`docs/`）：CC BY 4.0 —— 可转载改编，需署名
- **模型权重**：不在仓库内，Depth Anything V2 为 Apache-2.0、YuNet 为 MIT，商用前自行确认上游许可
- **二次开发**：[docs/开源与二次开发.md](docs/开源与二次开发.md) —— 四个扩展点（加端点 / 加抽屉 / 加笔刷 / 加脚本）、换皮肤、五个必踩的坑
- **提交**：[CONTRIBUTING.md](CONTRIBUTING.md)

改界面只需要动 `android/src/com/dsh/inkcanvas/ui/Tokens.java` 里的两行（`accent()` / `panel()`）。
