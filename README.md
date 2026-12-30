# RepMacro

Android app (8.0 and newer) for tracking calories, macros and strength training.

**Download:** the newest APK is in the [downloads branch](../../tree/downloads).

- **Packaged food:** text search and barcode scan through Open Food Facts, with product photos.
- **Everyday food:** 8,789 basic foods and 5,022 meals, drinks and snacks from the USDA built into the app, with household portions, usable offline.
- **My meals:** put a meal together from any foods, or keep one that was already logged, and log it in one tap or with other amounts just this once. A big pot can be split into servings (`data/SavedMeal.kt`, `ui/SavedMealScreen.kt`).
- **Food pictures:** most everyday foods come with a photo; product photos load when you see them and stay in the cache (`data/Pictures.kt`).
- **Amounts:** g, oz, lb, kg, ml, fl oz, cups, spoons, servings, whole packs and USDA portions. Decimals work with a dot or a comma.
- **Training sessions:** warm-up sets, sets, reps and weights (kg or lb) for 1,051 built-in strength exercises or your own, last time's numbers next to each set, a rest timer, history and repeat. Drag exercises by the bar at their side to change the order (`ui/Reorder.kt`).
- **Cardio:** 52 kinds, from walking to rowing, or your own, with minutes, distance and calories. The calories are added to that day's budget (can be switched off). They are estimated from body weight with the 2024 Adult Compendium of Physical Activities, without what the body burns at rest; speed counts for walking, running and cycling, and a typed number always wins (`data/Cardio.kt`).
- **Records and total weight:** every workout shows the total weight lifted, and which exercises went heavier, or stronger by estimated one-rep max, than ever before. Both follow from the saved sets, so correcting a workout corrects them (`data/Records.kt`).
- **You:** laid out like a public profile, with a photo, banner, background, name and bio. Which cards and numbers it shows, and in what order, is up to the user: badges, training calendar, top muscles, records, training and food statistics, weight and personal info (`ui/YouScreen.kt`, `ui/ProfileScreen.kt`). It stays on the phone; everything that makes up the look of the profile is one JSON record and a folder of pictures (`data/Me.kt`).
- **Steps:** a daily goal, with the steps read from Health Connect. Each day keeps the goal it had.
- **Badges:** 42 of them, most with several levels, for consistency, weight lifted, weight per muscle, steps and fun. They follow from the saved workouts, steps and diary, like records do (`data/Badges.kt`).
- **Weigh-ins:** typed in, read from a Bluetooth scale, or fetched from Health Connect (`data/Body.kt`). Scales for the Fitdays app, and many from Renpho, Xiaomi, OKOK, Vitafit or that follow the Bluetooth standard, are read directly, without their own app. How they talk was worked out by [openScale](https://github.com/oliexdev/openScale); tested with messages recorded there, not with every scale (`scale/`).
- **Weight goal:** lose, gain, stay the same, or build muscle and lose fat at once, with a slider between the two (from 15% under to 5% over what you burn). With a goal weight it says how long the plan takes, and after a few weigh-ins also how long it takes at the real pace (`data/Plan.kt`, `ui/GoalWeight.kt`). It doesn't help anyone under 18 or underweight to lose weight.
- **My workouts:** put together, named and edited in advance, then started with every set ready to fill in (`ui/RoutineScreen.kt`).
- **Muscle map:** weekly sets per muscle on a front and back body, split into heads and parts where exercises train them differently: 34 in all, such as upper, middle and lower chest (`Muscle` in `data/Training.kt`, cut out of the drawing in `ui/BodyMap.kt`). Which exercise trains which part follows from its name, with rules based on published studies (`tools/build_exercises.py`). A set counts 1 for the main muscles and 0.5 for helpers, a warm-up set doesn't count; the zones start at 6 and 13 sets (`Volume` in `data/Training.kt`).
- **First-start setup:** units, body data, activity and goal, then suggested daily goals (Mifflin-St Jeor, `data/Plan.kt`), look, reminders. Can be skipped and repeated.
- **Units:** energy, food, drinks, gym weights, body weight and height each switch on their own (`data/Measures.kt`). Storage is always kcal, g, ml, kg and cm.
- **Workout notification:** time, next set and rest countdown, with buttons for the rest; a Live Update on Android 16 (`notify/LiveWorkout.kt`). Samsung only shows it in the Now Bar for apps on its own list, or with Developer options > Live notifications for all apps.
- **Tabs:** at the bottom, at the top or behind a menu button. Sliding sideways goes from tab to tab (`TabPlace` in `data/Look.kt`).
- **Animations:** in `ui/Motion.kt`. They follow the phone's own setting for removing animations.
- **Startup:** the icon puts itself together and does one rep (`ui/Intro.kt`). A touch skips it, and it stays away when animations are switched off on the phone or a notification opens the app.
- **Backgrounds:** nine drawn by the app, your own picture, or the one from the You tab, which has its own. Pictures are dimmed just enough to keep words readable (`ui/Wall.kt`).
- **Look:** three themes (Standard, One UI, OLED Black); light, dark, black or like the phone; accent color or wallpaper colors; graph colors, including a color-blind friendly set; corners; optional outlines around checkboxes and choices; nine built-in fonts, any font installed on the phone, or your own .ttf/.otf file (`data/Look.kt`, `data/Fonts.kt`, `data/PhoneFonts.kt`, `ui/Theme.kt`, `ui/TickBox.kt`).
- **Your own exercises:** strength exercises with their muscles or heads, and cardio with how hard it is. Add, change and remove them under My exercises on the Workout tab, or while adding an exercise to a workout. A change also corrects past workouts.
- **Import and export:** your own exercises, own workouts and past sessions in one JSON file. Importing only adds what isn't there yet (`data/TrainingFile.kt`).
- **Assistant:** answers questions about your diary and training and prepares meals and workouts, which are only saved when you tap them. Runs on Google's Gemini with your own API key, or on Gemma 4 E2B, a 2.6 GB download that then works on the phone without internet (`ai/`). Gemma can ask to look something up on Wikipedia or Open Food Facts; it shows the exact words and only searches when you allow it (`ai/LookUp.kt`).
- **Modular dashboard:** 15 kinds of cards in any order, most with several styles, a period and two widths (`data/Dashboard.kt`). To add one: a line in `Widget` and a branch in `ModuleCard`.
- **Reminders:** meals not logged yet, an evening summary, training days and a weekly weigh-in. All off until switched on.
- **App updates:** looks for a new version once a day (can be switched off), downloads it and opens Android's installer (`data/Updater.kt`).
- **Samsung Health and Google Health:** meals, workouts and weigh-ins are written to Health Connect, which both can read. Steps, active calories and weigh-ins from other apps are read back.

## Build

Needs JDK 17+, Gradle 8.14 and the Android SDK (platform 36). Point `local.properties` at the SDK (`sdk.dir=...`).

    gradle :app:assembleRelease     # app/build/outputs/apk/release/app-release.apk
    gradle :app:testDebugUnitTest   # add LIVE=1 to also test against the real Open Food Facts

`PhoneModelTest` talks to the real model. It only runs when `MODEL` is the model file, `LITERTLM` a folder with `liblitertlm_jni.so` for your computer
(from the `litertlm-jvm` package), `ASK` the questions separated by `|` and `OUT` a file for the answers.

## Signing key

A `.jks` file and `keystore.properties` sign the app. Android only installs an update over an existing copy
if both were signed with the same key, so keep these two files, and keep them private. They are not in this repository:
put them in its top folder to build a signed release. Without them the release build is unsigned.

## Releasing a version

The app looks for updates in the `downloads` branch of this repository, which holds only the APKs and `latest.json`.
Raise `versionCode` (always, or phones don't see it as new) and `versionName` (unless the addition is too small for a new number), build a signed release, then:

    git worktree add ../downloads downloads     # once
    tools/release.py app/build/outputs/apk/release/app-release.apk ../downloads "What's new" "Something else new"

This copies the APK there and writes `latest.json`. Commit and push that branch, and phones find it within a day.
If the repository is renamed, change `BASE` in `data/Updater.kt`. GitHub forwards the old address for versions already on phones, unless a new repository takes the old name.

## Database changes

The app id and the database file keep the names they started with. With other ones, phones would see a different app and people's data would stay behind.

Room exports each schema to `app/schemas`. Raise the version in `data/Db.kt` and add a migration whenever a table changes;
`TrainingTest.diarySurvivesTheUpdateFrom…` checks that older diaries open in this version, and `everyReleasedDatabaseCanBeUpdated` fails if a
version that is already on phones was changed. Its message says what to do.

## If you publish it on Google Play

Play updates apps itself and doesn't allow them to do it on their own: remove the updater and `REQUEST_INSTALL_PACKAGES`. Reminders use exact alarms (`USE_EXACT_ALARM`), which Play only allows for alarm and calendar style apps. Remove that permission first;
reminders then still arrive, just less punctually. Health Connect access also needs Google's approval.

## Layout

- `data/`: food model and unit maths, Room database, Open Food Facts client, USDA search, repository
- `health/`: Health Connect
- `scale/`: Bluetooth scales: broadcasts (`Air.kt`), conversations after connecting (`Talk.kt`) and the Android side (`ScaleReader.kt`)
- `ai/`: the assistant: what it knows and can prepare (`Assistant.kt`), Gemini, the model on the phone and its download
- `notify/`: reminders and the rest timer
- `ui/`: Compose screens
- `tools/build_usda.py`: regenerates `assets/usda.tsv` from the USDA SR28 text files
- `tools/build_dishes.py`: regenerates `assets/dishes.tsv` from the USDA survey foods (FNDDS) CSV files
- `tools/build_pictures.py`: fetches the food pictures (`tools/food_photos.tsv` names the photos, `tools/food_pictures.txt` which food gets which) and adds them to both food lists. Run it after either of the two above
- `tools/build_exercises.py`, `tools/build_body.js`: regenerate `assets/exercises.tsv` and `assets/body.tsv`. RepMacro's own exercises are in `tools/more_exercises.txt`, cardio in `tools/cardio.txt`, extra search words in `tools/exercise_names.txt`

## License

RepMacro, Copyright (C) 2026 Semhoerzz. Free software under the GNU General Public License, version 3 or (at your option) any later version;
see [LICENSE](LICENSE). It comes with no warranty. You may use, change and share it, and what you share must come with its source code under the same license.

This covers the app's own code. The parts below were made by others and keep their own licenses.

Data: Open Food Facts (Open Database License, photos CC BY-SA 3.0); USDA National Nutrient Database for Standard Reference, release 28, and Food and Nutrient Database for Dietary Studies 2021-2023 (public domain). Exercises: Free Exercise DB (public domain) and RepMacro's own. Energy that cardio takes: 2024 Adult Compendium of Physical Activities by Herrmann, Willis, Ainsworth and others ([pacompendium.com](https://pacompendium.com)).
Pictures of everyday foods: Flickr photos from Open Images (CC BY 2.0) and Wikimedia Commons, cropped and made smaller; each author and license is in `assets/licenses/food-pictures.txt`.
Assistant on the phone: LiteRT-LM by Google (Apache License 2.0; the parts it includes are in `assets/licenses/litertlm-notices.txt`). The model isn't part of the app; people download Gemma 4 by Google DeepMind (Apache License 2.0) from Hugging Face.
Scales: rewritten from openScale (Copyright (C) 2025 olie.xdev and contributors, GNU General Public License 3.0 or later), with a detail about Fitdays scales from ha-fitdays by s-bed (Apache License 2.0).
Body drawing: react-native-body-highlighter (MIT). Fonts: DM Sans, Atkinson Hyperlegible Next, Lexend, Nunito, Space Grotesk and Lora (SIL Open Font License); Alte Haas Grotesk by Yann Le Coroller (freeware, must be passed on with its text file), Walkway by Graham Meade (listed as 100% free on dafont.com, no license text) and Mayonice by Khurasan (free for personal and commercial use). The app lists all of this under Settings > Credits (`data/Credits.kt`). All licenses are in `assets/licenses`.
