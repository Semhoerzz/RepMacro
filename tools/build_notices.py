#!/usr/bin/env python3
"""Groups identical licenses in LiteRT-LM's THIRD_PARTY_NOTICE.txt (from its .aar), so that each text is there once.

build_notices.py THIRD_PARTY_NOTICE.txt app/src/main/assets/licenses/litertlm-notices.txt
"""
import re
import sys

text = open(sys.argv[1], encoding="utf-8", errors="replace").read()
# Each part starts with its name and a colon on a line of its own, between empty lines.
parts = re.split(r"(?:\A|\n)\n+([^\s:][^\n:]{0,80}):\n\n\n", text)
groups, order = {}, []
for name, body in zip(parts[1::2], parts[2::2]):
    key = re.sub(r"\s+", " ", body).strip()
    if key not in groups:
        groups[key] = ([], body.strip("\n"))
        order.append(key)
    if name not in groups[key][0]:
        groups[key][0].append(name)
assert not parts[0].strip(), "Text before the first name would get lost"
with open(sys.argv[2], "w", encoding="utf-8") as f:
    f.write("LiteRT-LM contains these parts by others. Parts with the same license are listed together.\n\n")
    for key in order:
        names, body = groups[key]
        f.write("\n" + ", ".join(names) + ":\n\n" + "\n".join(l.rstrip() for l in body.split("\n")) + "\n")
print(len(parts) // 2, "parts,", len(order), "texts")
