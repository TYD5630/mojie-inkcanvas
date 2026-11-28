# 参与开发

三条就够：

1. **先开 issue 说清楚要改什么**，尤其是改 `CanvasView` 的矩阵/笔画/序列化 —— 那块一改，旧存档（`canvas_state.dat`、`.ink`）就可能读不出来。
2. **一个 PR 只做一件事**，附上「怎么验的」：截图、`curl` 输出、或者 `python3 mojie.py doctor` 的结果。
3. **不要提交模型权重**（`*.onnx`，已在 `.gitignore`）、不要把别人的照片/画稿放进 `samples/`。

细节和扩展点见 [docs/开源与二次开发.md](docs/开源与二次开发.md)。
