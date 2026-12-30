package com.repmacro.app.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class BadgeGroup(val label: String) { CONSISTENCY("Consistency"), WEIGHT("Weight lifted"), MUSCLES("Weight on a muscle"), STEPS("Steps"), FUN("Just for fun") }

/** When a level was reached, and in which workout if it was one. */
data class Reached(val date: LocalDate, val workout: Long?)

/** Something to collect in one or more levels. [names] says what each level amounts to, when there is something to say. */
class Badge(
    val id: String, val name: String, val how: String, val group: BadgeGroup, val steps: List<Double>, val unit: String,
    val muscle: WholeMuscle? = null, val names: List<String> = emptyList(),
) {
    /** The best so far, counted in [unit]. */
    var value = 0.0; private set
    val reached = mutableListOf<Reached>()
    val level get() = reached.size
    val next: Double? get() = steps.getOrNull(level)
    /** How much of the next level is done. */
    val progress: Double get() = next?.let { (value / it).coerceIn(0.0, 1.0) } ?: 1.0

    internal fun reach(v: Double, date: LocalDate, workout: Long? = null) {
        if (v > value) value = v
        while (level < steps.size && v >= steps[level] - 1e-6) reached += Reached(date, workout)
    }

    fun amount(v: Double) = if (unit == "kg" || unit == "lb") "${fmtInt(v)} $unit" else "${fmtInt(v)} $unit${if (v == 1.0) "" else "s"}"
}

