"""Builds app/src/main/assets/exercises.tsv from free-exercise-db (public domain), more_exercises.txt, cardio.txt and exercise_names.txt.
Usage: python3 build_exercises.py exercises.json out.tsv
Columns: id, name, equipment, primary muscles, secondary muscles (comma separated), 1 if common, other names to search for,
and for cardio the MET and which pace it follows
Ids are stored with people's workouts, so never change the name of an exercise that is already in a released version.
"""
import json, os, re, sys
src, out = sys.argv[1:3]
KEEP = {"strength", "powerlifting", "olympic weightlifting", "strongman", "plyometrics"}
MUSCLE = {"abdominals": "ABS", "abductors": "GLUTES", "adductors": "ADDUCTORS", "biceps": "BICEPS", "calves": "CALVES", "chest": "CHEST",
          "forearms": "FOREARMS", "glutes": "GLUTES", "hamstrings": "HAMSTRINGS", "lats": "LATS", "lower back": "LOWER_BACK",
          "middle back": "UPPER_BACK", "quadriceps": "QUADS", "traps": "TRAPS", "triceps": "TRICEPS"}
EQUIP = {"body only": "Bodyweight", "e-z curl bar": "EZ bar", "kettlebells": "Kettlebell", "bands": "Band", "other": "", "foam roll": "Foam roller", None: ""}
COMMON = """Barbell Bench Press - Medium Grip|Dumbbell Bench Press|Barbell Incline Bench Press - Medium Grip|Incline Dumbbell Press|Pushups|Dumbbell Flyes|Cable Crossover|Butterfly|Dips - Chest Version|Machine Bench Press
Barbell Squat|Barbell Full Squat|Front Barbell Squat|Leg Press|Leg Extensions|Hack Squat|Goblet Squat|Dumbbell Lunges|Barbell Lunge|Split Squat with Dumbbells|Lying Leg Curls|Seated Leg Curl|Romanian Deadlift|Barbell Deadlift|Sumo Deadlift|Barbell Hip Thrust|Barbell Glute Bridge|Standing Calf Raises|Seated Calf Raise
Pullups|Chin-Up|Wide-Grip Lat Pulldown|Close-Grip Front Lat Pulldown|Bent Over Barbell Row|One-Arm Dumbbell Row|Seated Cable Rows|T-Bar Row with Handle|Straight-Arm Pulldown|Face Pull|Barbell Shrug|Dumbbell Shrug|Hyperextensions (Back Extensions)
Standing Military Press|Dumbbell Shoulder Press|Machine Shoulder (Military) Press|Arnold Dumbbell Press|Side Lateral Raise|Cable Seated Lateral Raise|Front Dumbbell Raise|Reverse Flyes|Reverse Machine Flyes|Upright Barbell Row
Barbell Curl|Dumbbell Bicep Curl|Hammer Curls|Preacher Curl|Incline Dumbbell Curl|Concentration Curls|EZ-Bar Curl|Triceps Pushdown|Triceps Pushdown - Rope Attachment|EZ-Bar Skullcrusher|Cable Rope Overhead Triceps Extension|Dips - Triceps Version|Close-Grip Barbell Bench Press|Palms-Up Barbell Wrist Curl Over A Bench
Plank|Crunches|Hanging Leg Raise|Cable Crunch|Russian Twist|Ab Roller|Sit-Up|Air Bike"""
COMMON = {n.strip() for n in re.split(r"[|\n]", COMMON)}
OBLIQUE = re.compile(r"oblique|twist|side (bend|bridge|crunch|jackknife)|wood ?chop|windmill|cross-body crunch|suitcase", re.I)
REAR = re.compile(r"\brear\b|reverse|back fly|pull apart|face pull|external rotation|row to neck", re.I)
SIDE = re.compile(r"lateral|side|upright|iron cross|crucifix|scaption|power partials|deltoid raise|shoulder raise|circus", re.I)

def delt(name):
    """The source only says "shoulders". The movement in the name tells which head does the work."""
    if REAR.search(name): return "REAR_DELTS"
    if SIDE.search(name) and not re.search(r"press|jerk|front", name, re.I): return "SIDE_DELTS"
    return "FRONT_DELTS"

def muscles(x, key):
    r = []
    for m in x[key]:
        if m == "shoulders":
            if key == "primaryMuscles": r.append(delt(x["name"]))
            else: r.append("REAR_DELTS" if x["primaryMuscles"][0] in ("lats", "middle back", "biceps") else "SIDE_DELTS" if x["primaryMuscles"][0] == "traps" else "FRONT_DELTS")
        elif m in MUSCLE: r.append(MUSCLE[m])
    if key == "primaryMuscles" and r == ["ABS"] and OBLIQUE.search(x["name"]): r = ["OBLIQUES"]
    return list(dict.fromkeys(r))

# The sources only say "triceps", "forearms" and "calves". How the exercise is done tells which part does the work.
ARM_AT_SIDE = re.compile(r"kickback|pushdown|bent-over|cable one arm|cross-cable|jm press|tate press", re.I)
ARM_RAISED = re.compile(r"overhead|extension|skull ?crusher|lying .*triceps press|seated triceps press|body tricep press|pjr|pushover", re.I)
KNEES_STRAIGHT = re.compile(r"leg curl|hamstring curl|ham.raise|butt kick|deadlift|reverse hyper", re.I)
KNEES_BENT = re.compile(r"squat|leg press|lunge|step ups|glute bridge|hip thrust|hip lift", re.I)
JUMP = re.compile(r"jump|jerk|sprint", re.I)

