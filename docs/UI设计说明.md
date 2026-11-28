# 墨界 InkCanvas 4.0 · 界面设计说明

日期：2026-11-28　包名 `com.dsh.inkcanvas`　版本 `versionCode 29 / versionName 4.0`
APK：`安装包/InkCanvas_4.0_UI.apk`（148K，md5 `005ac32ab0c3a46eaaf10571858b4e6b`）

## 一、这一版改了什么

3.6 的界面是 4 行默认 Android Button（26 个），上下各占一部分屏幕，画布可见面积约 52%。4.0 换成三块浮动玻璃条 + 底部抽屉：

| 区域 | 3.6 | 4.0 |
|---|---|---|
| 工具 | 顶部一行 7 个文字按钮 | 左侧竖排 7 个矢量图标（可收起），选中＝朱砂实心块 |
| 状态 | 一行小字 | 顶部胶囊：`笔具 · 笔宽 · 图层 · 缩放`，录制时追加 `●REC` |
| 颜色 | 一行 10 个色块 | dock 色点 → 颜色抽屉（20 色 5×4） |
| 笔宽 | A- / A+ 两个按钮 | dock 上的数字胶囊：点＝+2，横拖＝连续 2–40px |
| 属性 | 硬/对/100% 三个循环按钮 | 笔抽屉：7 笔刷磁贴 + 笔宽滑杆 + 透明度滑杆 + 对称四段 |
| 图层/画板/存稿/画稿/录制 | 底部 3 行 10 个按钮 | 收进「☰ 菜单」抽屉（文件 / 录制 / 画布 三组）与「▤ 图层」抽屉 |

画布可见面积：约 52% → **约 88%**（浮层总高从 ~330dp 降到 ~110dp）。

## 二、设计令牌

浅色纸（纸白 / 米黄 / 格纸）：面板 `#F2FFFFFF`、描边 0.6dp `#1A000000`、主文 `#1A1A1A`、次文 `#6E6E6E`、强调 **朱砂 `#B8453A`**、按压 `#14000000`、scrim `#66000000`。
深色纸（深色）：面板 `#F216181A`、描边 `#26FFFFFF`、主文 `#F0EFEC`、次文 `#A8A6A2`、强调 `#E0705F`、按压 `#1AFFFFFF`、scrim `#99000000`。

> **深色纸时整套 chrome 自动反转**（`Tokens.dark` 由纸张驱动，不跟随系统深色模式）。唯一入口 `MainActivity.applyPaper(int)`：画布底色 + chrome + 状态栏图标 + 导航栏一起换。

圆角：dock 22dp / 胶囊 18dp / 抽屉顶 26dp / 图标按钮 14dp / 磁贴 16dp。
阴影：`setElevation(6dp)`（硬件 elevation，不做模糊位图，省内存）。
字号：数字 `sans-serif-medium` 13sp、标签 12sp、抽屉标题 16sp、分组小标 11sp（`letterSpacing 0.06`）。
栅格：8dp；可点区域 ≥44dp。

## 三、代码结构

```
src/com/dsh/inkcanvas/
  ui/Tokens.java      色板与尺寸（dark 开关）
  ui/Icons.java       40 个 24×24 矢量图标（Path 手绘，无位图资源）
  ui/IconView.java    只画图标的小 View（磁贴/行内用）
  ui/IconButton.java  44dp 图标按钮：按压缩放 0.92 + KEYBOARD_TAP 触感
  ui/MiniSlider.java  自绘滑杆（笔宽 / 透明度）
  ui/ToggleView.java  自绘胶囊开关（图层显隐 / 网格）
  ui/StrokePreview.java 笔刷预览曲线（复刻 7 种笔刷画法）
  ui/SheetLayer.java  抽屉层：scrim + 圆角面板 + 拖拽把手 + 限高滚动 + 关闭钮
  ui/Sheets.java      9 个抽屉的内容
  ui/Chrome.java      顶条 / 左工具轨 / 底部 dock 组装与状态同步
  MainActivity.java   只管装配与业务（存稿/导出/录制/HTTP/广播）
```

`res/layout/activity_main.xml` 只剩 3 个节点：`CanvasView` / `Chrome` / `SheetLayer`。
**`CanvasView` 的笔画、矩阵、烘焙、序列化一行未改**（只让 `setPaper()` 顺带切换屏幕底色，与导出底色口径一致）。

## 四、26 项功能对照

| 3.6 按钮 | 4.0 位置 |
|---|---|
| 笔 / 直线 / 矩形 / 椭圆 / 文字 / 橡皮 / 移动 | 左工具轨（`setTool 0..6`） |
| 10 色块 | dock 色点 → 颜色抽屉 |
| A- / A+ / 笔宽数字 | dock 笔宽胶囊 |
| 笔刷（硬软霓虹铅笔马克水彩喷枪） | 笔抽屉 7 磁贴（各有专属图标） |
| 对称 4 档 | 笔抽屉四段选择器 |
| 透明度 4 档 | 笔抽屉滑杆（16–255 连续） |
| 撤销 / 重做 | dock |
| 导出 | dock ⤓（空画布时降为 40% 不可点） |
| 清空 | ☰ → 画布 → 清空（带二次确认） |
| 图层 | 顶条 ▤ → 图层面板（当前层高亮 + 笔数 + 显隐开关） |
| 旋转 / 画板 / 复位 | ☰ → 画布 组；画板抽屉含 4 种纸张卡片 + 网格开关 + 画布信息 |
| 存稿 / 画稿 | ☰ → 文件 组；画稿抽屉缩略图行，长按删除 |
| 录制 / 回放 / 帧录 | ☰ → 录制 组；录制中胶囊显示 `●REC` / `●FRAME` |

