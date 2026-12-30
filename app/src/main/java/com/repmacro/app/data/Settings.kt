package com.repmacro.app.data

import android.content.Context
import com.repmacro.app.ai.PhoneModel
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.util.Locale

data class Goals(
    val kcal: Double = 2000.0,
    val protein: Double = 125.0,
    val carbs: Double = 225.0,
    val fat: Double = 67.0,
)

enum class Reminder(val label: String, val detail: String, val defaultMinute: Int, val meal: Meal? = null) {
    BREAKFAST("Breakfast", "Only if breakfast isn't logged yet", 9 * 60, Meal.BREAKFAST),
    LUNCH("Lunch", "Only if lunch isn't logged yet", 13 * 60 + 30, Meal.LUNCH),
    DINNER("Dinner", "Only if dinner isn't logged yet", 20 * 60, Meal.DINNER),
    SUMMARY("Evening summary", "How the day compares with your goals", 21 * 60),
    WORKOUT("Workout", "On your training days, if you haven't trained", 17 * 60 + 30),
    WEIGH_IN("Weekly weigh-in", "Same day and time every week, so your weights compare", 8 * 60),
}

data class ReminderPref(val on: Boolean = false, val minute: Int)

/** Who answers in the assistant. */
enum class Helper(val label: String, val model: PhoneModel?) { GEMINI("Gemini", null), GEMMA("Gemma on this phone", PhoneModel.GEMMA) }

data class Prefs(
    val goals: Goals = Goals(),
    /** Write diary entries and workouts to Health Connect. */
    val healthSync: Boolean = false,
    /** Raise the calorie budget by the active calories Health Connect reports. */
    val addBurned: Boolean = false,
    /** Raise it by what cardio exercises burn. */
    val addCardio: Boolean = true,
    /** Steps to take in a day. */
    val stepGoal: Int = 8000,
    val measures: Measures = Measures(),
    /** Rest between sets in seconds; 0 turns the timer off. */
    val restSeconds: Int = 90,
    val modules: List<Module> = DEFAULT_MODULES,
    val look: Look = Look(),
    val profile: Profile = Profile(),
    /** False until the first-start questions were answered or skipped. */
    val setupDone: Boolean = false,
    val reminders: Map<Reminder, ReminderPref> = Reminder.entries.associateWith { ReminderPref(false, it.defaultMinute) },
    /** Show the workout in progress as a notification. */
    val liveWorkout: Boolean = true,
    /** Look for a new version of the app once a day. */
    val autoUpdate: Boolean = true,
    val trainingDays: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
    /** The day of [Reminder.WEIGH_IN]. */
    val weighDay: DayOfWeek = DayOfWeek.SUNDAY,
    /** Null until one was set up. */
    val helper: Helper? = null,
    /** Send goals, diary and workouts along with questions to Gemini. */
    val shareWithGemini: Boolean = false,
    val me: Me = Me(),
) {
    val pounds get() = measures.pounds
}