def parts(name, main, helpers):
    """Replaces those three by their parts, for the main muscles and the helpers."""
    p, s = [], []
    for m in main:
        if m == "TRICEPS":
            # The long head also crosses the shoulder: raising the arm stretches it, and pressing hardly loads it.
            if re.search(r"bench to skull", name, re.I): p += ["TRICEPS_LATERAL", "TRICEPS_LONG"]
            elif ARM_AT_SIDE.search(name): p.append("TRICEPS_LATERAL"); s.append("TRICEPS_LONG")
            elif ARM_RAISED.search(name): p.append("TRICEPS_LONG"); s.append("TRICEPS_LATERAL")
            else: p.append("TRICEPS_LATERAL")
        elif m == "FOREARMS":
            # The inner side bends the wrist and grips, the outer side bends it back and lifts with the palm down.
            if re.search(r"wrist roller|wrist rotations", name, re.I): p += ["FOREARMS_INNER", "FOREARMS_OUTER"]
            elif re.search(r"palms-down|reverse|wrist extension|supination|hammer|forearm finisher", name, re.I): p.append("FOREARMS_OUTER")
            else: p.append("FOREARMS_INNER")
        elif m == "CALVES":
            # The upper calf also crosses the knee, so it can't do much while the knee is bent.
            if re.search(r"seated", name, re.I): p.append("CALVES_LOWER")
            else: p.append("CALVES_UPPER"); s.append("CALVES_LOWER")
        else: p.append(m)
    for m in helpers:
        if m == "TRICEPS": s.append("TRICEPS_LONG" if re.search(r"pullover|back flyes", name, re.I) else "TRICEPS_LATERAL")
        elif m == "FOREARMS":
            if re.search(r"zottman", name, re.I): s += ["FOREARMS_INNER", "FOREARMS_OUTER"]
            else: s.append("FOREARMS_OUTER" if "BICEPS" in main and re.search(r"reverse|hammer", name, re.I) else "FOREARMS_INNER")
        elif m == "CALVES":
            if KNEES_STRAIGHT.search(name): s.append("CALVES_UPPER")
            elif KNEES_BENT.search(name) and not JUMP.search(name): s.append("CALVES_LOWER")
            else: s += ["CALVES_UPPER", "CALVES_LOWER"]
        else: s.append(m)
    # Some hammer curls in the source leave out the forearm.
    if "BICEPS" in main and re.search(r"hammer", name, re.I): s.append("FOREARMS_OUTER")
    p = list(dict.fromkeys(p))
    return p, [m for m in dict.fromkeys(s) if m not in p]

HERE = os.path.dirname(os.path.abspath(__file__))
SHORT = dict(CH="CHEST", LA="LATS", UB="UPPER_BACK", TR="TRAPS", LB="LOWER_BACK", FD="FRONT_DELTS", SD="SIDE_DELTS", RD="REAR_DELTS", BI="BICEPS", TI="TRICEPS",
             FA="FOREARMS", QU="QUADS", HA="HAMSTRINGS", GL="GLUTES", CA="CALVES", AD="ADDUCTORS", AB="ABS", OB="OBLIQUES")
def lines(name):
    for l in open(os.path.join(HERE, name), encoding="utf-8"):
        if l.strip() and l[0] != "#": yield [c.strip() for c in l.split("|")]
OTHER_NAMES = {n: o for n, o in lines("exercise_names.txt")}

rows, seen = [], set()
for x in json.load(open(src, encoding="utf-8")):
    if x["category"] not in KEEP: continue
    p = muscles(x, "primaryMuscles")
    if not p: continue
    s = [m for m in muscles(x, "secondaryMuscles") if m not in p]
    p, s = parts(x["name"], p, s)
    if x["name"] in COMMON: seen.add(x["name"])
    e = x["equipment"]
    rows.append("\t".join([x["id"], x["name"].replace("\t", " "), EQUIP.get(e, (e or "").capitalize()), ",".join(p), ",".join(s), "1" if x["name"] in COMMON else "", OTHER_NAMES.pop(x["name"], "")]))
print("not in source:", COMMON - seen, OTHER_NAMES)
for c in lines("more_exercises.txt"):
    name, equipment, main, helpers, common, other = (c + [""] * 6)[:6]
    code = lambda v: [SHORT[m.strip()] for m in v.split(",") if m.strip()]
    assert main and not set(code(main)) & set(code(helpers)), name
    p, s = parts(name, code(main), code(helpers))
    rows.append("\t".join(["rm-" + re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-"), name, equipment, ",".join(p), ",".join(s), "1" if common else "", other]))
for c in lines("cardio.txt"):
    name, equipment, met, code, pace, common, other = (c + [""] * 7)[:7]
    assert 1 < float(met) < 25 and re.fullmatch(r"\d{5}", code) and pace in ("", "WALK", "RUN", "RIDE"), name
    rows.append("\t".join(["rm-" + re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-"), name, equipment, "", "", "1" if common else "", other, met, pace]))
for i in (0, 1): assert len({r.split("\t")[i].lower() for r in rows}) == len(rows)
open(out, "w", encoding="utf-8").write("\n".join(rows) + "\n")
print(len(rows), "exercises")