## 五、新增的自动化通道

HTTP（`127.0.0.1:8787`）语义未变，新增只读字段到 `/state`：
`tool, paper, grid, brush, sym, alpha, layer, sheet`（`sheet` = 当前打开的抽屉名，便于脚本确认）。

广播新增命令（**必须显式指定组件**，targetSdk 34 会丢隐式广播）：

```bash
adb shell am broadcast -n com.dsh.inkcanvas/.CmdReceiver -a com.dsh.inkcanvas.CMD \
  --es cmd sheet --es name menu|brush|color|layers|board|works|recs|close
adb shell am broadcast -n com.dsh.inkcanvas/.CmdReceiver -a com.dsh.inkcanvas.CMD \
  --es cmd paper --es p 0..3
adb shell am broadcast -n com.dsh.inkcanvas/.CmdReceiver -a com.dsh.inkcanvas.CMD \
  --es cmd grid --es on 1
adb shell am broadcast -n com.dsh.inkcanvas/.CmdReceiver -a com.dsh.inkcanvas.CMD \
  --es cmd rec --es on 1        # 录制开/停；frec 同理
```

## 六、回归结果（2026-11-28 13:49–13:51）

HTTP 全端点逐个打，全部 `ok:true`：
`/state /layers /layer /color /width /brush /sym /alpha /tool /line /shape /text /hatch /stroke /export /rotate /view /zoom /undo /redo /save /clear /reset /paper /grid`
（`/fill` 无 body 时正确返回 `{"ok":false,"error":"need src"}`；`/export` 落 `Pictures/InkCanvas/`）

广播 `--es cmd clear` 生效（strokes 0）。抽屉逐个截图确认：菜单 / 笔 / 颜色 / 图层 / 画板 / 文字全部正常；深色纸反转正常；录制红点正常；空画布导出禁用正常。

## 七、已知与保留

- **切图层会各自保留撤销栈**：3.6 就是这个行为（`strokes` 指向当前层），4.0 未改，UI 未暗示，记在这里备查。
- 深色纸下若当前色接近 `#1A1A1A`，dock 色点在深底上对比弱；后续可给色点加一圈 1dp 描边。
- 字符串仍是 Java 里的中文字面量，`strings.xml` 只留 `app_name`（与原计划「文案进 strings.xml」有偏离，为把改动面压到最小）。
- 工具轨收起：**长按**左上角 chevron 收起/展开，单击只给提示。4.0.1 曾因本机输入漂移误触而整体停用，4.0.2 起改为长按触发恢复。
- `Log.d("MoJie", …)` 只保留 click menu / click tool / click collapse 三个埋点（排查用，成本可忽略）。

## 八、回滚

```bash
# 源码
cp -a /root/android-kit/projects/_backup/InkCanvas_3.6_1128_1331 \
      /root/android-kit/projects/InkCanvas
# APK 直接装回 3.6
adb install -r -t /sdcard/Download/DSH-Go/墨界/安装包/InkCanvas_3.5_录制回放.apk
# 或
adb install -r -t /root/android-kit/out/InkCanvas_3.6_backup.apk
```

升级是覆盖安装（`-r`），画布存档 `canvas_state.dat`、画稿 `.ink`、录制 `.rec` 都不受影响——序列化格式没动。

### 外部链接（4.0.2 新增）

默认只监听 `127.0.0.1:8787`。打开「局域网访问」后监听 `0.0.0.0:8787`，**并自动生成令牌**（外部请求必须带 `?token=` 或 `X-Token`）。

```
GET /lan                      状态：{"lan","port","open","urls":[...],"local"}
GET /lan?on=0|1               关掉外网（退回 127.0.0.1）/ 重新开放
GET /lan?token=xxx            设访问令牌；非本机请求必须 ?token=xxx 或 X-Token 头
GET /sheet?name=menu          打开抽屉（brush/color/layers/board/works/recs/close）
GET /rec?act=start|stop       录制（顶栏 ●REC 同步）
GET /frame?act=start|stop     帧录
```

- 所有响应带 `Access-Control-Allow-Origin: *`，`OPTIONS` 预检返回 200 → 网页 `fetch()` 可直接调。
- 本机（127.0.0.1）永不校验令牌，脚本不受影响。
- 关闭外网后端口需要重绑，约 0.3 秒生效。

### 实时连接（4.0.3 新增）

- `GET /conn` 连接概况：运行时长、请求次数、WebSocket 客户端数、最近来源、`lan`/`token` 状态。
- `GET /ws` WebSocket：握手回 `{"type":"hello","state":…}`，此后画布每次改动主动推 `{"type":"state",…}`；客户端发 `{"path":"/line?x1=0&y1=0&x2=200&y2=100"}` 会执行并回 `{"type":"result",…}`。
- 服务端实现：SHA-1 握手 + 手写 0x81 文本帧，`setSoTimeout(700)` 单线程循环兼顾「收命令」和「推变化」，APK 只增约 4K。
- 界面入口：菜单 → 连接 → **API 连接**（地址一键复制、外网开关、令牌生成与清除、运行统计）。
