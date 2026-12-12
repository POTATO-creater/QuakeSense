#!/usr/bin/env python3
"""
生成 Google Play / 应用商店用的素材图。

产出（存到 store/）：
  feature-graphic-1024x500.png   Play 商店特色图（必填）
  play-icon-512.png              商店图标（必填，512x512，无透明）
  promo-*.png                    备用宣传图

为什么用脚本而不是手工出图：
  Play 商店的尺寸是硬性校验（1024x500 不接受任何偏差），
  脚本能保证每次都是精确像素，而且改文案只改一行字。
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os

BG_TOP = (15, 18, 22)
BG_BOTTOM = (26, 32, 40)
RED = (229, 72, 77)
RED_GLOW = (229, 72, 77, 90)
AMBER = (255, 176, 32)
WHITE = (230, 232, 235)
GREY = (168, 176, 185)

CJK_BOLD = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
CJK_REG = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"


def font(path, size, index=2):
    """ttc 里 index=2 通常是 SC（简体中文）。"""
    try:
        return ImageFont.truetype(path, size, index=index)
    except Exception:
        return ImageFont.truetype(path, size, index=0)


def gradient(size, top, bottom):
    w, h = size
    base = Image.new("RGB", (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        base.putpixel((0, y), tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)))
    return base.resize((w, h), Image.BILINEAR)


# 与应用图标、Drawable 完全一致的波形折线（24 画布归一化坐标）
WAVE = [
    (2.6, 12.8), (5.9, 12.8), (7.8, 8.0), (9.9, 17.9), (12.0, 4.8),
    (14.1, 16.0), (16.1, 10.2), (17.8, 12.8), (21.4, 12.8),
]


def wave_points(scale, offset_x, offset_y):
    return [(offset_x + x * scale, offset_y + y * scale) for x, y in WAVE]


def draw_feature_graphic(path, title="震知", subtitle="实时地震速报 · 中国台网 / 日本气象厅"):
    W, H = 1024, 500
    img = gradient((W, H), BG_TOP, BG_BOTTOM).convert("RGBA")
    d = ImageDraw.Draw(img)

    # 右侧波形：先画一层模糊做辉光，再叠实线
    scale = 15.5
    ox, oy = 560, 90
    pts = wave_points(scale, ox, oy)

    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.line(pts, fill=RED_GLOW, width=18, joint="curve")
    glow = glow.filter(ImageFilter.GaussianBlur(14))
    img = Image.alpha_composite(img, glow)

    # 波形底部的淡淡网格，强调"监测"感
    grid = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    grd = ImageDraw.Draw(grid)
    for gy in range(120, 420, 40):
        grd.line([(520, gy), (1010, gy)], fill=(255, 255, 255, 8), width=1)
    img = Image.alpha_composite(img, grid)
    d = ImageDraw.Draw(img)

    d.line(pts, fill=RED, width=7, joint="curve")
    r = 3.5
    for p in (pts[0], pts[-1]):
        d.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=RED)

    # 主标题
    f_title = font(CJK_BOLD, 112)
    d.text((92, 112), title, font=f_title, fill=WHITE)

    # 副标题：跟着标题的实际底边排版，避免字号一改就重叠
    t_left, t_top, t_right, t_bottom = d.textbbox((92, 112), title, font=f_title)
    f_sub = font(CJK_REG, 26)
    sub_y = t_bottom + 18
    d.text((96, sub_y), subtitle, font=f_sub, fill=GREY)

    # 左下：小图标方标 + 英文名
    box = 46
    bx, by = 96, 340
    d.rounded_rectangle([bx, by, bx + box, by + box], radius=13, fill=(22, 26, 32))
    small = wave_points(box / 24.0 * 0.86, bx + box * 0.07, by + box * 0.07)
    d.line(small, fill=RED, width=max(2, int(box * 0.055)), joint="curve")

    f_brand = font(CJK_BOLD, 26)
    d.text((bx + box + 14, by + 10), "QuakeSense", font=f_brand, fill=WHITE)

    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.convert("RGB").save(path, quality=95)
    print("生成:", path, img.size)


def draw_icon(size, path):
    """商店图标：圆角深色底 + 波形，无透明（Play 要求）"""
    ss = 4
    S = size * ss
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, S - 1, S - 1], radius=int(S * 0.225), fill=(16, 20, 24, 255))

    inner = S * 0.86
    off = (S - inner) / 2
    pts = wave_points(inner / 24.0, off, off)
    d.line(pts, fill=RED, width=max(3, int(S * 0.070)), joint="curve")
    r = S * 0.035
    for p in (pts[0], pts[-1]):
        d.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=RED)

    img.resize((size, size), Image.LANCZOS).convert("RGB").save(path)
    print("生成:", path)


if __name__ == "__main__":
    draw_feature_graphic("store/feature-graphic-1024x500.png")
    draw_icon(512, "store/play-icon-512.png")
