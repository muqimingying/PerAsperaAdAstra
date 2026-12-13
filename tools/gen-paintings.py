#!/usr/bin/env python3
"""生成画作附属包的 41 张墙画贴图（1024×1024）。

用法：
    python tools/gen-paintings.py

素材：tools/covers/embedded/disc_01.png … disc_41.png（原始专辑封面，不入库）
输出：paint-mod/src/main/resources/assets/perasperaadastra/textures/painting/disc_NN.png

这套贴图由第三方专辑封面生成，出于版权考虑不放进仓库，本地构建前先跑一次本脚本。
"""
import os

from PIL import Image, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "tools", "covers", "embedded")
OUT = os.path.join(ROOT, "paint-mod", "src", "main", "resources",
                   "assets", "perasperaadastra", "textures", "painting")

SIZE = 1024  # 3×3 格，每格约 341 像素


def main() -> None:
    os.makedirs(OUT, exist_ok=True)
    for i in range(1, 42):
        disc = "disc_%02d" % i
        src = os.path.join(SRC, disc + ".png")
        if not os.path.exists(src):
            raise SystemExit("缺少素材: %s" % src)
        im = Image.open(src).convert("RGB")
        out = im.resize((SIZE, SIZE), Image.LANCZOS)
        # 原图不足 900 像素的（嗵嗵 640、佐子/阿姐鼓 480）做轻微锐化补偿
        if im.width < 900:
            out = out.filter(ImageFilter.UnsharpMask(radius=2.2, percent=55, threshold=2))
        out.save(os.path.join(OUT, disc + ".png"), optimize=True)
        print("  %s  %d -> %d" % (disc, im.width, SIZE))
    print("完成：41 张贴图已写入", OUT)


if __name__ == "__main__":
    main()
