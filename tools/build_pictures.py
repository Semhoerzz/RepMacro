"""Fetches one free picture for every line of food_pictures.txt: from Open Images (food_photos.tsv) or else from Wikimedia. Then builds the picture assets.
Usage: python3 build_pictures.py <work folder> <assets folder> <food tsv>...      (needs Pillow)
Writes assets/food/<picture>.webp, assets/food_pictures.tsv (picture, author, license), licenses/food-pictures.txt and the picture's name as the last column of the food lists.
Everything fetched stays in the work folder, so running it again only gets what is missing.
"""
import html, io, json, os, re, sys, time, urllib.error, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor
from PIL import Image, ImageOps
from food_rules import HERE, RULES, picture
work, assets, foods = sys.argv[1], sys.argv[2], sys.argv[3:]
AGENT = {"User-Agent": "GenericFoodPictureScript/1.0 (offline data build; python-urllib)"}
FREE = re.compile(r"^(cc0|public domain|pd|cc by(-sa)? [\d.]+|attribution|copyrighted free use|no restrictions)", re.I)
SIZE = 200

def get(url):
    for wait in range(1, 60):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=40) as r: return r.read()
        except urllib.error.HTTPError as e:
            if e.code not in (429, 500, 502, 503): raise
            time.sleep(min(int(e.headers.get("Retry-After") or wait), 90) + 1)
        except OSError: time.sleep(wait)
    raise SystemExit("Gave up on " + url[:120])

def api(site, **q):
    time.sleep(1)
    return json.loads(get(f"https://{site}/w/api.php?" + urllib.parse.urlencode(dict(q, action="query", format="json", formatversion=2))))["query"]

def cached(name, make):
    path = os.path.join(work, name)
    have = json.load(open(path)) if os.path.exists(path) else {}
    make(have)
    json.dump(have, open(path, "w"), ensure_ascii=False, indent=1)
    return have

def parts(l, n): return [l[i:i + n] for i in range(0, len(l), n)]
os.makedirs(os.path.join(work, "img"), exist_ok=True); [os.makedirs(os.path.join(assets, d), exist_ok=True) for d in ("food", "licenses")]
want = {r.slug: r.article for r in RULES if r.article not in ("-", "=", "photo")}

def find_files(have):
    need = sorted({a for a in want.values() if not a.startswith("File:") and a not in have})
    for group in parts(need, 40):
        q = api("en.wikipedia.org", titles="|".join(group), redirects=1, prop="pageimages", piprop="name", pilicense="free", pilimit=50)
        moved = {x["from"]: x["to"] for x in q.get("normalized", []) + q.get("redirects", [])}
        page = {p["title"]: p.get("pageimage") for p in q["pages"]}
        for a in group:
            t = a
            while t in moved: t = moved[t]
            have[a] = page.get(t) and "File:" + page[t].replace("_", " ")
        print("articles", len(have), flush=True); json.dump(have, open(os.path.join(work, "files.json"), "w"))
files = cached("files.json", find_files)
file_of = {s: a if a.startswith("File:") else files.get(a) for s, a in want.items()}

def find_info(have):
    need = sorted({f for f in file_of.values() if f and f not in have})
    for group in parts(need, 50):
        q = api("commons.wikimedia.org", titles="|".join(group), prop="imageinfo", iiprop="url|extmetadata", iiurlwidth=330, iiextmetadatafilter="Artist|LicenseShortName|Credit|Attribution")
        moved = {x["from"]: x["to"] for x in q.get("normalized", [])}
        page = {p["title"]: p for p in q["pages"]}
        for f in group:
            i = (page.get(moved.get(f, f), {}).get("imageinfo") or [None])[0]
            have[f] = i and {"thumb": i["thumburl"].split("?")[0].replace("thumb.wikimedia.org", "upload.wikimedia.org"), "page": i["descriptionurl"], **{k: v["value"] for k, v in i["extmetadata"].items()}}
        print("files", len(have), flush=True); json.dump(have, open(os.path.join(work, "info.json"), "w"))