class SettingsStore(private val context: Context, private val fresh: Boolean = false) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val prefs: StateFlow<Prefs> = state

    fun update(change: (Prefs) -> Prefs) {
        val p = change(state.value)
        sp.edit {
            putFloat("kcal", p.goals.kcal.toFloat())
            putFloat("protein", p.goals.protein.toFloat())
            putFloat("carbs", p.goals.carbs.toFloat())
            putFloat("fat", p.goals.fat.toFloat())
            putBoolean("healthSync", p.healthSync)
            putBoolean("addBurned", p.addBurned)
            putBoolean("addCardio", p.addCardio)
            putInt("stepGoal", p.stepGoal)
            p.measures.let {
                putBoolean("pounds", it.pounds)
                putBoolean("kilojoules", it.kilojoules)
                putBoolean("foodOunces", it.foodOunces)
                putBoolean("drinkOunces", it.drinkOunces)
                putString("bodyUnit", it.body.name)
                putBoolean("feet", it.feet)
            }
            putInt("rest", p.restSeconds)
            putString("modules", writeModules(p.modules))
            p.look.let {
                putString("theme", it.theme.name)
                putString("background", it.background.name)
                putString("wall", it.wall.name)
                putString("wallPicture", it.wallPicture)
                putString("accent", it.accent?.name)
                putBoolean("wallpaper", it.wallpaper)
                putString("corners", it.corners.name)
                putBoolean("outlines", it.outlines)
                putString("font", it.font)
                putString("ownFonts", JSONArray(it.ownFonts.map { f -> JSONObject().put("file", f.file).put("name", f.name) }).toString())
                putString("tabs", it.tabs.name)
                it.colors.forEach { (role, c) -> putString("color_${role.name}", c.name) }
            }
            p.profile.let {
                putString("sex", it.sex?.name)
                putInt("birthYear", it.birthYear ?: 0)
                putFloat("heightCm", it.heightCm?.toFloat() ?: 0f)
                putFloat("weightKg", it.weightKg?.toFloat() ?: 0f)
                putString("activity", it.activity?.name)
                putString("aim", it.aim?.name)
                putInt("pace", it.pace)
                putInt("balance", it.balance)
                putFloat("goalKg", it.goalKg?.toFloat() ?: 0f)
                putFloat("goalFromKg", it.goalFromKg?.toFloat() ?: 0f)
            }
            putBoolean("setupDone", p.setupDone)
            p.reminders.forEach { (r, v) ->
                putBoolean("remind_${r.name}", v.on)
                putInt("remind_${r.name}_at", v.minute)
            }
            putBoolean("liveWorkout", p.liveWorkout)
            putBoolean("autoUpdate", p.autoUpdate)
            putString("helper", p.helper?.name)
            putBoolean("shareWithGemini", p.shareWithGemini)
            putString("me", p.me.toJson().toString())
            putString("weighDay", p.weighDay.name)
            putString("trainingDays", p.trainingDays.joinToString(",") { it.name })
        }
        state.value = p
    }

    private fun read(): Prefs {
        // A new user in the US starts on imperial units; the setup asks first thing.
        if (fresh && sp.all.isEmpty() && Locale.getDefault().country == "US") return Prefs(measures = Measures.IMPERIAL)
        val d = Prefs()
        fun <T : Enum<T>> pick(k: String, all: List<T>): T? = sp.getString(k, null)?.let { n -> all.find { it.name == n } }
        fun size(k: String) = sp.getFloat(k, 0f).toDouble().takeIf { it > 0 }
        // Fonts stay behind when a backup is restored on another phone.
        val own = runCatching { JSONArray(sp.getString("ownFonts", "[]")) }.getOrDefault(JSONArray()).let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map { OwnFont(it.getString("file"), it.getString("name")) }
        }.filter { Fonts.usable(Fonts.file(context, it.file)) }
        val font = sp.getString("font", null)?.takeIf { f -> AppFont.entries.any { it.name == f } || own.any { it.file == f } || PhoneFont.parse(f)?.present == true } ?: d.look.font
        fun f(k: String, def: Double) = sp.getFloat(k, def.toFloat()).toDouble()
        return Prefs(
            Goals(f("kcal", d.goals.kcal), f("protein", d.goals.protein), f("carbs", d.goals.carbs), f("fat", d.goals.fat)),
            sp.getBoolean("healthSync", false),
            sp.getBoolean("addBurned", false),
            sp.getBoolean("addCardio", true),
            sp.getInt("stepGoal", d.stepGoal),
            Measures(
                sp.getBoolean("kilojoules", false), sp.getBoolean("foodOunces", false), sp.getBoolean("drinkOunces", false),
                sp.getBoolean("pounds", false), pick("bodyUnit", BodyUnit.entries) ?: BodyUnit.KG, sp.getBoolean("feet", false),
            ),
            sp.getInt("rest", d.restSeconds),
            readModules(sp.getString("modules", null)) ?: sp.getString("cards", null)?.let(::modulesFrom2) ?: d.modules,
            Look(
                pick("background", Background.entries) ?: d.look.background, pick("accent", Swatch.entries), sp.getBoolean("wallpaper", false),
                pick("corners", Corners.entries) ?: d.look.corners,
                Role.entries.associateWith { pick("color_${it.name}", Swatch.entries) ?: d.look.colors.getValue(it) },
                sp.getBoolean("outlines", false), font, own, pick("theme", Theme.entries) ?: d.look.theme,
                pick("tabs", TabPlace.entries) ?: d.look.tabs,
                pick("wall", Wall.entries) ?: d.look.wall, sp.getString("wallPicture", null)?.takeIf { ProfilePictures.file(context, it).isFile },
            ),
            Profile(
                pick("sex", Sex.entries), sp.getInt("birthYear", 0).takeIf { it > 0 }, size("heightCm"), size("weightKg"),
                pick("activity", ActivityLevel.entries), pick("aim", Aim.entries), sp.getInt("pace", 1),
                sp.getInt("balance", d.profile.balance), size("goalKg"), size("goalFromKg"),
            ),
            sp.getBoolean("setupDone", false),
            Reminder.entries.associateWith {
                ReminderPref(sp.getBoolean("remind_${it.name}", false), sp.getInt("remind_${it.name}_at", it.defaultMinute))
            },
            sp.getBoolean("liveWorkout", true),
            sp.getBoolean("autoUpdate", true),
            sp.getString("trainingDays", null)?.split(',')?.mapNotNull { n -> DayOfWeek.entries.find { it.name == n } }?.toSet() ?: d.trainingDays,
            pick("weighDay", DayOfWeek.entries) ?: d.weighDay,
            pick("helper", Helper.entries),
            sp.getBoolean("shareWithGemini", false),
            readMe(sp.getString("me", null)),
        )
    }
}
