"""Builds app/src/main/assets/usda.tsv from the USDA SR28 ASCII release.
Usage: python3 build_usda.py <dir with FOOD_DES.txt etc> <output.tsv>
Columns: id, name, kcal, protein, carbs, fat, fiber, sugar, satfat, sodium(mg) per 100 g, portions (label|grams;...), 1 if a staple
"""
import sys, os
src, out = sys.argv[1:3]
NUT = {"208": 0, "203": 1, "205": 2, "204": 3, "291": 4, "269": 5, "606": 6, "307": 7}

# Plain staples that should come first when several foods match. The rest rank on wording alone.
COMMON = set("""
01001 01009 01015 01017 01019 01026 01033 01077 01079 01082 01085 01116 01123 01124 01129 01132 01256
04047 04053 04582 04025 05062 05064 05747 05098 05711 07029 08120 08121
09003 09037 09040 09050 09070 09132 09148 09150 09176 09181 09200 09236 09252 09266 09279 09302 09316 09326 09206
10061 10861 10862 11011 11053 11090 11091 11109 11124 11135 11143 11205 11215 11233 11251 11252 11260 11282 11304
11333 11457 11477 11529 11168 11365 11674 11657 11507 11508 11212 11935
12006 12061 12087 12142 12151 12155 12220 13455 14003 14066 14091 14209 14278 14355
15016 15121 15127 15236 15237 15271 16015 16018 16028 16043 16006 16057 16070 16087 16098 16126 16158 16222
18001 18029 18041 18060 18069 18075 18239 18293 18363 18364 20029 20035 20037 20044 20045 20110 20120 23473 23562
""".split())

def rows(name):
    with open(os.path.join(src, name), encoding="latin-1") as f:
        for line in f:
            yield [c.strip().strip("~") for c in line.rstrip("\r\n").split("^")]

def num(v):
    return f"{float(v):.2f}".rstrip("0").rstrip(".")

nut, port = {}, {}
for r in rows("NUT_DATA.txt"):
    if r[1] in NUT:
        nut.setdefault(r[0], [""] * 8)[NUT[r[1]]] = num(r[2])
for r in rows("WEIGHT.txt"):
    amount, desc, grams = num(r[2]), r[3], float(r[4])
    if grams > 0 and desc:
        label = f"{amount} {desc}".replace("|", "/").replace(";", ",").replace("\t", " ")
        port.setdefault(r[0], []).append(f"{label}|{num(grams)}")
n = 0
seen = set()
with open(out, "w", encoding="utf-8") as f:
    for r in rows("FOOD_DES.txt"):
        v = nut.get(r[0])
        if not v or "" in v[:4]:
            continue
        f.write("\t".join([r[0], r[2].replace("\t", " "), *v, ";".join(port.get(r[0], [])), "1" if r[0] in COMMON else ""]) + "\n")
        n += 1
        seen.add(r[0])
assert COMMON <= seen, COMMON - seen
print(n, "foods")
