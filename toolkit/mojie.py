#!/usr/bin/env python3
"""墨界整合包 · 统一命令行
把 15 个脚本收成一个入口。所有命令都在包的 sketch/ 目录里执行，
环境变量（TW / preset / 深度开关）由这里统一拼好，不用记。

用法:
  python3 mojie.py doctor                     检查依赖 / 模型 / 画布 API
  python3 mojie.py draw 图.jpg [--tw 1000] [--preset color_max] [--depth] [--push]
  python3 mojie.py pencil 图.jpg [--tw 520] [--push]
  python3 mojie.py pair a.jpg b.jpg [--tw 900]
  python3 mojie.py fill 图.jpg [--tw 1000] [--preset fill_base]
  python3 mojie.py depth 图.jpg [--out out.png]
  python3 mojie.py tile out.png [scale] [tile]
  python3 mojie.py finish in.png out.png
  python3 mojie.py check 源图.png 出图.png [--heat 热力图.png]
  python3 mojie.py brushes 图.jpg [tw]
  python3 mojie.py api state|clear|export|zoom|lan [地址]
  python3 mojie.py conn                 # 连接概况（运行时长/请求数/实时客户端）
  python3 mojie.py ws [--count N]       # 实时推送：连上就收状态，改动立刻推
  python3 mojie.py ui sheet menu|brush|color|layers|board|works|recs|close
  python3 mojie.py ui paper 0..3      python3 mojie.py ui grid 0|1
  python3 mojie.py ui rec start|stop  python3 mojie.py lan [0|1|token=xxx|port=9000]
"""
import os, sys, json, subprocess, urllib.request, shutil, argparse

ROOT = os.path.dirname(os.path.abspath(__file__))
SK = os.path.join(ROOT, "sketch")
MODELS = os.path.join(ROOT, "models")
PORTFILE = os.path.expanduser("~/.mojie_port")
API = os.environ.get("MOJIE_API", "http://127.0.0.1:8787")
CWD = os.getcwd()


def run(script, args, env_extra=None, quiet=False):
    env = dict(os.environ)
    env.setdefault("PYTHONIOENCODING", "utf-8")
    env["MODELS_DIR"] = MODELS
    if env_extra:
        env.update({k: str(v) for k, v in env_extra.items()})
    # 脚本在 sketch/ 里执行，相对路径要先按用户的当前目录转成绝对路径
    fixed = []
    for a in args:
        a = str(a)
        if not os.path.isabs(a) and os.path.exists(os.path.join(CWD, a)):
            a = os.path.join(CWD, a)
        fixed.append(a)
    cmd = [sys.executable, os.path.join(SK, script)] + fixed
    if not quiet:
        print("→", " ".join(os.path.basename(c) for c in cmd))
    return subprocess.call(cmd, cwd=SK, env=env)


def get(path, timeout=8):
    try:
        return urllib.request.urlopen(API + path, timeout=timeout).read().decode()
    except Exception as e:
        return "ERR %s" % e


def cmd_doctor(a):
    ok = True
    print("== 依赖 ==")
    for m in ("numpy", "PIL", "scipy", "onnxruntime"):
        try:
            __import__(m)
            print("  ✓", m)
        except Exception:
            print("  ✗", m, "（pip install %s）" % ("pillow" if m == "PIL" else m))
            ok = False
    print("== 模型 ==")
    for f in ("depth_v2.onnx", "yunet.onnx"):
        p = os.path.join(MODELS, f)
        print(("  ✓ %s %.0fMB" % (f, os.path.getsize(p) / 1e6)) if os.path.exists(p) else "  ✗ 缺 " + f)
        ok = ok and os.path.exists(p)
    print("== 画布 ==")
    st = get("/state")
    print("  ", st[:120])
    if st.startswith("ERR"):
        print("  → App 没起：打开「墨界」，或 adb shell am start -n com.dsh.inkcanvas/.MainActivity")
    else:
        try:
            z = json.loads(st).get("zoom")
            if abs(float(z) - 1.0) > 0.01:
                print("  ! zoom=%s，推笔画前必须归位：python3 mojie.py api zoom" % z)
        except Exception:
            pass
    print("== 结果 ==", "全部就绪" if ok else "有缺项，见上")
    return 0 if ok else 1


