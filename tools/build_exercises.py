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

# The sources only name whole muscles. How the exercise is done tells which head or part does the work. What this follows:
# chest: bench angles, Rodriguez-Ridao 2020 (upper part most at 30 degrees, middle and lower part most when flat); triceps: Maeo 2022
# (arm overhead grows the long head most); quads: the rectus femoris also crosses the hip and hardly grows from squats, but does from
# leg extensions; calves: Kinoshita 2023 (seated only the soleus) and Nunes 2020 (toes out inner head, toes in outer head).
# Heads that always work together (lateral and medial triceps, both sides of the hamstrings) keep the same share.
ARM_AT_SIDE = re.compile(r"kickback|pushdown|bent-over|cable one arm|cross-cable|jm press|tate press", re.I)
ARM_RAISED = re.compile(r"overhead|extension|skull ?crusher|lying .*triceps press|seated triceps press|body tricep press|pjr|pushover", re.I)
KNEES_STRAIGHT = re.compile(r"leg curl|hamstring curl|ham.raise|butt kick|deadlift|reverse hyper", re.I)
KNEES_BENT = re.compile(r"squat|leg press|lunge|step ups|glute bridge|hip thrust|hip lift", re.I)
JUMP = re.compile(r"jump|jerk|sprint", re.I)
PUSH_UP = re.compile(r"push-?ups?\b", re.I)
HANDS_LOW = re.compile(r"decline push-?up|feet elevated|feet on an exercise ball", re.I)
DECLINE = re.compile(r"decline|\bdips?\b|high-to-low|iron cross|cable crossover", re.I)
INCLINE = re.compile(r"incline|low-to-high|low cable crossover|guillotine|neck press|landmine|shoulder|jammer|pike|overhead", re.I)
ARM_FORWARD = re.compile(r"preacher|spider|concentration|inner.biceps|wide-grip|high cable|high pulley|overhead|high bench|prone incline|against an incline|over incline", re.I)
ARM_BACK = re.compile(r"incline|drag|bayesian|close-grip", re.I)
ONE_LEG = re.compile(r"lunge|split squat|single.leg|one.leg|pistol|shrimp|step.?ups?\b|step-down|b-stance|skater", re.I)
ABDUCTION = re.compile(r"abduct|monster walk|side walk|clamshell|fire hydrant", re.I)
LEGS_UP = re.compile(r"reverse crunch|leg raise|knee raise|hip raise|pull-in|leg tucks|toes-to-bar|butt-ups|hanging pike|l-sit|bottoms up", re.I)
CURL_UP = re.compile(r"crunch|sit-?up|otis", re.I)
BOTH_ENDS = re.compile(r"jackknife|v-up|tuck crunch|gorilla", re.I)

def chest(name):
    """The part that works most, and the ones that help."""
    if HANDS_LOW.search(name): return ["CHEST_UPPER"], ["CHEST_MID"]
    if PUSH_UP.search(name) and re.search("incline", name, re.I): return ["CHEST_LOWER"], ["CHEST_MID"]
    if DECLINE.search(name) and not re.search("low cable cross", name, re.I): return ["CHEST_LOWER"], ["CHEST_MID"]
    if INCLINE.search(name): return ["CHEST_UPPER"], ["CHEST_MID"]
    if re.search("pullover", name, re.I): return ["CHEST_LOWER", "CHEST_MID"], []
    return ["CHEST_MID", "CHEST_LOWER"], ["CHEST_UPPER"]

