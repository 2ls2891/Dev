"""
손글씨 글꼴을 앱에 쓰는 글자만 남겨 작게 만든다 (SIL OFL 1.1: 수정본도 OFL, 예약 글꼴 이름 없음).

  scripts/fetch_fonts.sh && python3 scripts/subset_fonts.py  (pip install fonttools)

- 글자 출처: 그 언어의 strings.xml + 퍼즐·팩 이름(content/packs) + 기본 글자(영문·숫자·문장부호) + 날짜 표기
- 결과: app/src/main/res/font/hand.ttf (한국어·영어 등), hand_ja.ttf, hand_zh_hant.ttf
  (앱이 언어에 맞는 것을 고른다: ui/theme/Theme.kt 의 HandFont)
- 문자열이나 퍼즐을 바꾸면 다시 실행할 것. 빠진 글자는 기기 기본 글꼴로 보인다(깨지지는 않음).
- 한국어는 자주 쓰는 한글 2,350자(KS X 1001)를 모두 남긴다
"""
import html
import re
import sys
from pathlib import Path

from fontTools import subset

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
CACHE = ROOT / "content/.cache/fonts"

# 영문(퍼즐 이름이 영어로 보임)·숫자·자주 쓰는 기호
BASE = "".join(chr(c) for c in range(0x20, 0x7F)) + "".join(chr(c) for c in range(0xA0, 0x100)) + \
    "×–—‘’“”…•·✕✏、。・「」『』（）！？：；，～〜％＋－／【】《》〈〉"

def ksx1001_hangul() -> str:
    """KS X 1001 완성형 한글 2,350자"""
    out = []
    for hi in range(0xB0, 0xC9):
        for lo in range(0xA1, 0xFF):
            try:
                out.append(bytes([hi, lo]).decode("euc-kr"))
            except UnicodeDecodeError:
                pass
    return "".join(out)


TARGETS = [
    # (결과 파일 이름, 원본 글꼴, strings 폴더들, 퍼즐 이름 언어 키, 추가 글자: 날짜·요일 표기 등 코드에서 만드는 글자)
    ("hand", "gaegu-Gaegu-Bold.ttf", ["values", "values-ko"], ["ko", "en"], "월화수목금토일요오전후시분초" + ksx1001_hangul()),
    ("hand_ja", "kleeone-KleeOne-SemiBold.ttf", ["values-ja"], ["ja", "en"], "年月日曜火水木金土午前後時分秒〇一二三四五六七八九十"),
    ("hand_zh_hant", "iansui-Iansui-Regular.ttf", ["values-b+zh+Hant"], ["zhHant", "en"], "年月日星期一二三四五六七八九十〇週上下午時分秒"),
]


def content_names(keys) -> str:
    """퍼즐·팩·테마 이름 (content/packs 의 Localized 필드)"""
    import json
    out = []

    def walk(node):
        if isinstance(node, dict):
            if "ko" in node and "en" in node:
                out.extend(str(node.get(k) or "") for k in keys)
            for v in node.values():
                walk(v)
        elif isinstance(node, list):
            for v in node:
                walk(v)

    for f in sorted((ROOT / "content/packs").glob("*.json")):
        walk(json.loads(f.read_text(encoding="utf-8")))
    return "".join(out)


def strings_text(folder: str) -> str:
    xml = (RES / f"{folder}/strings.xml").read_text(encoding="utf-8")
    texts = re.findall(r">([^<>]*)<", xml)
    return html.unescape("".join(texts)).replace("\\n", "").replace("\\'", "'")


def main() -> int:
    for folder, font, string_dirs, name_keys, extra in TARGETS:
        src = CACHE / font
        if not src.exists():
            print(f"원본 글꼴 없음: {src} (먼저 scripts/fetch_fonts.sh)", file=sys.stderr)
            return 1
        text = BASE + extra + "".join(strings_text(d) for d in string_dirs) + content_names(name_keys)
        chars = sorted(set(text) - {"\n", "\r", "\t"})
        out = RES / f"font/{folder}.ttf"
        out.parent.mkdir(parents=True, exist_ok=True)
        opts = subset.Options()
        opts.layout_features = ["*"]
        opts.name_IDs = ["*"]
        opts.name_languages = ["*"]
        opts.notdef_outline = True
        opts.hinting = False
        opts.desubroutinize = True
        f = subset.load_font(str(src), opts)
        s = subset.Subsetter(opts)
        s.populate(text="".join(chars))
        s.subset(f)
        subset.save_font(f, str(out), opts)
        print(f"{out.relative_to(ROOT)}: {len(chars)} chars, {out.stat().st_size // 1024} KB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
