#!/usr/bin/env python3
"""Play 스토어 그래픽 만들기: 아이콘(512), 그래픽 이미지(1024×500), 꾸민 스크린샷 × 4개 언어
(휴대폰 1080×1920 6장, 태블릿 가로 2560×1440 4장 — 7·10인치 태블릿 칸에 같은 이미지를 쓴다).

먼저 원본 화면을 렌더링한다:  ./gradlew :app:testDebugUnitTest --tests '*.Store*'   (→ build/store-raw(-tablet)/<언어>/)
글꼴 원본이 필요하다:           scripts/fetch_fonts.sh                              (→ content/.cache/fonts/)
그다음:                         python3 scripts/make_store_assets.py                 (→ docs/store/graphics/, Pillow 필요)
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
RAW = ROOT / "build/store-raw"
RAW_TABLET = ROOT / "build/store-raw-tablet"
OUT = ROOT / "docs/store/graphics"
FONTS = ROOT / "content/.cache/fonts"

PAPER = (247, 241, 227)
GRID = (205, 220, 232)
INK = (38, 48, 79)
INK_SOFT = (96, 104, 130)
RED = (226, 84, 58)
HIGHLIGHT = (255, 221, 87)
TAPE = (236, 214, 150, 200)

LANGS = {
    # Play Console 언어 코드: (원본 폴더, 손글씨 글꼴, 앱 이름, 그래픽 이미지 문구)
    "ko-KR": ("ko", "gaegu-Gaegu-Bold.ttf", "노노그램 노트", "숫자로 그리는 그림 퍼즐"),
    "en-US": ("en", "gaegu-Gaegu-Bold.ttf", "Nonogram Notebook", "Draw pictures with numbers"),
    "ja-JP": ("ja", "kleeone-KleeOne-SemiBold.ttf", "ノノグラムノート", "数字でえがく お絵かきパズル"),
    "zh-TW": ("zh", "iansui-Iansui-Regular.ttf", "數織筆記本", "用數字畫出圖畫的謎題"),
}

# 원본 화면 이름 → 언어별 (큰 문구, 작은 문구)
CAPTIONS = {
    "1_color": {
        "ko-KR": ("숫자를 따라 칠하면", "숨은 그림이 나타나요"),
        "en-US": ("Fill by the numbers", "and reveal the hidden picture"),
        "ja-JP": ("数字のとおりに塗ると", "かくれた絵があらわれる"),
        "zh-TW": ("照著數字塗格子", "隱藏的圖畫就會出現"),
    },
    "2_done": {
        "ko-KR": ("완성하면 컬러 그림으로!", "잘했어요 도장까지 쾅"),
        "en-US": ("Watch it come to life", "in full color, with a stamp"),
        "ja-JP": ("完成するとカラーの絵に！", "ごほうびスタンプつき"),
        "zh-TW": ("完成後變成彩色圖畫！", "還有獎勵印章"),
    },
    "3_home": {
        "ko-KR": ("매일 새로운 오늘의 퍼즐", "연속 기록을 이어가 보세요"),
        "en-US": ("A new puzzle every day", "Keep your streak going"),
        "ja-JP": ("毎日とどく今日のパズル", "連続記録をのばそう"),
        "zh-TW": ("每天都有新的每日謎題", "挑戰你的連續紀錄"),
    },
    "4_gallery": {
        "ko-KR": ("2,500개가 넘는 그림 퍼즐", "나만의 컬렉션을 채워요"),
        "en-US": ("2,500+ picture puzzles", "Build your own collection"),
        "ja-JP": ("2,500問以上の絵パズル", "自分だけのコレクションを"),
        "zh-TW": ("超過 2,500 道圖畫謎題", "收集屬於你的作品"),
    },
    "5_dark": {
        "ko-KR": ("밤에도 눈이 편한 다크 모드", "흑백부터 컬러 퍼즐까지"),
        "en-US": ("Easy on the eyes at night", "Black & white and color puzzles"),
        "ja-JP": ("夜もやさしいダークモード", "白黒パズルもカラーパズルも"),
        "zh-TW": ("夜間也舒適的深色模式", "黑白與彩色謎題都有"),
    },
    "6_tutorial": {
        "ko-KR": ("처음이어도 괜찮아요", "연습판으로 규칙을 쉽게"),
        "en-US": ("New to nonograms?", "Learn on a practice board"),
        "ja-JP": ("はじめてでも大丈夫", "練習ボードでかんたんに"),
        "zh-TW": ("第一次玩也沒問題", "用練習盤輕鬆學會"),
    },
}

# 그래픽 이미지에 그릴 퍼즐 그림 (팩, 퍼즐 id)
FEATURE_PICTURES = [("color-nature-2", "fe-fox-c15"), ("color-nature-3", "fe-tiger_face-c15"), ("color-travel-3", "fe-desert_island-c15")]


def font(name, size):
    return ImageFont.truetype(str(FONTS / name), size)


def paper(w, h, cell=36):
    img = Image.new("RGB", (w, h), PAPER)
    d = ImageDraw.Draw(img)
    for x in range(0, w, cell):
        d.line([(x, 0), (x, h)], fill=GRID, width=1)
    for y in range(0, h, cell):
        d.line([(0, y), (w, y)], fill=GRID, width=1)
    return img


def fit_font(name, text, size, max_w):
    f = font(name, size)
    while f.getlength(text) > max_w and size > 20:
        size -= 2
        f = font(name, size)
    return f


def highlight_text(img, xy, text, f, anchor="mm"):
    """형광펜으로 칠한 듯한 띠 위에 글자"""
    d = ImageDraw.Draw(img, "RGBA")
    l, t, r, b = d.textbbox(xy, text, font=f, anchor=anchor)
    pad = 14
    band = [(l - pad, t + (b - t) * 0.45), (r + pad, b + 6)]
    d.rounded_rectangle(band, radius=10, fill=HIGHLIGHT + (230,))
    d.text(xy, text, font=f, fill=INK, anchor=anchor)


def sticker(img, shot, box_xy, radius, border=10, shadow=14, angle=0.0):
    """앱의 스티커 스타일: 잉크 테두리 + 딱 떨어지는 그림자, 살짝 기울임"""
    w, h = shot.size
    W, H = w + border * 2 + shadow, h + border * 2 + shadow
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.rounded_rectangle([shadow, shadow, W - 1, H - 1], radius=radius + border, fill=INK)
    d.rounded_rectangle([0, 0, W - shadow - 1, H - shadow - 1], radius=radius + border, fill=INK)
    mask = Image.new("L", shot.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, h - 1], radius=radius, fill=255)
    layer.paste(shot, (border, border), mask)
    if angle:
        layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)
    x, y = box_xy
    img.paste(layer, (x - layer.width // 2, y), layer)
    return layer.size


def tape(img, cx, cy, w=170, h=54, angle=-6):
    t = Image.new("RGBA", (w, h), TAPE)
    t = t.rotate(angle, resample=Image.BICUBIC, expand=True)
    img.paste(t, (cx - t.width // 2, cy - t.height // 2), t)


def screenshot(lang, raw_name, title, sub, font_name, index):
    W, H = 1080, 1920
    img = paper(W, H)
    f1 = fit_font(font_name, title, 92, W - 120)
    f2 = fit_font(font_name, sub, 54, W - 160)
    highlight_text(img, (W // 2, 170), title, f1)
    ImageDraw.Draw(img).text((W // 2, 290), sub, font=f2, fill=INK_SOFT, anchor="mm")

    shot = Image.open(RAW / LANGS[lang][0] / f"{raw_name}.png").convert("RGB")
    sh = 1430
    sw = round(shot.width * sh / shot.height)
    shot = shot.resize((sw, sh), Image.LANCZOS)
    angle = 1.6 if index % 2 else -1.6
    sticker(img, shot, (W // 2, 390), radius=44, angle=angle)
    tape(img, W // 2, 400, angle=-5 if index % 2 else 5)
    return img


def tablet_screenshot(lang, raw_name, title, sub, font_name, index):
    W, H = 2560, 1440
    img = paper(W, H, cell=48)
    f1 = fit_font(font_name, title, 112, W - 400)
    f2 = fit_font(font_name, sub, 62, W - 400)
    highlight_text(img, (W // 2, 130), title, f1)
    ImageDraw.Draw(img).text((W // 2, 250), sub, font=f2, fill=INK_SOFT, anchor="mm")

    shot = Image.open(RAW_TABLET / LANGS[lang][0] / f"{raw_name}.png").convert("RGB")
    sh = 1000
    sw = round(shot.width * sh / shot.height)
    shot = shot.resize((sw, sh), Image.LANCZOS)
    sticker(img, shot, (W // 2, 340), radius=36, angle=0.8 if index % 2 else -0.8)
    tape(img, W // 2, 352, w=220, h=64, angle=-4 if index % 2 else 4)
    return img


def picture(pack, pid, cell):
    p = next(x for x in json.loads((ROOT / "content/packs" / f"{pack}.json").read_text())["puzzles"] if x["id"] == pid)
    pal, rows = p["reveal"]["palette"], p["reveal"]["rows"]
    w, h = len(rows[0]), len(rows)
    img = Image.new("RGBA", (w * cell, h * cell), (255, 253, 247, 255))
    d = ImageDraw.Draw(img)
    for r, row in enumerate(rows):
        for c, ch in enumerate(row):
            if ch == ".":
                continue
            v = int(ch) if ch.isdigit() else ord(ch) - ord("a") + 10
            d.rectangle([c * cell, r * cell, (c + 1) * cell - 1, (r + 1) * cell - 1], fill=pal[v - 1])
    return img


def feature_graphic(lang):
    _, font_name, name, tagline = LANGS[lang]
    W, H = 1024, 500
    img = paper(W, H, cell=28)
    # 왼쪽: 완성한 그림 세 장 (폴라로이드처럼 기울여 겹침)
    for i, (pack, pid) in enumerate(FEATURE_PICTURES):
        pic = picture(pack, pid, 11)
        card = Image.new("RGB", (pic.width + 28, pic.height + 64), (255, 253, 247))
        card.paste(pic, (14, 14), pic)
        sticker(img, card, (140 + i * 105, 70 + (i % 2) * 70), radius=6, border=4, shadow=8, angle=(-8, 5, -3)[i])
    tape(img, 250, 90, w=120, h=40, angle=4)
    # 오른쪽: 앱 이름 + 한 줄 소개
    cx = 770
    f1 = fit_font(font_name, name, 84, 430)
    f2 = fit_font(font_name, tagline, 40, 430)
    highlight_text(img, (cx, 205), name, f1)
    ImageDraw.Draw(img).text((cx, 300), tagline, font=f2, fill=INK_SOFT, anchor="mm")
    # 빨간 색연필 밑줄
    d = ImageDraw.Draw(img)
    pts = [(cx - 150 + i * 15, 345 + 4 * math.sin(i * 0.9)) for i in range(21)]
    d.line(pts, fill=RED, width=6, joint="curve")
    return img


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    icon = Image.open(ROOT / "app/src/main/ic_launcher-playstore.png").convert("RGBA")
    assert icon.size == (512, 512)
    icon.save(OUT / "icon_512.png")
    for lang, (_, font_name, _, _) in LANGS.items():
        d = OUT / lang
        d.mkdir(exist_ok=True)
        feature_graphic(lang).save(d / "feature_graphic_1024x500.png")
        for i, (raw, caps) in enumerate(CAPTIONS.items(), 1):
            title, sub = caps[lang]
            screenshot(lang, raw, title, sub, font_name, i).save(d / f"screenshot_{i}.png")
            if (RAW_TABLET / LANGS[lang][0] / f"{raw}.png").exists():
                tablet_screenshot(lang, raw, title, sub, font_name, i).save(d / f"tablet_screenshot_{i}.png")
    print("written to", OUT)


if __name__ == "__main__":
    main()