def parts(name, main, helpers):
    """Replaces whole muscles by their parts, for the main muscles and the helpers."""
    p, s = [], []
    has = lambda r: re.search(r, name, re.I)
    for m in main:
        if m == "CHEST": a, b = chest(name); p += a; s += b
        elif m == "BICEPS":
            # The long head also crosses the shoulder: it is stretched with the elbow behind the body and slack with it in front.
            # With the palm sideways or down the brachialis takes over.
            forward = ARM_FORWARD.search(name)
            if has(r"reverse"): p.append("BRACHIALIS"); s += ["BICEPS_LONG", "BICEPS_SHORT", "FOREARMS_OUTER"]
            elif has(r"hammer"):
                p += ["BRACHIALIS", "BICEPS_SHORT" if forward else "BICEPS_LONG"]; s += ["BICEPS_LONG" if forward else "BICEPS_SHORT", "FOREARMS_OUTER"]
            else:
                if forward: p.append("BICEPS_SHORT"); s.append("BICEPS_LONG")
                elif ARM_BACK.search(name): p.append("BICEPS_LONG"); s.append("BICEPS_SHORT")
                else: p += ["BICEPS_LONG", "BICEPS_SHORT"]
                s.append("BRACHIALIS")
        elif m == "TRICEPS":
            # The long head also crosses the shoulder: raising the arm stretches it, and pressing hardly loads it.
            if has(r"bench to skull"): p += ["TRICEPS_LATERAL", "TRICEPS_MEDIAL", "TRICEPS_LONG"]
            elif ARM_AT_SIDE.search(name): p += ["TRICEPS_LATERAL", "TRICEPS_MEDIAL"]; s.append("TRICEPS_LONG")
            elif ARM_RAISED.search(name): p.append("TRICEPS_LONG"); s += ["TRICEPS_LATERAL", "TRICEPS_MEDIAL"]
            else: p += ["TRICEPS_LATERAL", "TRICEPS_MEDIAL"]
        elif m == "FOREARMS":
            # The inner side bends the wrist and grips, the outer side bends it back and lifts with the palm down.
            if has(r"wrist roller|wrist rotations"): p += ["FOREARMS_INNER", "FOREARMS_OUTER"]
            elif has(r"palms-down|reverse|wrist extension|supination|hammer|forearm finisher"): p.append("FOREARMS_OUTER")
            else: p.append("FOREARMS_INNER")
        elif m == "TRAPS":
            if has(r"kelso"): p.append("TRAPS_MID"); s += ["TRAPS_LOWER", "TRAPS_UPPER"]
            elif has(r"scapular"): p.append("TRAPS_LOWER"); s.append("TRAPS_MID")
            else: p.append("TRAPS_UPPER"); s.append("TRAPS_MID")
        elif m == "QUADS":
            if has(r"hip flexion"): p.append("QUADS_MIDDLE")
            elif has(r"leg extension|sissy|reverse nordic|mountain climber|fast skipping"): p += ["QUADS_MIDDLE", "QUADS_OUTER", "QUADS_INNER"]
            else: p += ["QUADS_OUTER", "QUADS_INNER"]; s.append("QUADS_MIDDLE")
        elif m == "HAMSTRINGS": p += ["HAMSTRINGS_OUTER", "HAMSTRINGS_INNER"]
        elif m == "GLUTES":
            # The medius lifts the leg sideways, and keeps the hips level on one leg.
            if ABDUCTION.search(name): p.append("GLUTES_MED"); s.append("GLUTES_MAX")
            else:
                p.append("GLUTES_MAX")
                if ONE_LEG.search(name) and not JUMP.search(name): s.append("GLUTES_MED")
        elif m == "CALVES":
            # The upper calf also crosses the knee, so it can't do much while the knee is bent.
            if has(r"seated"): p.append("CALVES_LOWER")
            elif has(r"toes out"): p.append("CALVES_INNER"); s += ["CALVES_OUTER", "CALVES_LOWER"]
            elif has(r"toes in"): p.append("CALVES_OUTER"); s += ["CALVES_INNER", "CALVES_LOWER"]
            else: p += ["CALVES_OUTER", "CALVES_INNER"]; s.append("CALVES_LOWER")
        elif m == "ABS":
            if BOTH_ENDS.search(name): p += ["ABS_UPPER", "ABS_LOWER"]
            elif LEGS_UP.search(name): p.append("ABS_LOWER"); s.append("ABS_UPPER")
            elif CURL_UP.search(name): p.append("ABS_UPPER"); s.append("ABS_LOWER")
            else: p += ["ABS_UPPER", "ABS_LOWER"]
        else: p.append(m)
    pulls = bool({"LATS", "UPPER_BACK"} & set(main)) or bool({"TRAPS", "REAR_DELTS"} & set(main) and has(r"row\b|rows\b"))
    for m in helpers:
        if m == "CHEST":
            if {"FRONT_DELTS", "SIDE_DELTS"} & set(main) or has(r"reverse triceps bench"): s.append("CHEST_UPPER")
            else: s += chest(name)[0]
        elif m == "BICEPS": s += ["BICEPS_LONG", "BICEPS_SHORT"] + (["BRACHIALIS"] if pulls or has(r"curl") else [])
        elif m == "TRICEPS": s += ["TRICEPS_LONG"] if has(r"pullover|back flyes") else ["TRICEPS_LATERAL", "TRICEPS_MEDIAL"]
        elif m == "FOREARMS":
            if has(r"zottman"): s += ["FOREARMS_INNER", "FOREARMS_OUTER"]
            else: s.append("FOREARMS_OUTER" if "BICEPS" in main and has(r"reverse|hammer") else "FOREARMS_INNER")
        elif m == "TRAPS":
            if has(r"y-raise|wall slide|muscle up"): s += ["TRAPS_LOWER", "TRAPS_MID"]
            elif has(r"scaption"): s += ["TRAPS_UPPER", "TRAPS_LOWER"]
            elif has(r"deadlift|rack pull|block pull|carry|walk|hold|stone|keg|tire"): s += ["TRAPS_UPPER", "TRAPS_MID"]
            elif {"UPPER_BACK", "LATS", "REAR_DELTS"} & set(main): s.append("TRAPS_MID")
            else: s.append("TRAPS_UPPER")
        elif m == "QUADS": s += ["QUADS_MIDDLE"] if has(r"l-sit") else ["QUADS_OUTER", "QUADS_INNER"]
        elif m == "HAMSTRINGS": s += ["HAMSTRINGS_OUTER", "HAMSTRINGS_INNER"]
        elif m == "GLUTES": s += ["GLUTES_MAX"] + (["GLUTES_MED"] if ONE_LEG.search(name) and not JUMP.search(name) else [])
        elif m == "CALVES":
            if KNEES_STRAIGHT.search(name): s += ["CALVES_OUTER", "CALVES_INNER"]
            elif KNEES_BENT.search(name) and not JUMP.search(name): s.append("CALVES_LOWER")
            else: s += ["CALVES_OUTER", "CALVES_INNER", "CALVES_LOWER"]
        elif m == "ABS": s += ["ABS_UPPER", "ABS_LOWER"]
        else: s.append(m)
    # Pulling the shoulder blades together is the middle of the trapezius, and pulling them down is the lower part. The sources call the first "middle back".
    if "UPPER_BACK" in main or ("REAR_DELTS" in main and not has(r"^external rotation")): s.append("TRAPS_MID")
    if "LATS" in main and has(r"pull-?ups?\b|chins?\b|chin-up|pulldown|muscle up") and not has(r"straight-arm"): s.append("TRAPS_LOWER")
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