info = cached("info.json", find_info)

def text(s): return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]*>", " ", re.sub(r"<(style|script).*?</\1>", "", s or "", flags=re.S)))).strip()
kept, problems = {}, []

def save(slug, im, part=None):
    im = ImageOps.exif_transpose(im)
    if im.mode in ("RGBA", "LA", "P"):
        im = im.convert("RGBA"); white = Image.new("RGBA", im.size, "white"); white.alpha_composite(im); im = white
    if part:  # a square around the food, with a little room
        w, h = im.size; x0, y0, x1, y1 = part[0] * w, part[1] * h, part[2] * w, part[3] * h
        side = min(max(x1 - x0, y1 - y0) * 1.08, w, h)
        x, y = (min(max((lo + hi - side) / 2, 0), full - side) for lo, hi, full in ((x0, x1, w), (y0, y1, h)))
        im = im.crop((int(x), int(y), int(x + side), int(y + side)))
    ImageOps.fit(im.convert("RGB"), (SIZE, SIZE), Image.LANCZOS).save(os.path.join(assets, "food", slug + ".webp"), quality=70, method=6)

def fetched(name, url, wait=0):
    path = os.path.join(work, "img", name)
    if not os.path.exists(path):
        time.sleep(wait); data = get(url); Image.open(io.BytesIO(data)).load(); open(path, "wb").write(data)
    return Image.open(path)

photos = [l.rstrip("\n").split("\t") for l in open(os.path.join(HERE, "food_photos.tsv"), encoding="utf-8") if l[0] != "#"]
def photo(p):
    slug, name, part, author, page = p
    save(slug, fetched("open-" + name.replace("/", "-") + ".jpg", f"https://open-images-dataset.s3.amazonaws.com/{name}.jpg"), [float(x) for x in part.split(",")] if part else None)
    kept[slug] = (author, "CC BY 2.0", page)
with ThreadPoolExecutor(12) as pool: list(pool.map(photo, photos))

for slug, f in file_of.items():
    i = info.get(f) if f else None
    if not i: problems.append(f"{slug}: no picture ({want[slug]}, {f})"); continue
    if not FREE.match(text(i.get("LicenseShortName"))): problems.append(f"{slug}: license {text(i.get('LicenseShortName'))}"); continue
    save(slug, fetched(re.sub(r"[^\w.-]", "_", f[5:]), i["thumb"], 1))
    author = re.sub(r"^(photo(graph)?( taken)? by|by|user:) ", "", text(i.get("Attribution")) or text(i.get("Artist")) or "Unknown author", flags=re.I)[:120]
    kept[slug] = (author.replace("\t", " "), text(i["LicenseShortName"]), i["page"])
    print(slug, flush=True)
used, n = set(), 0
for path in foods:
    lines = []
    for l in open(path, encoding="utf-8"):
        c = l.rstrip("\n").split("\t")[:12]; p = picture(c[1])
        if p in kept: used.add(p); n += 1
        lines.append("\t".join(c + [p if p in kept else ""]))
    open(path, "w", encoding="utf-8").write("\n".join(lines) + "\n")
for f in os.listdir(os.path.join(assets, "food")):
    if f[:-5] not in used: os.remove(os.path.join(assets, "food", f))
open(os.path.join(assets, "food_pictures.tsv"), "w", encoding="utf-8").write("".join("\t".join([s, *kept[s][:2]]) + "\n" for s in sorted(used)))
open(os.path.join(assets, "licenses", "food-pictures.txt"), "w", encoding="utf-8").write(
    "Pictures of everyday foods, from Flickr (through Open Images) and Wikimedia Commons. Each was cropped to a square and made smaller. The link shows the original and its license.\n\n"
    + "\n\n".join(f"{s.replace('-', ' ').capitalize()}: {kept[s][0]}, {kept[s][1]}\n{kept[s][2]}" for s in sorted(used)) + "\n")
print(len(used), "pictures for", n, "foods"); print("\n".join(problems)); print("not used:", sorted(set(kept) - used))
