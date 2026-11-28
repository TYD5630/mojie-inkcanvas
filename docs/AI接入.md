# 让 AI 直接连上墨界

墨界没有 SDK、没有鉴权服务器，**API 就是一台本地 HTTP 服务**。任何能发 HTTP 的东西——LLM Agent、Claude/ChatGPT 的代码执行、Python 脚本、浏览器页面——都算「AI 已连上」。

## 0. 先让 AI 自己发现接口

```bash
curl http://127.0.0.1:8787/openapi.json
```

它是标准 OpenAPI 3，30 个端点、每个都带参数名和取值范围。把这段 JSON 直接丢给模型，它就知道怎么画了——不用你抄文档。这是「AI 直连」最省事的做法。

## 1. 三条连接路径

| 场景 | AI 在哪 | 地址 | 要做什么 |
|---|---|---|---|
| **同机**（最简单） | 手机里的 proot / Termux / 本机脚本 | `http://127.0.0.1:8787` | 什么都不用改，默认就是这样 |
| **同一 WiFi** | 电脑上的 Claude Desktop / Cursor / 另一台手机 | `http://<手机IP>:8787` | App → 菜单 → 连接 → **打开「局域网访问」**，会自动生成令牌 |
| **公网** | 云端 LLM（OpenAI / Claude API 那边的代码执行） | `https://xxx.trycloudflare.com` | 本机跑 `cloudflared tunnel --url http://127.0.0.1:8787` |

手机 IP 在哪看：`API 连接` 抽屉里第一行就是（点一下复制）。或者 `python3 mojie.py lan`。

> 注意：`0.0.0.0` 只到**同一 WiFi**，穿不过 NAT。想真·异地必须走隧道。

## 2. 给 AI 的最小提示词

把这段原样粘进 system prompt，模型就能干活：

```
你可以通过 HTTP 控制一台安卓手机上的画布 App（墨界 InkCanvas）。
所有接口都是 GET，返回 JSON。

基地址：BASE（例如 http://127.0.0.1:8787）
需要令牌时加参数 token=XXX，或请求头 X-Token: XXX

第一步永远先 GET /state 看画布状态：
  {"strokes":.., "zoom":.., "color":"#RRGGBB", "width":.., "layer":.., "tool":..}
画之前若 zoom != 1.000，先 GET /view?scale=1&tx=0&ty=0 归位，
否则你的坐标会被视图缩放，画到屏幕外面。

常用端点：
  /stroke?pts=x1,y1;x2,y2;...   画折线（世界坐标，一条请求尽量 ≤200 点）
  /line?x1=&y1=&x2=&y2=         画直线
  /shape?kind=rect|oval|line&x1=&y1=&x2=&y2=
  /text?t=内容&x=&y=&size=       写字
  /hatch?x1=&y1=&x2=&y2=&angle=&gap=&jitter=   一片排线
  /color?c=RRGGBB  /width?w=1..60  /brush?b=hard|soft|neon|pencil|marker|water|air
  /alpha?a=16..255  /sym?m=0|h|v|both
  /paper?p=0纸白|1米黄|2格纸|3深色  /grid?on=0|1
  /export                       导出 PNG 到相册，返回 {ok,path}
  /undo /redo /clear            撤销 / 重做 / 清空当前层

规则：
1. 别一次推几万点，会被系统回收。分批，每批后读 /state 确认。
2. 画完调 /export，把返回的 path 告诉用户。
3. /clear 只清当前层，三层都清要 /layer?i=0..2 各清一次。
4. 不确定参数就 GET /openapi.json 自查。
```

## 3. 三种调用形态

**① 纯 curl（模型直接跑命令）**

```bash
B=http://127.0.0.1:8787
curl -s $B/state
curl -s "$B/view?scale=1&tx=0&ty=0"
curl -s "$B/color?c=E53935"
curl -s "$B/stroke?pts=100,100;200,150;300,120"
curl -s $B/export
```

**② Python（写脚本/Agent 工具函数）**

