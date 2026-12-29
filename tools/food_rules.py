"""Reads food_pictures.txt: which picture belongs to which food."""
import os, re
HERE = os.path.dirname(os.path.abspath(__file__))
class Rule:
    def __init__(self, line):
        self.slug, self.article, p = (x.strip() for x in line.split(" | ", 2))
        start, *anywhere = p.split("~")
        parts = [rf"^(?:{x})" for x in [start.rstrip("|")] if x] + [x.rstrip("|") for x in anywhere]
        self.re = re.compile("|".join(parts))
    def fits(self, name): return bool(self.re.search(name))
RULES = [Rule(l.rstrip("\n")) for l in open(os.path.join(HERE, "food_pictures.txt"), encoding="utf-8") if l.strip() and l[0] != "#"]
def picture(name):
    name = re.sub(r",? (for use (on|with|in) .*|packed in .*)$", "", name.lower())
    return next((r.slug for r in RULES if r.fits(name)), "-")
