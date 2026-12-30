package com.repmacro.app.data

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
    Credit("Packaged foods and their photos", "Open Food Facts and its volunteers", "Data: Open Database License. Photos: CC BY-SA 3.0", "https://world.openfoodfacts.org"),
    Credit("Everyday foods", "U.S. Department of Agriculture, National Nutrient Database (release 28) and survey foods (FNDDS 2021-2023)", "Public domain", "https://fdc.nal.usda.gov"),
    Credit("Pictures of everyday foods", "Photographers who share their work on Flickr (found through Open Images) and Wikimedia Commons, all named in the list", "CC BY 2.0 and other free licenses, named with each picture", "https://storage.googleapis.com/openimages/web/index.html", "food-pictures.txt"),
    Credit("Exercises", "Free Exercise DB by yuhonas, with additions for RepMacro", "Public domain", "https://github.com/yuhonas/free-exercise-db"),
    Credit("Energy that cardio takes", "2024 Adult Compendium of Physical Activities by Stephen Herrmann, Erik Willis, Barbara Ainsworth and others", "Published figures, cited", "https://pacompendium.com"),
    Credit("Body drawing", "react-native-body-highlighter by Hicham Elabbassi", "MIT License", "https://github.com/HichamELBSI/react-native-body-highlighter", "body-highlighter-LICENSE.txt"),
    Credit("How scales talk, and the body fat formulas", "openScale by olie.xdev and contributors", "GNU General Public License 3.0 or later", "https://github.com/oliexdev/openScale", "openScale-COPYING.txt"),
    Credit("Impedance from Fitdays scales", "ha-fitdays by s-bed", "Apache License 2.0", "https://github.com/s-bed/ha-fitdays", "Apache-2.0.txt"),
    Credit("Barcode scanner", "ZXing and ZXing Android Embedded by their authors", "Apache License 2.0", "https://github.com/journeyapps/zxing-android-embedded", "Apache-2.0.txt"),
    Credit("Assistant on your phone", "Gemma 4 by Google DeepMind, prepared for phones by the LiteRT community on Hugging Face", "Apache License 2.0", "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm", "Apache-2.0.txt"),
    Credit("Engine for that model", "LiteRT-LM by Google, with parts by others", "Apache License 2.0 and the licenses in this text", "https://github.com/google-ai-edge/LiteRT-LM", "litertlm-notices.txt"),
    Credit("What the assistant looks up", "Wikipedia and its authors, named with each answer", "CC BY-SA 4.0", "https://en.wikipedia.org"),
    Credit("App building blocks", "Android Jetpack by the Android Open Source Project, Kotlin by JetBrains", "Apache License 2.0", "https://github.com/androidx/androidx", "Apache-2.0.txt"),
)