```python
import json, urllib.request
B = "http://127.0.0.1:8787"
def call(path):
    return json.load(urllib.request.urlopen(B + path, timeout=10))

call("/view?scale=1&tx=0&ty=0")
st = call("/state"); print(st["strokes"], st["zoom"])
for i in range(0, 400, 40):
    call(f"/line?x1={i}&y1=50&x2={i+200}&y2={i%200+50}")
print(call("/export"))
```

**③ Function calling（OpenAI / Claude / 任意 Agent 框架）**

把 `/openapi.json` 里的 `paths` 逐个转成工具定义即可。最省事是只暴露两个粗粒度工具，让模型少纠结：

```json
[
 {"type":"function","function":{
   "name":"canvas_call",
   "description":"调用墨界画布的一个 GET 端点，如 /stroke?pts=0,0;10,10 或 /state",
   "parameters":{"type":"object","properties":{
     "path":{"type":"string","description":"以 / 开头的完整路径（含 query）"}},
     "required":["path"]}}},
 {"type":"function","function":{
   "name":"canvas_export",
   "description":"导出当前画布为 PNG，返回相册路径",
   "parameters":{"type":"object","properties":{}}}}
]
```

模型只要会拼路径就能画——比塞 30 个工具定义准得多。

## 4. 实时通道（AI 需要「看着」画布时）

轮询 `/state` 也能用，但 WebSocket 更省：

```js
const ws = new WebSocket('ws://127.0.0.1:8787/ws');
ws.onmessage = e => {
  const m = JSON.parse(e.data);       // {type:"hello"|"state"|"result", ...}
  if (m.type === 'state') console.log(m.state.strokes);
};
ws.send(JSON.stringify({path: '/line?x1=0&y1=0&x2=200&y2=100'}));
```

连上立刻收到 `hello`（含当前状态），之后每次改动主动推 `state`。

## 5. 安全

- **默认只监听 `127.0.0.1`**，出厂状态外部连不上。
- 打开「局域网访问」时**自动生成令牌并复制到剪贴板**：`?token=xxx` 或 `X-Token: xxx`。本机请求不校验。
- 换令牌 / 关局域网 / 改端口：`API 连接` 抽屉，或 `/lan?token=`、`/lan?on=0`、`/lan?port=9000`。
- 走隧道时**一定先设令牌**——那个 URL 是公开的，谁拿到都能画。

## 6. 连不上时的排查顺序

```bash
# 1) 服务在不在（端口可能自动避让了：8787 被占 → 8788）
curl -s http://127.0.0.1:8787/state || echo "换端口试：8788 8789"
python3 mojie.py conn            # 会自动扫端口

# 2) 局域网开没开
curl -s http://127.0.0.1:8787/lan   # "lan":false 就是没开

# 3) 令牌对不对（外部请求）
curl -s "http://192.168.1.11:8787/state?token=xxx"

# 4) 坐标画歪了 → zoom 不是 1
curl -s "http://127.0.0.1:8787/view?scale=1&tx=0&ty=0"
```

App 侧还有一条可视化自查：`API 连接` 抽屉顶部，服务没起来会显示「服务端未启动 + 具体异常」。

## 7. 接上去之后最容易踩的两个坑（实测）

**① `/stroke` 会平滑多段折线。** 传 `pts=500,1180;900,1180;900,1470;500,1470;500,1180` 想画方框，
得到的是一个圆润的土豆——因为自由笔画按曲线平滑。直角/几何形必须用 `/line`
（两段一条）或 `/shape?kind=rect|oval|line`。折线只在「本来就要弯」时用 `/stroke`（山脊、云、鸟）。

**② `/stroke` 和 `/hatch` 不吃 `color` 参数。** 颜色由当前画笔决定，必须先 `/color?c=RRGGBB`
再画。`/shape` 和 `/text` 是例外，它们自己解析颜色。

一个能跑的完整例子见 [`toolkit/ai_client_demo.py`](../toolkit/ai_client_demo.py)：
只读 `/openapi.json` 发现接口 → 归位 → 清三层 → 用 `/line`「`/shape` `/stroke` 画一张山间小屋 → `/export`。
121 笔，导出 1431×1296。
