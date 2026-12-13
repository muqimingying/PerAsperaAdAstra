"""生成画作附属包的全部内容，并把封面相同的画合并成一幅。

用法：
    python tools/gen-paintings.py

素材：tools/covers/embedded/disc_01.png … disc_41.png（原始专辑封面，不入库）
输出（paint-mod/src/main 下）：
    resources/assets/perasperaadastra/textures/painting/disc_NN.png   墙上的画，1024×1024
    resources/data/perasperaadastra/painting_variant/disc_NN.json     画的数据（3×3）
    resources/assets/perasperaadastra_paint/models/item/…             物品模型（原版空白画图标）
    resources/assets/perasperaadastra_paint/lang/…                    名字
    java/com/perasperaadastra/paint/PaintingIds.java                   保留哪些画

很多首歌共用同一张专辑封面，如果每首歌都做一幅画，墙上会出现完全一样的画。
这里按图片内容分组，每种封面只保留一幅（编号最小的那一首），画名取这一组的共同名字。
画的数据 id 沿用 perasperaadastra:disc_NN，之前放在墙上的画（保留的那些）不会失效。

可以重复运行：会删掉不再需要的旧贴图、旧数据和旧模型。
"""
import hashlib
import json
import os
import re

from PIL import Image, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "tools", "covers", "embedded")
PM = os.path.join(ROOT, "paint-mod", "src", "main")
RES = os.path.join(PM, "resources")
TEX = os.path.join(RES, "assets", "perasperaadastra", "textures", "painting")
DATA = os.path.join(RES, "data", "perasperaadastra", "painting_variant")
MODELS = os.path.join(RES, "assets", "perasperaadastra_paint", "models", "item")
LANG = os.path.join(RES, "assets", "perasperaadastra_paint", "lang")
IDS = os.path.join(PM, "java", "com", "perasperaadastra", "paint", "PaintingIds.java")

SIZE = 1024  # 3×3 格，每格约 341 像素
COUNT = 41
# 封面不一样、但要共用同一幅画的：编号 → 并进哪一幅（用那一幅的封面）
SHARED = {7: 3}   # 南三环东路（Live in 昆明 20231210）并进 Live 组
PAREN = re.compile(r"\s*[（(]([^（）()]*)[）)]\s*$")


def disc(i):
    return "disc_%02d" % i


def cover_groups():
    """按图片内容分组：{图片指纹: [唱片编号, …]}，编号从小到大。"""
    groups = {}
    for i in range(1, COUNT + 1):
        with open(os.path.join(SRC, disc(i) + ".png"), "rb") as f:
            groups.setdefault(hashlib.md5(f.read()).hexdigest(), []).append(i)
    lists = [sorted(g) for g in groups.values()]
    # 封面不同、但要并成一幅的（编号 → 并到哪一幅的封面）。南三环东路（Live）并进 Live 组
    for src, target in SHARED.items():
        a = next(g for g in lists if src in g)
        b = next(g for g in lists if target in g)
        if a is not b:
            lists.remove(a)
            lists[lists.index(b)] = sorted(b + a)
    return sorted(lists)


def split_title(title):
    """把"曲名（补充说明）"拆成 (曲名, 补充说明或 None)。"""
    m = PAREN.search(title)
    return (title[:m.start()].strip(), m.group(1).strip()) if m else (title.strip(), None)


def unique(seq):
    out = []
    for x in seq:
        if x and x not in out:
            out.append(x)
    return out


def merged_title(titles):
    """一组共用封面的歌，画名取它们的共同名字；没有共同名字时用" / "连起来。"""
    parts = [split_title(t) for t in titles]
    bases = unique(p[0] for p in parts)
    if len(bases) == 1:
        return bases[0]                               # 嗵嗵 / 最终观测
    notes = unique(p[1] for p in parts)
    if len(notes) == 1:
        return notes[0]                               # 电影《匿杀》插曲
    if all(n and n.startswith("Live in") for _, n in parts):
        return "Live in " + " / ".join(unique(n[len("Live in"):].strip() for _, n in parts))
    return " / ".join(bases)                          # 佐子 / 阿姐鼓


def song_title(subtitles, old, i):
    """第 i 首歌的名字，用来给合并后的画起名。

    字幕里只显示"黑胶唱片机：播放"，不含歌名，所以歌名单独记在 tools/song-titles.json。
    表里没有的（新加的歌）才退回从字幕里取：去掉前缀和"— 歌手"。
    """
    if NAMES.get(disc(i)):
        return NAMES[disc(i)]
    line = subtitles.get("subtitles.perasperaadastra.%s" % disc(i), "")
    line = line.split("：", 1)[-1] if "：" in line else line.split(":", 1)[-1]
    line = re.sub(r"^\s*(播放|now playing)\s*", "", line, flags=re.IGNORECASE)
    line = re.sub(r"\s+—\s+\S+\s*$", "", line).strip()
    return line or old.get("painting.perasperaadastra.%s.title" % disc(i), disc(i))


