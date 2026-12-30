package com.repmacro.app.data

/** The overall style. Everything else in [Look] can be changed within it. */
enum class Theme(val label: String) { STANDARD("Standard"), ONE_UI("One UI"), OLED("OLED Black") }

enum class Background(val label: String) { SYSTEM("Same as phone"), LIGHT("Light"), DARK("Dark"), BLACK("Black") }

enum class Corners(val label: String, val dp: Int) { ROUND("Round", 24), SOFT("Soft", 14), SQUARE("Square", 4) }

/** Where the tabs are. [MENU] hides them behind a button with three lines. */
enum class TabPlace(val label: String) { BOTTOM("Bottom"), TOP("Top"), MENU("Menu button") }

/** Behind every page. */
enum class Wall(val label: String) {
    NONE("None"), OWN("Your picture"), PROFILE("Same as You tab"),
    /** The circles of the profile's banner, in the profile's color. */
    BUBBLES("Bubbles"), AURORA("Aurora"), SUNSET("Sunset"), MOUNTAINS("Mountains"), FOREST("Forest"), WAVES("Waves"), DUNES("Dunes"), STARS("Night sky"), PLATES("Weight plates");

    companion object {
        /** By the app itself (`ui/Wall.kt`), so these also work behind the You tab. */
        val DRAWN = entries - listOf(NONE, OWN, PROFILE)
    }
}

/** One color in two strengths: bright for dark cards, deep for white ones. */
enum class Swatch(val label: String, val dark: Long, val light: Long) {
    BLUE("Blue", 0xFF6C9EF8, 0xFF2F6FDE), SKY("Sky", 0xFF7CC7FF, 0xFF0A7FC2), TEAL("Teal", 0xFF4FC7C7, 0xFF0E8C8C),
    AQUA("Aqua", 0xFF5FD0C0, 0xFF399C95), GREEN("Green", 0xFF5FBF8A, 0xFF007A4D), LIME("Lime", 0xFFB7D95A, 0xFF6B8E00),
    LEMON("Lemon", 0xFFF7E36B, 0xFF9A7F00), YELLOW("Yellow", 0xFFFFD25F, 0xFFB58A00), ORANGE("Orange", 0xFFFFA94D, 0xFFC96A00),
    CORAL("Coral", 0xFFFF8A65, 0xFFC8321A), RUST("Rust", 0xFFF0622D, 0xFF9C2A08), PINK("Pink", 0xFFF58AC0, 0xFFCF3F8C),
    PURPLE("Purple", 0xFFB08CF5, 0xFF7C4DDB), GREY("Grey", 0xFFB8B8B8, 0xFF6B6B6B),
}

enum class Role(val label: String) { CALORIES("Calories"), PROTEIN("Protein"), FAT("Fat"), CARBS("Carbs"), TRAINING("Training") }

data class Look(
    /** Not used by [Theme.OLED], which is always black. */
    val background: Background = Background.DARK,
    /** Buttons and selections. Null is the style's own: white or black, or blue for One UI. Ignored while wallpaper is on. */
    val accent: Swatch? = null,
    /** Take the accent from the wallpaper (Android 12 and newer). */
    val wallpaper: Boolean = false,
    val corners: Corners = Corners.ROUND,
    val colors: Map<Role, Swatch> = CLASSIC,
    /** A line around checkboxes and choices, for people who find the soft shapes hard to see. */
    val outlines: Boolean = false,
    /** The name of an [AppFont], the file of one of [ownFonts], or the id of a [PhoneFont]. */
    val font: String = AppFont.DM_SANS.name,
    val ownFonts: List<OwnFont> = emptyList(),
    val theme: Theme = Theme.STANDARD,
    val tabs: TabPlace = TabPlace.BOTTOM,
    val wall: Wall = Wall.NONE,
    /** For [Wall.OWN], a file in [ProfilePictures]. */
    val wallPicture: String? = null,
) {
    /** One UI starts out in the phone's own font, the other styles in this app's. A font someone picked stays. */
    fun with(t: Theme): Look = copy(
        theme = t,
        font = when {
            t == theme -> font
            t == Theme.ONE_UI && font == AppFont.DM_SANS.name -> AppFont.PHONE.name
            theme == Theme.ONE_UI && font == AppFont.PHONE.name -> AppFont.DM_SANS.name
            else -> font
        },
    )

    companion object {
        private fun set(a: Swatch, b: Swatch, c: Swatch, d: Swatch, e: Swatch) = Role.entries.zip(listOf(a, b, c, d, e)).toMap()
        val CLASSIC = set(Swatch.BLUE, Swatch.CORAL, Swatch.YELLOW, Swatch.GREEN, Swatch.PURPLE)
        /** Checked against the common kinds of color blindness on both backgrounds. */
        val CLEAR = set(Swatch.BLUE, Swatch.RUST, Swatch.LEMON, Swatch.AQUA, Swatch.PURPLE)
    }
}
