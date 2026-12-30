"""Build app/src/main/res/raw/foods.tsv from the Taiwan FDA food composition CSV zip.

Usage: python3 -I tools/build_foods.py <downloaded.zip> <output.tsv>
Source: https://data.fda.gov.tw/data/opendata/export/20/csv
"""

import csv
import io
import re
import sys
import zipfile

ITEMS = {"熱量": "kcal", "粗蛋白": "protein", "粗脂肪": "fat", "總碳水化合物": "carbs"}


STATES = {"生": "raw", "熟": "cooked"}
MAX_UNIT_GRAMS = 500
MISLEADING_ALIASES = {"豆薯": {"地瓜"}}
EXTRA_ALIASES = {"豆漿(無糖)": ["無糖豆漿"]}


def number(text):
    text = text.strip()
    return f"{float(text):.4g}" if text else ""


def aliases(text, name):
    parts = [part.strip() for part in re.split(r"[,，、;；|]", text)]
    parts += [word.replace("土司", "吐司") for word in (name, *parts) if "土司" in word]
    parts += EXTRA_ALIASES.get(name, [])
    skipped = MISLEADING_ALIASES.get(name, set()) | {"", name}
    return [part for part in dict.fromkeys(parts) if part not in skipped]


def main(source, target):
    foods = {}
    with zipfile.ZipFile(source) as archive:
        with archive.open(archive.namelist()[0]) as raw:
            for row in csv.DictReader(io.TextIOWrapper(raw, "utf-8-sig")):
                key = ITEMS.get(row["分析項"].strip())
                if key is None:
                    continue
                food = foods.setdefault(row["整合編號"], {"row": row})
                food[key] = number(row["每100克含量"])
    lines = []
    names = {" ".join(food["row"]["樣品名稱"].split()) for food in foods.values()}
    for code in sorted(foods):
        food = foods[code]
        row = food["row"]
        name = " ".join(row["樣品名稱"].split())
        plain = name.replace("平均值", "")
        if plain and plain not in names:
            name = plain
        state = re.match(r"樣品狀態:(.)[;,，；(]", row["內容物描述"])
        grams = round(float(row["每單位重"].replace("克", "").strip() or 0))
        columns = [name, "|".join(aliases(row["俗名"], name))]
        columns += [food.get(key, "") for key in ("kcal", "protein", "fat", "carbs")]
        columns.append(str(grams) if 0 < grams <= MAX_UNIT_GRAMS else "")
        columns.append(STATES.get(state[1], "") if state else "")
        lines.append("\t".join(columns))
    with open(target, "w", encoding="utf-8", newline="\n") as out:
        out.write("\n".join(lines) + "\n")


main(*sys.argv[1:3])
