package com.macrolog.app.data

/** Someone whose work is part of this app. [license] is a file in assets/licenses. */
data class Credit(val what: String, val who: String, val terms: String, val url: String? = null, val license: String? = null)

private const val OFL = "SIL Open Font License 1.1"

val FONT_CREDITS = listOf(
    Credit("DM Sans", "Colophon Foundry", OFL, "https://github.com/googlefonts/dm-fonts", "DMSans-OFL.txt"),
    Credit("Atkinson Hyperlegible Next", "Braille Institute, Applied Design Works, Elliott Scott, Megan Eiswerth, Letters From Sweden", OFL, "https://github.com/googlefonts/atkinson-hyperlegible-next", "atkinson-OFL.txt"),
    Credit("Lexend", "Bonnie Shaver-Troup, Thomas Jockin, Santiago Orozco, Héctor Gómez, Superunion", OFL, "https://github.com/googlefonts/lexend", "lexend-OFL.txt"),
    Credit("Nunito", "Vernon Adams, Cyreal, Jacques Le Bailly", OFL, "https://github.com/googlefonts/nunito", "nunito-OFL.txt"),
    Credit("Space Grotesk", "Florian Karsten", OFL, "https://github.com/floriankarsten/space-grotesk", "space_grotesk-OFL.txt"),
    Credit("Lora", "Cyreal", OFL, "https://github.com/cyrealtype/Lora-Cyrillic", "lora-OFL.txt"),
    Credit("Alte Haas Grotesk", "Yann Le Coroller", "Freeware, shared together with the author's text", "https://www.dafont.com/alte-haas-grotesk.font", "alte_haas_grotesk-licence.txt"),
    Credit("Walkway", "Graham Meade (GemFonts / Typotheticals)", "Listed as 100% free by dafont.com", "https://www.dafont.com/walkway.font", "walkway-info.txt"),
    Credit("Mayonice", "Khurasan (Syafrizal)", "Free for personal and commercial use", "https://www.dafont.com/mayonice.font", "mayonice-info.txt"),
)

val OTHER_CREDITS = listOf(
    Credit("Packaged foods", "Open Food Facts and its volunteers", "Open Database License", "https://world.openfoodfacts.org"),
    Credit("Everyday foods", "U.S. Department of Agriculture, National Nutrient Database, release 28", "Public domain", "https://fdc.nal.usda.gov"),
    Credit("Exercises", "Free Exercise DB by yuhonas", "Public domain", "https://github.com/yuhonas/free-exercise-db"),
    Credit("Body drawing", "react-native-body-highlighter by Hicham Elabbassi", "MIT License", "https://github.com/HichamELBSI/react-native-body-highlighter", "body-highlighter-LICENSE.txt"),
    Credit("Barcode scanner", "ZXing and ZXing Android Embedded by their authors", "Apache License 2.0", "https://github.com/journeyapps/zxing-android-embedded", "Apache-2.0.txt"),
    Credit("App building blocks", "Android Jetpack by the Android Open Source Project, Kotlin by JetBrains", "Apache License 2.0", "https://github.com/androidx/androidx", "Apache-2.0.txt"),
)