private fun monday(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
private fun levels(vararg n: Int) = n.map { it.toDouble() }

/** Weeks in a row with a workout up to now. A week that isn't over yet can't break the row. */
fun weekStreak(days: Collection<LocalDate>, today: LocalDate): Int {
    val weeks = days.map(::monday).toSet()
    var w = monday(today)
    if (w !in weeks) w = w.minusWeeks(1)
    var n = 0
    while (w in weeks) { n++; w = w.minusWeeks(1) }
    return n
}

/** The weight each muscle moved, with half for the muscles that only helped. Working with several heads at once doesn't make it more. */
fun muscleKg(w: Workout): Map<WholeMuscle, Double> {
    val m = mutableMapOf<WholeMuscle, Double>()
    for (e in w.rawExercises) {
        val kg = e.done.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
        if (kg <= 0) continue
        val main = e.exercise.primaryMuscles.map { it.whole }.toSet()
        main.forEach { m[it] = (m[it] ?: 0.0) + kg }
        (e.exercise.secondaryMuscles.map { it.whole }.toSet() - main).forEach { m[it] = (m[it] ?: 0.0) + kg * Volume.HELPER }
    }
    return m
}

/**
 * Every badge, worked out from the history itself like the records are: correcting or deleting a workout also corrects
 * the badges. Losing weight and eating little earn nothing, on purpose.
 *
 * @param foodDays days with something in the diary
 * @param newFoods for every food ever logged, the first day it was
 * @param steps days with a step count, each with the goal of that day
 */
class BadgeBook(
    workouts: List<Workout> = emptyList(), broken: Map<Long, List<NewRecord>> = emptyMap(), foodDays: List<LocalDate> = emptyList(), newFoods: List<LocalDate> = emptyList(),
    private val pounds: Boolean = false, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(),
    steps: List<DaySteps> = emptyList(),
) {
    private val seen = workouts.mapTo(mutableSetOf()) { it.session.id.takeIf { _ -> it.session.endedAt != null } }
    operator fun contains(workout: Long) = workout in seen
    private val unit = if (pounds) "lb" else "kg"
    private fun kgOr(kg: List<Double>, lb: List<Double>) = if (pounds) lb else kg

    private val weeks = Badge("weeks", "Week after week", "Train at least once a week, for weeks in a row.", BadgeGroup.CONSISTENCY, levels(2, 4, 8, 12, 26, 52), "week")
    private val count = Badge("workouts", "Showing up", "Finish workouts.", BadgeGroup.CONSISTENCY, levels(1, 10, 25, 50, 100, 250, 500), "workout")
    private val full = Badge("full", "Full week", "Train three times in one week.", BadgeGroup.CONSISTENCY, levels(1, 5, 10, 25, 50), "week")
    private val diary = Badge("diary", "Dear diary", "Log food for days in a row.", BadgeGroup.CONSISTENCY, levels(3, 7, 30, 100, 365), "day")

    private val total = Badge(
        "total", "Heavy load", "All the weight you ever lifted, added up.", BadgeGroup.WEIGHT,
        kgOr(levels(1_200, 6_000, 12_000, 40_000, 80_000, 150_000, 420_000), levels(2_500, 13_000, 26_000, 80_000, 175_000, 330_000, 925_000)), unit,
        names = listOf("A small car", "An African elephant", "A city bus", "A loaded truck", "A passenger jet", "A blue whale", "The International Space Station"),
    )
    private val day = Badge("day", "Big day", "Lift this much in one workout.", BadgeGroup.WEIGHT, kgOr(levels(1_000, 2_500, 5_000, 7_500, 10_000, 15_000), levels(2_500, 5_000, 10_000, 15_000, 20_000, 30_000)), unit)
    private val plates = Badge(
        "plates", "Plate club", "Lift this much in one set, in any exercise.", BadgeGroup.WEIGHT, kgOr(levels(60, 100, 140, 180, 220), levels(135, 225, 315, 405, 495)), unit,
        names = (1..5).map { "$it ${if (it == 1) "plate" else "plates"} a side" },
    )
    private val record = Badge("records", "Record breaker", "Beat your own best in an exercise.", BadgeGroup.WEIGHT, levels(1, 10, 25, 50, 100), "record")
    private val body = Badge("bodyweight", "No weights needed", "Do reps without added weight.", BadgeGroup.WEIGHT, levels(100, 500, 1_000, 5_000, 10_000), "rep")

    private val muscles = WholeMuscle.entries.associateWith { m ->
        Badge(
            "muscle-${m.name}", m.label, "Lift weight with your ${m.label.lowercase()}. Exercises where they only help count half.", BadgeGroup.MUSCLES,
            kgOr(levels(1_000, 5_000, 10_000, 25_000, 50_000, 100_000, 250_000), levels(2_500, 10_000, 25_000, 50_000, 100_000, 250_000, 500_000)), unit, muscle = m,
        )
    }

    private val stepGoal = Badge("step-goal", "Goal getter", "Reach your step goal. Steps come from Samsung Health, Google or your watch, through Health Connect.", BadgeGroup.STEPS, levels(1, 10, 25, 50, 100, 250, 365), "day")
    private val stepRow = Badge("step-row", "On a roll", "Reach your step goal for days in a row.", BadgeGroup.STEPS, levels(3, 7, 14, 30, 60, 100), "day")
    private val stepBest = Badge("step-best", "The long way round", "Take this many steps in one day.", BadgeGroup.STEPS, levels(10_000, 15_000, 20_000, 30_000, 40_000, 50_000), "step")
    private val stepTotal = Badge(
        "step-total", "Globetrotter", "All your steps, added up. The distances are for steps of 75 cm.", BadgeGroup.STEPS, levels(56_000, 460_000, 1_040_000, 5_250_000, 8_870_000), "step",
        names = listOf("A marathon", "London to Paris", "The Camino de Santiago from the French border", "Route 66", "The Nile"),
    )

    private val early = Badge("early", "Early bird", "Start a workout before 7 in the morning.", BadgeGroup.FUN, levels(1, 10, 50), "time")
    private val late = Badge("late", "Night owl", "Start a workout after 9 in the evening.", BadgeGroup.FUN, levels(1, 10, 50), "time")
    private val weekend = Badge("weekend", "Weekend warrior", "Train on a Saturday or Sunday.", BadgeGroup.FUN, levels(5, 25, 100), "workout")
    private val toe = Badge("toe", "Head to toe", "Train chest, back, shoulders, arms, legs and core in one week.", BadgeGroup.FUN, levels(1, 5, 25), "week")
    private val legs = Badge("legs", "Never skips leg day", "Finish workouts with a leg exercise.", BadgeGroup.FUN, levels(1, 10, 50, 100), "workout")
    private val explorer = Badge("explorer", "Explorer", "Try different exercises.", BadgeGroup.FUN, levels(10, 25, 50, 100), "exercise")
    private val long = Badge("long", "Long haul", "Train for an hour and a half or more.", BadgeGroup.FUN, levels(1, 10, 25), "time")
    private val back = Badge("back", "Welcome back", "Pick it up again after two weeks or more away.", BadgeGroup.FUN, levels(1), "time")
    private val newYear = Badge("newyear", "Fresh start", "Train on New Year's Day.", BadgeGroup.FUN, levels(1), "time")
    private val foods = Badge("foods", "Taste explorer", "Log different foods.", BadgeGroup.FUN, levels(10, 50, 100, 250, 500), "food")

    val all: List<Badge> = listOf(weeks, count, full, diary, total, day, plates, record, body) + muscles.values + listOf(stepGoal, stepRow, stepBest, stepTotal, early, late, weekend, toe, legs, explorer, long, back, newYear, foods)
    val earned: List<Badge> get() = all.filter { it.level > 0 }.sortedByDescending { it.reached.last().date }
    /** The ones that are closest to their next level. */
    val nearest: List<Badge> get() = all.filter { it.next != null && it.value > 0 }.sortedByDescending { it.progress }
    /** Weight moved per muscle, in kg or lb, the most first. */
    val byMuscle: List<Badge> get() = muscles.values.filter { it.value > 0 }.sortedByDescending { it.value }

    init {
        val done = workouts.filter { it.session.endedAt != null && it.trained && it.session.date <= today }.sortedBy { it.session.startedAt }
        val perWeek = mutableMapOf<LocalDate, Int>()
        val groups = mutableMapOf<LocalDate, MutableSet<MuscleGroup>>()
        val tried = mutableSetOf<String>()
        val perMuscle = mutableMapOf<WholeMuscle, Double>()
        var lifted = 0.0; var row = 0; var fullWeeks = 0; var wholeBody = 0; var records = 0; var reps = 0
        var mornings = 0; var evenings = 0; var weekends = 0; var legDays = 0; var hauls = 0
        var last: LocalDate? = null
        done.forEachIndexed { i, w ->
            val date = w.session.date
            fun Badge.at(v: Number) = reach(v.toDouble(), date, w.session.id)
            val week = monday(date)
            val inWeek = perWeek.merge(week, 1, Int::plus)!!
            if (inWeek == 1) row = if (last != null && monday(last!!) == week.minusWeeks(1)) row + 1 else 1
            weeks.at(row); count.at(i + 1)
            if (inWeek == 3) full.at(++fullWeeks)

            val kg = w.volumeKg
            lifted += kg; total.at(kgTo(lifted, pounds)); day.at(kgTo(kg, pounds))
            val sets = w.rawExercises.flatMap { it.done }
            plates.at(kgTo(sets.filter { (it.reps ?: 0) > 0 }.maxOfOrNull { it.weightKg ?: 0.0 } ?: 0.0, pounds))
            records += broken[w.session.id].orEmpty().size; record.at(records)
            reps += sets.filter { (it.weightKg ?: 0.0) <= 0 }.sumOf { it.reps ?: 0 }; body.at(reps)
            muscleKg(w).forEach { (m, x) -> muscles.getValue(m).at(kgTo(perMuscle.merge(m, x, Double::plus)!!, pounds)) }

            val hour = Instant.ofEpochMilli(w.session.startedAt).atZone(zone).hour
            if (hour in 3..6) early.at(++mornings)
            if (hour >= 21) late.at(++evenings)
            if (date.dayOfWeek >= DayOfWeek.SATURDAY) weekend.at(++weekends)
            val trained = w.rawExercises.filter { it.done.isNotEmpty() }.flatMap { it.exercise.primaryMuscles }.map { it.group }
            val g = groups.getOrPut(week) { mutableSetOf() }; val before = g.size; g += trained
            if (before < MuscleGroup.entries.size && g.size == MuscleGroup.entries.size) toe.at(++wholeBody)
            if (MuscleGroup.LEGS in trained) legs.at(++legDays)
            tried += w.rawExercises.filter { it.done.isNotEmpty() }.map { it.exercise.exerciseKey }; explorer.at(tried.size)
            if ((w.minutes ?: 0) >= 90) long.at(++hauls)
            if (last != null && ChronoUnit.DAYS.between(last, date) >= 14) back.at(1)
            if (date.month == Month.JANUARY && date.dayOfMonth == 1) newYear.at(1)
            last = date
        }
        var days = 0; var yesterday: LocalDate? = null
        foodDays.filter { it <= today }.distinct().sorted().forEach { d -> days = if (yesterday == d.minusDays(1)) days + 1 else 1; yesterday = d; diary.reach(days.toDouble(), d) }
        newFoods.filter { it <= today }.sorted().forEachIndexed { i, d -> foods.reach(i + 1.0, d) }
        var goals = 0; var goalRow = 0; var walked = 0L; var before: LocalDate? = null
        steps.filter { it.date <= today && it.count > 0 }.sortedBy { it.date }.forEach { s ->
            walked += s.count; stepTotal.reach(walked.toDouble(), s.date); stepBest.reach(s.count.toDouble(), s.date)
            if (s.reached) {
                goalRow = if (before == s.date.minusDays(1)) goalRow + 1 else 1
                before = s.date
                goals++; stepGoal.reach(goals.toDouble(), s.date); stepRow.reach(goalRow.toDouble(), s.date)
            }
        }
    }

    /** What one workout earned, with the highest level it reached. */
    fun earnedIn(workout: Long): List<Pair<Badge, Int>> = all.mapNotNull { b -> b.reached.indexOfLast { it.workout == workout }.takeIf { it >= 0 }?.let { b to it + 1 } }
}