def cmd_api(a):
    global API
    if a.host:
        API = a.host if a.host.startswith("http") else "http://" + a.host
    m = {"state": "/state", "clear": "/clear", "export": "/export",
         "zoom": "/view?scale=1&tx=0&ty=0", "lan": "/lan",
         "sheet": "/sheet?name=" + (a.arg or "menu")}.get(a.what, "/" + a.what)
    print(get(m, timeout=60))


def cmd_conn(a):
    """连接概况：运行时长 / 请求数 / 实时客户端 / 最近来源"""
    print(get("/conn", timeout=10))


def cmd_ws(a):
    """极简 WebSocket 客户端：收 hello、收状态推送，也可 --send 发命令"""
    import socket, base64, os, struct, time
    host = a.host or API.split("//")[-1]
    if "/" not in host:
        host = host
    hp = host.split(":")
    h, p = hp[0], int(hp[1]) if len(hp) > 1 else 8787
    s = socket.create_connection((h, p), timeout=6)
    key = base64.b64encode(os.urandom(16)).decode()
    s.send(("GET /ws HTTP/1.1\r\nHost: %s:%d\r\nUpgrade: websocket\r\n"
            "Connection: Upgrade\r\nSec-WebSocket-Key: %s\r\n"
            "Sec-WebSocket-Version: 13\r\n\r\n" % (h, p, key)).encode())
    hdr = b""
    while b"\r\n\r\n" not in hdr:
        hdr += s.recv(1)
    if b"101" not in hdr.split(b"\r\n")[0]:
        print("握手失败：", hdr.split(b"\r\n")[0].decode(errors="ignore"))
        return 1
    print("已连接 ws://%s:%d/ws" % (h, p))

    def send(txt):
        b = txt.encode()
        mask = os.urandom(4)
        head = bytes([0x81])
        n = len(b)
        if n < 126:
            head += bytes([0x80 | n])
        else:
            head += bytes([0x80 | 126, n >> 8, n & 0xFF])
        s.send(head + mask + bytes(c ^ mask[i % 4] for i, c in enumerate(b)))

    if a.send:
        send(a.send)
    n = 0
    while a.count is None or n < a.count:
        s.settimeout(None if a.follow else 8)
        try:
            b0, b1 = s.recv(2)
        except Exception:
            break
        ln = b1 & 0x7F
        if ln == 126:
            ln = struct.unpack(">H", s.recv(2))[0]
        data = b""
        while len(data) < ln:
            chunk = s.recv(ln - len(data))
            if not chunk:
                break
            data += chunk
        print(data.decode(errors="ignore"))
        n += 1
    s.close()


def cmd_ui(a):
    """改界面状态：抽屉 / 纸张 / 网格 / 录制"""
    act, val = a.action, (a.value or "")
    path = {
        "sheet": "/sheet?name=" + (val or "menu"),
        "close": "/sheet?name=close",
        "paper": "/paper?p=" + (val or "0"),
        "grid": "/grid?on=" + (val or "1"),
        "rec": "/rec?act=" + (val or "start"),
        "frec": "/frame?act=" + (val or "start"),
        "state": "/state",
    }.get(act)
    if path is None:
        print("未知动作，可用：sheet close paper grid rec frec state")
        return 1
    print(get(path, timeout=30))


def remember_port(p):
    try:
        open(PORTFILE, "w").write(str(p))
    except Exception:
        pass


def current_port():
    """优先 :8787，其次上次用过的端口，最后扫一遍 8787-8795"""
    global API
    cands = [8787]
    try:
        cands.insert(0, int(open(PORTFILE).read().strip()))
    except Exception:
        pass
    cands += [p for p in range(8787, 8796)]
    seen = set()
    for p in cands:
        if p in seen:
            continue
        seen.add(p)
        try:
            import urllib.request
            urllib.request.urlopen("http://127.0.0.1:%d/state" % p, timeout=1).read()
            API = "http://127.0.0.1:%d" % p
            return p
        except Exception:
            continue
    return 8787


def cmd_lan(a):
    v = a.value or ""
    q = ""
    if v in ("0", "1"):
        q = "?on=" + v
    elif v.startswith("token="):
        q = "?token=" + v[6:]
    elif v.startswith("port="):
        current_port()
        q = "?port=" + v[5:]
    print(get("/lan" + q, timeout=20))
    if v.startswith("port="):
        remember_port(v[5:])


