#!/usr/bin/env python3
"""
生成桌面图标（各密度 PNG）。

设计：深色圆角底 + 一条地震波形。波形坐标与应用内 Logo（QuakeIcons.WaveMark）、
商店特色图完全一致 —— 改图标时三处必须一起改。

输出：
  app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/
      ic_launcher.png           普通图标（圆角方）
      ic_launcher_round.png     圆形图标
      ic_launcher_foreground.png 自适应图标前景（透明底，留安全边距）

用法：python3 scripts/gen_icons.py
"""
from PIL import Image, ImageDraw
import os

BG = (16, 20, 24, 255)
RED = (229, 72, 77, 255)

# 与 QuakeIcons.WaveMark / gen_store_assets.py 同一组坐标（24x24 网格）
WAVE = [
    (2.6, 12.8), (5.9, 12.8), (7.8, 8.0), (9.9, 17.9), (12.0, 4.8),
    (14.1, 16.0), (16.1, 10.2), (17.8, 12.8), (21.4, 12.8),
]

DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
BASE = "app/src/main/res"


def draw(size, shape="rounded", with_bg=True, wave_scale=0.86):
    """超采样 4 倍再缩小，边缘才不毛糙。"""
    ss = 4
    S = size * ss
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    if with_bg:
        if shape == "circle":
            d.ellipse([0, 0, S - 1, S - 1], fill=BG)
        elif shape == "rounded":
            d.rounded_rectangle([0, 0, S - 1, S - 1], radius=int(S * 0.225), fill=BG)
        else:
            d.rectangle([0, 0, S - 1, S - 1], fill=BG)

    # 把 24x24 网格映射到画布，wave_scale<1 时整体缩小并居中（自适应图标留安全区）
    span = S * wave_scale
    off = (S - span) / 2
    pts = [(off + x / 24.0 * span, off + y / 24.0 * span) for x, y in WAVE]

    width = max(2, int(S * 0.066 * wave_scale))
    d.line(pts, fill=RED, width=width, joint="curve")
    r = width / 2
    for p in (pts[0], pts[-1]):
        d.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=RED)

    return img.resize((size, size), Image.LANCZOS)


def main():
    for name, size in DENSITIES.items():
        out = os.path.join(BASE, f"mipmap-{name}")
        os.makedirs(out, exist_ok=True)

        draw(size, "rounded").save(os.path.join(out, "ic_launcher.png"))
        draw(size, "circle").save(os.path.join(out, "ic_launcher_round.png"))

        # 自适应图标前景：108dp 画布，内容缩到 62/108，避开各厂商遮罩裁切
        fg_size = round(size * 108 / 48)
        draw(fg_size, with_bg=False, wave_scale=0.72).save(
            os.path.join(out, "ic_launcher_foreground.png")
        )
        print(f"  {name}: {size}px + foreground {fg_size}px")

    print("图标已生成到", BASE)


if __name__ == "__main__":
    main()
