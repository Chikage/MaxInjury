# 撞刻黑 · Crashcut SC Display

为 Max Injury 移植版设计的简体中文显示字型，基于随包的 Noto Sans SC Regular 改绘，并非从零绘制的整套中文字库。

- **字形**：加厚笔画，收窄字面并向右倾斜约 6°；削去汉字左上、右下的棱角，在左侧留一道短楔形切口，呼应原标志的磕碰感。切口不横贯字身，以免复杂汉字在小屏上破碎。
- **数字**：独立绘制七段式等宽数字，使用斜切接缝；连续计分时不会因为数字宽度不同而跳动。
- **用途**：菜单按钮、内置关卡标题和主要分数用撞刻黑。教程和小号说明使用原版 Noto Sans SC。玩家输入的名字若含子集以外的字，整条标签切换至正文字体。

`assets/fonts/CrashcutSC-Display.ttf` 为已生成的文件，两端可直接离线使用。字库覆盖游戏界面所用字、基本 ASCII 和全角空格，不是通用中文输入字体。字型继承原字体的 SIL Open Font License 1.1；分发时请附带 `assets/fonts/LICENSE.noto`。源字体版权为 © 2014–2021 Adobe。

[游戏主菜单（Android 模拟器）](../dist/verification/android-zh-menu.png) · [结算页与七段式数字](../dist/verification/android-zh-score.png)

## 修改或补字

修改 `GameText.java` 或 `GameUi.java` 的文案后，可在仓库根目录重新生成。日常 Gradle 构建无须安装制字工具。

```sh
python3 -m venv /tmp/crashcut-font
/tmp/crashcut-font/bin/pip install 'fonttools==4.60.2' 'skia-pathops==0.8.0.post2'
/tmp/crashcut-font/bin/python tools/build_display_font.py
```
