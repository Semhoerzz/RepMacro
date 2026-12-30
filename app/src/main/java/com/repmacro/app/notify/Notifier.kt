package com.repmacro.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.repmacro.app.MainActivity
import com.repmacro.app.R
import com.repmacro.app.data.Entry
import com.repmacro.app.data.Goals
import com.repmacro.app.data.Measures
import com.repmacro.app.data.Muscle
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.Reminder
import com.repmacro.app.data.Volume
import com.repmacro.app.data.WeighIn
import com.repmacro.app.data.Workout
import com.repmacro.app.data.fmtG
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.lastDays
import com.repmacro.app.data.muscleSets
import com.repmacro.app.data.total
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class Message(val title: String, val text: String, val open: String)

/** Next time a reminder is due, strictly after now. */
fun nextTime(minute: Int, days: Set<DayOfWeek>, now: LocalDateTime): LocalDateTime? =
    (0L..7L).map { now.toLocalDate().plusDays(it).atTime(minute / 60, minute % 60) }.firstOrNull { it > now && it.dayOfWeek in days }

/** What to say, or null when the reminder has nothing useful to add. [extra] is what cardio adds to the goal. */
fun messageFor(r: Reminder, today: LocalDate, entries: List<Entry>, workouts: List<Workout>, goals: Goals, units: Measures = Measures.METRIC, extra: Double = 0.0, weighed: WeighIn? = null): Message? {
    if (r == Reminder.WEIGH_IN) return if (weighed?.date == today) null else Message(
        "Time for your weekly weigh-in", if (weighed == null) "Best in the morning, before breakfast." else "Last time it was ${units.weighText(weighed.kg)}. Weigh the same way as then.", "weigh",
    )
    val n = entries.map { it.nutrients }.total()
    val budget = goals.kcal + extra
    val kcalLeft = budget - n.kcal
    val proteinLeft = goals.protein - n.protein
    r.meal?.let { meal ->
        if (entries.any { it.meal == meal }) return null
        val left = if (kcalLeft > 0) units.energyText(kcalLeft) + (if (proteinLeft > 0) " and ${fmtG(proteinLeft)} g protein" else "") + " left today." else "You've reached today's energy goal."
        return Message("Log your ${meal.label.lowercase()}", left, "meal:${meal.name}")
    }
    if (r == Reminder.SUMMARY) {
        if (entries.isEmpty()) return Message("Nothing logged today", "Add what you remember while it's fresh.", "diary")
        val kcal = if (kcalLeft >= 0) "${units.energyText(kcalLeft)} under" else "${units.energyText(-kcalLeft)} over"
        val protein = if (proteinLeft > 0) "${fmtG(proteinLeft)} g protein to go" else "protein goal reached"
        return Message("${fmtInt(units.energy(n.kcal))} of ${units.energyText(budget)} today", "$kcal, $protein.", "diary")
    }
    // Workout: stay quiet if they already trained or are training now.
    if (workouts.any { it.session.date == today }) return null
    val sets = muscleSets(workouts.lastDays(7, today))
    val behind = Muscle.entries.filter { (sets[it] ?: 0.0) < Volume.GROWTH }.sortedBy { sets[it] ?: 0.0 }.take(3)
    val text = if (behind.isEmpty() || sets.isEmpty()) "Your session is waiting." else "Least trained this week: ${behind.joinToString { it.label.lowercase() }}."
    return Message("Time to train", text, "workout")
}

class Notifier(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    val allowed: Boolean
        get() = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun scheduleAll(prefs: Prefs) = Reminder.entries.forEach { schedule(it, prefs) }

    fun schedule(r: Reminder, prefs: Prefs) {
        val pi = alarm(ReminderReceiver.REMIND, r.name, r.ordinal)
        val p = prefs.reminders.getValue(r)
        val days = when (r) { Reminder.WORKOUT -> prefs.trainingDays; Reminder.WEIGH_IN -> setOf(prefs.weighDay); else -> DayOfWeek.entries.toSet() }
        val at = if (p.on) nextTime(p.minute, days, LocalDateTime.now()) else null
        if (at == null) alarms.cancel(pi) else set(at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    fun scheduleRest(at: Long?) {
        val pi = alarm(ReminderReceiver.REST, null, 100)
        if (at == null) {
            alarms.cancel(pi)
            NotificationManagerCompat.from(context).cancel(REST_ID)
        } else set(at, pi)
    }

    private fun set(at: Long, pi: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun alarm(action: String, reminder: String?, code: Int) = PendingIntent.getBroadcast(
        context, code,
        Intent(context, ReminderReceiver::class.java).setAction(action).putExtra("reminder", reminder),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun show(r: Reminder, m: Message) = post(r.ordinal + 1, "reminders", m)
    fun showRestOver() = post(REST_ID, "rest", Message("Rest's over", "Time for your next set.", "workout"))

    fun hideWorkout() = NotificationManagerCompat.from(context).cancel(LIVE_ID)

    /** False when Android doesn't let the app show notifications. */
    @Suppress("MissingPermission") // checked through `allowed`
    fun showWorkout(s: WorkoutStatus, timeoutMs: Long): Boolean {
        if (!allowed) return false
        val nm = NotificationManagerCompat.from(context)
        // Silent, but not in the "silent" group, which many phones keep off the lock screen.
        nm.createNotificationChannel(
            NotificationChannel("workout", "Workout in progress", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false); setShowBadge(false) },
        )
        val resting = s.restEndsAt != null
        val b = NotificationCompat.Builder(context, "workout")
            .setSmallIcon(R.drawable.ic_notify).setColor(BLUE)
            .setContentTitle(s.title).setContentText(s.text)
            .setContentIntent(open(LIVE_ID, "workout")).setDeleteIntent(alarm(ReminderReceiver.DISMISSED, null, LIVE_ID))
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true).setOnlyAlertOnce(true).setTimeoutAfter(timeoutMs)
            .setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(resting).setWhen(s.restEndsAt ?: s.startedAt)
            // Android 16: also in the status bar and at the top of the lock screen. Earlier versions ignore it.
            .setRequestPromotedOngoing(true)
        if (s.total > 0) b.setProgress(s.total, s.done, false).setSubText("${s.done} of ${s.total} sets")
        if (resting) {
            b.addAction(0, "+15 s", alarm(ReminderReceiver.REST_MORE, null, 102))
            b.addAction(0, "Skip rest", alarm(ReminderReceiver.REST_SKIP, null, 103))
        }
        var n = b.build()
        // The first Android 16 only takes colorized ones as Live Updates, later versions only the others. So ask the phone.
        if (Build.VERSION.SDK_INT >= 36 && !n.hasPromotableCharacteristics()) n = b.setColorized(true).build()
        nm.notify(LIVE_ID, n)
        return true
    }

    private fun open(id: Int, where: String) = PendingIntent.getActivity(
        context, id, Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN, where).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    @Suppress("MissingPermission") // checked through `allowed`
    private fun post(id: Int, channel: String, m: Message) {
        if (!allowed) return
        val nm = NotificationManagerCompat.from(context)
        nm.createNotificationChannel(NotificationChannel("reminders", "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel("rest", "Rest timer", NotificationManager.IMPORTANCE_HIGH))
        nm.notify(
            id,
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notify).setColor(BLUE)
                .setContentTitle(m.title).setContentText(m.text)
                .setContentIntent(open(id, m.open)).setAutoCancel(true)
                .setPriority(if (channel == "rest") NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .build(),
        )
    }

    private companion object {
        const val REST_ID = 100
        const val LIVE_ID = 101
        const val BLUE = 0xFF6C9EF8.toInt()
    }
}
