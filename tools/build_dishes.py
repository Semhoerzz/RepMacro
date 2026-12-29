"""Builds app/src/main/assets/dishes.tsv from the USDA "Survey foods (FNDDS)" CSV release: meals, drinks and foods as people eat them.
Usage: python3 build_dishes.py <dir with food.csv etc> <usda.tsv> <output.tsv>
Same columns as usda.tsv.
"""
import csv, os, re, sys
src, basics, out = sys.argv[1:4]
NUT = {"208": 0, "203": 1, "205": 2, "204": 3, "291": 4, "269": 5, "606": 6, "307": 7}
SKIP = re.compile(r"baby|formula|human milk|not included in a food category", re.I)
STAPLE = """Pizza, cheese, from restaurant or fast food, medium crust|Hamburger, NFS|Cheeseburger, NFS|Lasagna with meat|Burrito, NFS|Taco, NFS|Sushi, NFS|Rice, fried, NFS|Coffee, brewed|Ice cream, NFS""".split("|")

def rows(name):
    with open(os.path.join(src, name), encoding="utf-8", newline="") as f: yield from csv.DictReader(f)

def num(v): return f"{float(v):.2f}".rstrip("0").rstrip(".")

def plain(s):
    """Survey shorthand such as "NFS" (not further specified) means nothing to people."""
    s = re.sub(r",? ?\(?\bNFS\b\)?", "", s)
    s = re.sub(r"[,;] (?:NS as to [^,;]*)", "", s)
    s = re.sub(r"^NS as to [^,;]*[,;] ", "", s)
    s = re.sub(r"\bBaby Toddler\b", "Baby", s)
    return re.sub(r"\s+", " ", s).strip(" ,;")

def key(name):
    """The same for "Bananas, raw" and "Banana, raw"."""
    return tuple(sorted(re.sub(r"(?<=[^s])e?s$", "", w) for w in re.findall(r"[a-z0-9%]+", name.lower())))

cats = {r["wweia_food_category"]: r["wweia_food_category_description"] for r in rows("wweia_food_category.csv")}
food = {r["fdc_id"]: r for r in rows("survey_fndds_food.csv") if not SKIP.search(cats.get(r["wweia_category_number"], ""))}
nutrient = {}
for r in rows("nutrient.csv"):
    if r["nutrient_nbr"].split(".")[0] in NUT and r["unit_name"] != "kJ": nutrient[r["id"]] = nutrient[r["nutrient_nbr"]] = NUT[r["nutrient_nbr"].split(".")[0]]
nut, port = {}, {}
for r in rows("food_nutrient.csv"):
    if r["fdc_id"] in food and r["nutrient_id"] in nutrient: nut.setdefault(r["fdc_id"], [""] * 8)[nutrient[r["nutrient_id"]]] = num(r["amount"])
for r in rows("food_portion.csv"):
    d, g = r["portion_description"], float(r["gram_weight"])
    if r["fdc_id"] in food and g > 0 and d and "not specified" not in d.lower():
        d = re.sub(r"\s+", " ", d.replace("|", "/").replace(";", ","))
        port.setdefault(r["fdc_id"], []).append(f"{d}|{num(g)}")
seen = {key(l.split("\t")[1]) for l in open(basics, encoding="utf-8")}
lines = []
for r in rows("food.csv"):
    i = r["fdc_id"]
    name = plain(r["description"])
    if i not in food or "" in nut.get(i, [""])[:4] or key(name) in seen: continue
    seen.add(key(name))
    lines.append("\t".join([food[i]["food_code"], name, *nut[i], ";".join(dict.fromkeys(port.get(i, []))), "1" if r["description"] in STAPLE else ""]))
open(out, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print(len(lines), "dishes,", sum(l.endswith("\t1") for l in lines), "of", len(STAPLE), "staples")
