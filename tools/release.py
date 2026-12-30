#!/usr/bin/env python3
"""Puts a signed APK and its latest.json in a checkout of the downloads branch.

    release.py APK DOWNLOADS_FOLDER "What's new" ["Something else new" ...]
"""
import glob, hashlib, json, os, re, shutil, subprocess, sys

if len(sys.argv) < 4: sys.exit(__doc__)
apk, out, notes = sys.argv[1], sys.argv[2], sys.argv[3:]
# Updates only install over the app when signed with this key.
CERT = "17ff22f692ad872ac358fabcfccb257fccdc89d55cd85b3b1a8f1330c35e86af"
sdk = os.environ.get("ANDROID_HOME") or sys.exit("Set ANDROID_HOME to the Android SDK.")
tools = max(glob.glob(sdk + "/build-tools/*"), key=lambda p: [int(n) for n in re.findall(r"\d+", os.path.basename(p))])
def run(*c): return subprocess.run(c, check=True, capture_output=True, text=True).stdout

if CERT not in run(tools + "/apksigner", "verify", "--print-certs", apk): sys.exit("Not signed with RepMacro's key.")
info = run(tools + "/aapt2", "dump", "badging", apk).splitlines()[0]
name, code, version = (re.search(rf"{k}='([^']*)'", info)[1] for k in (" name", "versionCode", "versionName"))
if name != "com.macrolog.app": sys.exit("Not RepMacro.")
latest = os.path.join(out, "latest.json")
if os.path.exists(latest) and json.load(open(latest))["versionCode"] >= int(code): sys.exit("Raise versionCode first.")

# A small addition can keep its version number. Its file then needs a name of its own, or an old copy of the other could be served.
same = os.path.exists(latest) and json.load(open(latest))["version"] == version
file = f"RepMacro-{version}-{code}.apk" if same else f"RepMacro-{version}.apk"
shutil.copyfile(apk, os.path.join(out, file))
data = open(apk, "rb").read()
with open(latest, "w") as f:
    json.dump({"versionCode": int(code), "version": version, "apk": file, "size": len(data), "sha256": hashlib.sha256(data).hexdigest(), "notes": notes}, f, indent=2, ensure_ascii=False)
    f.write("\n")
print(f"{file} and latest.json are in {out}")
