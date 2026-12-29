#!/usr/bin/env bash
# 손글씨 글꼴 원본 받기: Gaegu(한국어·영어), Klee One(일본어), Iansui(중국어 번체). google/fonts 고정 커밋, SIL OFL 1.1.
# 원본은 9MB 안팎이라 앱에 그대로 넣지 않고 scripts/subset_fonts.py 로 앱 문자열에 쓰는 글자만 추린다.
#   scripts/fetch_fonts.sh && python3 scripts/subset_fonts.py  (pip install fonttools)
set -euo pipefail
cd "$(dirname "$0")/.."
SHA=47d54ca1ebb14fd864695f1d39dc734f39017c33
OUT=content/.cache/fonts
mkdir -p "$OUT"
for p in ofl/gaegu/Gaegu-Bold.ttf ofl/gaegu/OFL.txt ofl/kleeone/KleeOne-SemiBold.ttf ofl/kleeone/OFL.txt ofl/iansui/Iansui-Regular.ttf ofl/iansui/OFL.txt; do
  dest="$OUT/$(basename "$(dirname "$p")")-$(basename "$p")"
  [ -s "$dest" ] || curl -fsSL "https://raw.githubusercontent.com/google/fonts/$SHA/$p" -o "$dest"
  echo "$dest"
done
