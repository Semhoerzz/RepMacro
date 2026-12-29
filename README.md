# RepMacro

Android app (8.0 and newer) for tracking calories, macros and strength training.

It was called MacroLog up to version 3.4. The app id `com.macrolog.app`, the database `macrolog.db` and the signing key keep that name:
with another one, phones would see a different app and people's data would stay behind.

**Download:** the newest APK is in the [downloads branch](../../tree/downloads).

- **Packaged food:** text search and barcode scan through Open Food Facts.
- **Everyday food:** 8,789 USDA foods built into the app, with household portions, usable offline.
- **Amounts:** g, oz, lb, kg, ml, fl oz, cups, spoons, servings, whole packs and USDA portions. Decimals work with a dot or a comma.
- **Training sessions:** sets, reps and weights (kg or lb) for 736 built-in exercises or your own, last time's numbers next to each set, a rest timer, history and repeat.
- **My workouts:** put together, named and edited in advance, then started with every set ready to fill in (`ui/RoutineScreen.kt`).
- **Muscle map:** weekly sets per muscle on a front and back body. A set counts 1 for the main muscles and 0.5 for helpers; the zones start at 6 and 13 sets (`Volume` in `data/Training.kt`).
- **First-start setup:** units, body data, activity and goal, then suggested daily goals (Mifflin-St Jeor, `data/Plan.kt`), look, reminders. Can be skipped and repeated.
- **Units:** energy, food, drinks, gym weights, body weight and height each switch on their own (`data/Measures.kt`). Storage is always kcal, g, ml, kg and cm.
- **Workout notification:** time, next set and rest countdown, with buttons for the rest; a Live Update on Android 16 (`notify/LiveWorkout.kt`). Samsung only shows it in the Now Bar for apps on its own list, or with Developer options > Live notifications for all apps.
- **Look:** three themes (Standard, One UI, OLED Black); light, dark, black or like the phone; accent color or wallpaper colors; graph colors, including a color-blind friendly set; corners; optional outlines around switches and choices; nine built-in fonts, any font installed on the phone, or your own .ttf/.otf file (`data/Look.kt`, `data/Fonts.kt`, `data/PhoneFonts.kt`, `ui/Theme.kt`, `ui/SlideSwitch.kt`).
- **Modular dashboard:** 15 kinds of cards in any order, most with several styles, a period and two widths (`data/Dashboard.kt`). To add one: a line in `Widget` and a branch in `ModuleCard`.
- **Reminders:** meals not logged yet, an evening summary and training days. All off until switched on.
- **App updates:** looks for a new version once a day (can be switched off), downloads it and opens Android's installer (`data/Updater.kt`).
- **Samsung Health and Google Health:** meals and workouts are written to Health Connect, which both can read. Steps and active calories are read back.

## Build

Needs JDK 17+, Gradle 8.14 and the Android SDK (platform 36). Point `local.properties` at the SDK (`sdk.dir=...`).

    gradle :app:assembleRelease     # app/build/outputs/apk/release/app-release.apk
    gradle :app:testDebugUnitTest   # add LIVE=1 to also test against the real Open Food Facts

## Signing key

`macrolog-release.jks` and `keystore.properties` sign the app. Android only installs an update over an existing copy
if both were signed with the same key, so keep these two files, and keep them private. They are not in this repository:
put them in its top folder to build a signed release. Without them the release build is unsigned.

## Releasing a version

The app looks for updates in the `downloads` branch of this repository, which holds only the APKs and `latest.json`.
Raise `versionCode` and `versionName`, build a signed release, then:

    git worktree add ../downloads downloads     # once
    tools/release.py app/build/outputs/apk/release/app-release.apk ../downloads "What's new" "Something else new"

This copies the APK there and writes `latest.json`. Commit and push that branch, and phones find it within a day.
If the repository is renamed, change `BASE` in `data/Updater.kt`. GitHub forwards the old address for versions already on phones, unless a new repository takes the old name.

## Database changes

Room exports each schema to `app/schemas`. Raise the version in `data/Db.kt` and add a migration whenever a table changes;
`TrainingTest.diarySurvivesTheUpdateFrom…` checks that older diaries open in this version, and `everyReleasedDatabaseCanBeUpdated` fails if a
version that is already on phones was changed. Its message says what to do.

## If you publish it on Google Play

Play updates apps itself and doesn't allow them to do it on their own: remove the updater and `REQUEST_INSTALL_PACKAGES`. Reminders use exact alarms (`USE_EXACT_ALARM`), which Play only allows for alarm and calendar style apps. Remove that permission first;
reminders then still arrive, just less punctually. Health Connect access also needs Google's approval.

## Layout

- `data/`: food model and unit maths, Room database, Open Food Facts client, USDA search, repository
- `health/`: Health Connect
- `notify/`: reminders and the rest timer
- `ui/`: Compose screens
- `tools/build_usda.py`: regenerates `assets/usda.tsv` from the USDA SR28 text files
- `tools/build_exercises.py`, `tools/build_body.js`: regenerate `assets/exercises.tsv` and `assets/body.tsv`

## License

RepMacro, Copyright (C) 2026 Semhoerzz. Free software under the GNU General Public License, version 3 or (at your option) any later version;
see [LICENSE](LICENSE). It comes with no warranty. You may use, change and share it, and what you share must come with its source code under the same license.

This covers the app's own code. The parts below were made by others and keep their own licenses.

Data: Open Food Facts (Open Database License); USDA National Nutrient Database for Standard Reference, release 28 (public domain). Exercises: Free Exercise DB (public domain).
Body drawing: react-native-body-highlighter (MIT). Fonts: DM Sans, Atkinson Hyperlegible Next, Lexend, Nunito, Space Grotesk and Lora (SIL Open Font License); Alte Haas Grotesk by Yann Le Coroller (freeware, must be passed on with its text file), Walkway by Graham Meade (listed as 100% free on dafont.com, no license text) and Mayonice by Khurasan (free for personal and commercial use). The app lists all of this under Settings > Credits (`data/Credits.kt`). All licenses are in `assets/licenses`.