def cmd_draw(a):
    env = {"INK_TW": a.tw, "DEPTH": "1" if a.depth else "0"}
    if a.preset:
        env["PRESET"] = a.preset
    args = [a.img] + (["--push"] if a.push else [])
    return run("ink_color.py", args, env)


def cmd_pencil(a):
    return run("ink_v16.py", [a.img] + (["--push"] if a.push else []), {"INK_TW": a.tw})


def cmd_pair(a):
    return run("combo.py", [], {"TW": a.tw})


def cmd_fill(a):
    env = {"INK_TW": a.tw}
    if a.preset:
        env["PRESET"] = a.preset
    return run("fill_draw.py", [a.img, a.tw], env)


def cmd_depth(a):
    pre = a.out[:-4] if a.out.lower().endswith(".png") else a.out
    return run("depth.py", [a.img, pre])


def cmd_tile(a):
    return run("tile_export.py", [a.out, a.scale, a.tile])


def cmd_finish(a):
    return run("finish.py", [a.src, a.dst])


def cmd_check(a):
    args = [a.src, a.dst] + (["--out", a.heat] if a.heat else [])
    return run("colorcheck.py", args)


def cmd_brushes(a):
    return run("brush_test.py", [a.img, a.tw])


def main():
    ap = argparse.ArgumentParser(prog="mojie", description="墨界整合包统一入口")
    sub = ap.add_subparsers(dest="cmd", required=True)

    sub.add_parser("doctor").set_defaults(f=cmd_doctor)

    p = sub.add_parser("draw"); p.add_argument("img"); p.add_argument("--tw", type=int, default=1000)
    p.add_argument("--preset", default=None); p.add_argument("--depth", action="store_true")
    p.add_argument("--push", action="store_true"); p.set_defaults(f=cmd_draw)

    p = sub.add_parser("pencil"); p.add_argument("img"); p.add_argument("--tw", type=int, default=520)
    p.add_argument("--push", action="store_true"); p.set_defaults(f=cmd_pencil)

    p = sub.add_parser("pair"); p.add_argument("img1"); p.add_argument("img2")
    p.add_argument("--tw", type=int, default=900); p.set_defaults(f=cmd_pair)

    p = sub.add_parser("fill"); p.add_argument("img"); p.add_argument("--tw", type=int, default=1000)
    p.add_argument("--preset", default="fill_base"); p.set_defaults(f=cmd_fill)

    p = sub.add_parser("depth"); p.add_argument("img"); p.add_argument("--out", default="/root/depth_out.png")
    p.set_defaults(f=cmd_depth)

    p = sub.add_parser("tile"); p.add_argument("out"); p.add_argument("scale", nargs="?", default="1.0")
    p.add_argument("tile", nargs="?", default="1400"); p.set_defaults(f=cmd_tile)

    p = sub.add_parser("finish"); p.add_argument("src"); p.add_argument("dst"); p.set_defaults(f=cmd_finish)

    p = sub.add_parser("check"); p.add_argument("src"); p.add_argument("dst")
    p.add_argument("--heat", default=None); p.set_defaults(f=cmd_check)

    p = sub.add_parser("brushes"); p.add_argument("img"); p.add_argument("tw", nargs="?", default="700")
    p.set_defaults(f=cmd_brushes)

    p = sub.add_parser("api"); p.add_argument("what")
    p.add_argument("arg", nargs="?", default=None)
    p.add_argument("--host", default=None, help="外部地址，如 192.168.1.11:8787")
    p.set_defaults(f=cmd_api)

    p = sub.add_parser("ui"); p.add_argument("action")
    p.add_argument("value", nargs="?", default=None); p.set_defaults(f=cmd_ui)

    p = sub.add_parser("lan"); p.add_argument("value", nargs="?", default=None)
    p.set_defaults(f=cmd_lan)

    p = sub.add_parser("conn"); p.set_defaults(f=cmd_conn)

    p = sub.add_parser("ws")
    p.add_argument("--host", default=None, help="如 192.168.1.11:8787")
    p.add_argument("--count", type=int, default=None, help="收几条就退出")
    p.add_argument("--send", default=None, help='发送 JSON 命令，如 {"path":"/line?x1=0&y1=0&x2=200&y2=100"}')
    p.add_argument("--follow", action="store_true", help="持续跟随（默认 8 秒没消息就退出）")
    p.set_defaults(f=cmd_ws)

    a = ap.parse_args()
    sys.exit(a.f(a) or 0)


if __name__ == "__main__":
    main()