def load(path, fallback):
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    return fallback


# 歌名表：字幕里不显示歌名了，画名要用的歌名单独记在这里
NAMES = load(os.path.join(ROOT, "tools", "song-titles.json"), {})


def save_json(path, data):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


def keep_only(folder, prefix, suffix, keep_names):
    """删掉 folder 里 prefix+xxx+suffix 形式、但 xxx 不在 keep_names 里的旧文件。"""
    removed = 0
    if os.path.isdir(folder):
        for name in os.listdir(folder):
            m = re.fullmatch(re.escape(prefix) + r"(.+?)" + re.escape(suffix), name)
            if m and "disc_" + m.group(1) not in keep_names:
                os.remove(os.path.join(folder, name))
                removed += 1
    return removed


def main():
    for d in (TEX, DATA, MODELS, LANG):
        os.makedirs(d, exist_ok=True)

    # 上一次生成的名字（没有就退回成用编号当名字）
    old_zh = load(os.path.join(LANG, "zh_cn.json"), {})
    old_en = load(os.path.join(LANG, "en_us.json"), {})
    # 主模组的语言文件：歌名以那里的字幕为准
    main_lang = os.path.join(ROOT, "src", "main", "resources", "assets", "perasperaadastra", "lang")
    main_zh = load(os.path.join(main_lang, "zh_cn.json"), {})
    main_en = load(os.path.join(main_lang, "en_us.json"), {})
    zh, en = {}, {}
    keep = []
    removed = 0

    for members in cover_groups():
        first = members[0]
        name = disc(first)
        keep.append(name)
        # 贴图：原图不足 900 像素的（嗵嗵 640、佐子/阿姐鼓 480）做轻微锐化补偿
        im = Image.open(os.path.join(SRC, name + ".png")).convert("RGB")
        out = im.resize((SIZE, SIZE), Image.LANCZOS)
        if im.width < 900:
            out = out.filter(ImageFilter.UnsharpMask(radius=2.2, percent=55, threshold=2))
        out.save(os.path.join(TEX, name + ".png"), optimize=True)
        save_json(os.path.join(DATA, name + ".json"),
                  {"asset_id": "perasperaadastra:" + name, "height": 3, "width": 3})
        save_json(os.path.join(MODELS, "cover_painting_" + name + ".json"),
                  {"parent": "minecraft:item/painting"})
        # 名字直接取主模组里每首歌的名字（"唱片机播放：歌名 — 歌手"那一行）。
        # 单曲保留完整原名；几首歌共用封面时合并，画名取这一组的共同名字；作者沿用原来的
        key = "painting.perasperaadastra.%s" % name
        if len(members) == 1:
            zh[key + ".title"] = song_title(main_zh, old_zh, first)
            en[key + ".title"] = song_title(main_en, old_en, first)
        else:
            zh[key + ".title"] = merged_title([song_title(main_zh, old_zh, i) for i in members])
            en[key + ".title"] = merged_title([song_title(main_en, old_en, i) for i in members])
        zh[key + ".author"] = old_zh.get(key + ".author", "循此苦旅 以达天际")
        en[key + ".author"] = old_en.get(key + ".author", "Per Aspera Ad Astra")
        print("  %-8s  %d 首共用  %s" % (name, len(members), zh[key + ".title"]))

    removed += keep_only(TEX, "disc_", ".png", keep)
    removed += keep_only(DATA, "disc_", ".json", keep)
    removed += keep_only(MODELS, "cover_painting_disc_", ".json", keep)

    tab_zh = {"itemGroup.perasperaadastra_paint": "循此苦旅 · 封面画",
              "item.perasperaadastra_paint.cover_painting": "封面画"}
    tab_en = {"itemGroup.perasperaadastra_paint": "Per Aspera · Cover Paintings",
              "item.perasperaadastra_paint.cover_painting": "Cover Painting"}
    save_json(os.path.join(LANG, "zh_cn.json"), {**tab_zh, **zh})
    save_json(os.path.join(LANG, "en_us.json"), {**tab_en, **en})

    with open(IDS, "w", encoding="utf-8") as f:
        f.write(
            "package com.perasperaadastra.paint;\n\n"
            "/**\n"
            " * 由 tools/gen-paintings.py 生成，不要手改。\n"
            " * 封面相同的歌只做一幅画，这里列出保留的画各自用的是哪一张唱片的封面（编号）。\n"
            " */\n"
            "public final class PaintingIds {\n\n"
            "    public static final int[] DISCS = {%s};\n\n"
            "    private PaintingIds() {\n"
            "    }\n"
            "}\n" % ", ".join(str(int(k[5:])) for k in keep))
    print("完成：%d 幅画（原 %d 张），清理旧文件 %d 个" % (len(keep), COUNT, removed))


if __name__ == "__main__":
    main()
