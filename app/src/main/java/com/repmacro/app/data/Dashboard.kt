package com.repmacro.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

enum class Style(val label: String) {
    BARS("Bars"), LINE("Line"), NUMBER("Number"), RING("Ring"), METERS("Progress bars"), SPLIT("Stacked bars"),
    BODY("Body map"), LIST("List"), GRID("Day grid"), WEEK("Week grid"), BUTTONS("Buttons"), HEADING("Heading"),
}

private val TREND = listOf(Style.BARS, Style.LINE, Style.NUMBER)
private val PERIODS = listOf(7, 14, 30)

/** What a dashboard card can show, and the ways it can show it. The first style is the default. */
enum class Widget(val label: String, val detail: String, val styles: List<Style>, val periods: List<Int> = emptyList(), val wideOnly: Boolean = false) {
    TODAY("Today", "What's left of today's goals", listOf(Style.RING, Style.METERS, Style.NUMBER)),
    WEEK("Weekly nutrition", "Calories and macros for each of the last 7 days", listOf(Style.WEEK), wideOnly = true),
    CALORIES("Calories", "What you ate each day against your goal", TREND, PERIODS),
    PROTEIN("Protein", "Protein each day against your goal", TREND, PERIODS),
    FAT("Fat", "Fat each day against your goal", TREND, PERIODS),
    CARBS("Carbs", "Carbs each day against your goal", TREND, PERIODS),
    MACROS("Macros", "How your energy splits into protein, fat and carbs", listOf(Style.SPLIT, Style.RING, Style.NUMBER)),
    MUSCLES("Muscles", "Which muscles you trained in the last 7 days", listOf(Style.BODY, Style.LIST, Style.NUMBER)),
    VOLUME("Training volume", "Weight lifted each day", TREND, PERIODS),
    STEPS("Steps", "Daily steps from Health Connect", TREND, listOf(7)),
    LAST_WORKOUT("Last workout", "What you did last time", listOf(Style.LIST, Style.NUMBER)),
    FOOD_HABIT("Food logging", "Days you logged in the last 30", listOf(Style.GRID, Style.NUMBER)),
    WORKOUT_HABIT("Workouts", "Days you trained in the last 30", listOf(Style.GRID, Style.NUMBER)),
    ACTIONS("Shortcuts", "Buttons to log a meal or start a workout", listOf(Style.BUTTONS), wideOnly = true),
    HEADING("Heading", "A title to group the cards below it", listOf(Style.HEADING), wideOnly = true),
}

data class Module(
    val id: Int, val widget: Widget, val style: Style = widget.styles.first(), val wide: Boolean = widget.wideOnly,
    val days: Int = widget.periods.firstOrNull() ?: 0, val title: String = "",
)

private fun layoutOf(shown: List<Widget>): List<Module> {
    var id = 0
    fun m(w: Widget, wide: Boolean = w.wideOnly, days: Int = w.periods.firstOrNull() ?: 0, title: String = "") = Module(++id, w, wide = wide, days = days, title = title)
    val habits = setOf(Widget.FOOD_HABIT, Widget.WORKOUT_HABIT)
    val (h, i) = shown.partition { it in habits }
    return buildList {
        add(m(Widget.WEEK))
        if (i.isNotEmpty()) add(m(Widget.HEADING, title = "Insights & Analytics"))
        i.forEach { add(m(it)) }
        add(m(Widget.CALORIES, wide = true, days = 14))
        if (h.isNotEmpty()) add(m(Widget.HEADING, title = "Habits"))
        h.forEach { add(m(it)) }
    }
}

val DEFAULT_MODULES: List<Module> = layoutOf(
    listOf(Widget.MUSCLES, Widget.CALORIES, Widget.MACROS, Widget.VOLUME, Widget.STEPS, Widget.LAST_WORKOUT, Widget.FOOD_HABIT, Widget.WORKOUT_HABIT)
)

/** The order and on/off choices made in version 2.0. */
fun modulesFrom2(saved: String): List<Module> =
    layoutOf(saved.split(',').filter { it.endsWith(":1") }.mapNotNull { s -> Widget.entries.find { it.name == s.substringBefore(':') } })

fun writeModules(list: List<Module>): String = JSONArray(
    list.map { JSONObject().put("w", it.widget.name).put("s", it.style.name).put("wide", it.wide).put("d", it.days).put("t", it.title) }
).toString()

/** Null when nothing usable was saved. Cards this version doesn't know are left out. */
fun readModules(json: String?): List<Module>? = runCatching {
    val a = JSONArray(json ?: return null)
    (0 until a.length()).mapNotNull { i ->
        val o = a.getJSONObject(i)
        val w = Widget.entries.find { it.name == o.optString("w") } ?: return@mapNotNull null
        Module(
            i + 1, w, w.styles.find { it.name == o.optString("s") } ?: w.styles.first(), w.wideOnly || o.optBoolean("wide"),
            o.optInt("d").takeIf { it in w.periods } ?: w.periods.firstOrNull() ?: 0, o.optString("t"),
        )
    }
}.getOrNull()

/** Cards in rows: a wide one fills its row, two narrow neighbours share one. */
fun rowsOf(list: List<Module>): List<List<Module>> {
    val rows = mutableListOf<MutableList<Module>>()
    for (m in list) {
        val last = rows.lastOrNull()
        if (!m.wide && last != null && last.size == 1 && !last[0].wide) last += m else rows += mutableListOf(m)
    }
    return rows
}

/** Days in a row up to today. Today only counts once something is there, but a missing today doesn't end the run. */
fun streak(days: Set<LocalDate>, today: LocalDate): Int {
    var d = if (today in days) today else today.minusDays(1)
    var n = 0
    while (d in days) { n++; d = d.minusDays(1) }
    return n
}
