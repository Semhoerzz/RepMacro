package com.macrolog.app.notify

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.content.edit
import com.macrolog.app.data.Repo
import com.macrolog.app.data.Workout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Rest(val endsAt: Long, val total: Int)

/** What the notification of a running workout says. */
data class WorkoutStatus(val title: String, val text: String, val done: Int, val total: Int, val startedAt: Long, val restEndsAt: Long?)

fun statusOf(w: Workout, rest: Rest?, now: Long = System.currentTimeMillis()): WorkoutStatus {
    val sets = w.exercises.flatMap { e -> e.sets.mapIndexed { i, s -> Triple(e, i, s) } }
    val next = sets.firstOrNull { !it.third.done }?.let { (e, i, _) -> "${e.exercise.name}, set ${i + 1} of ${e.sets.size}" }
    val until = rest?.endsAt?.takeIf { it > now }
    val text = when {
        sets.isEmpty() -> "Add your first exercise"
        next == null -> "All sets done"
        until != null -> "Rest, then $next"
        else -> next
    }
    return WorkoutStatus(w.session.name, text, sets.count { it.third.done }, sets.size, w.session.startedAt, until)
}

/**
 * The workout in progress outside the app: a notification with the running time, the next set and the rest countdown.
 * Android 16 shows it as a Live Update (Samsung: Now Bar). The clock runs by itself, so nothing has to stay awake.
 */
class LiveWorkout(private val context: Context, private val repo: Repo, private val notifier: Notifier) {
    private val sp = context.getSharedPreferences("live", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private var shown: WorkoutStatus? = null
    // Kept on disk, because the buttons in the notification also work after Android closed the app.
    private val state = MutableStateFlow(Rest(sp.getLong("restEnds", 0), sp.getInt("restTotal", 1)).takeIf { it.endsAt > System.currentTimeMillis() })
    val rest: StateFlow<Rest?> = state

    fun startRest(r: Rest?) {
        sp.edit { putLong("restEnds", r?.endsAt ?: 0); putInt("restTotal", r?.total ?: 1) }
        state.value = r
        notifier.scheduleRest(r?.endsAt)
    }

    /** Null ends the rest. */
    fun changeRest(by: Int?) {
        val r = state.value ?: return
        startRest(if (by == null) null else r.copy(endsAt = maxOf(r.endsAt + by * 1000L, System.currentTimeMillis()), total = maxOf(r.total + by, 1)))
    }

    /** Someone who swipes it away doesn't want it back during this workout. */
    suspend fun dismissed() = lock.withLock {
        shown = null
        repo.training.active()?.let { sp.edit { putLong("dismissed", it.id) } }
    }

    /** Makes the notification match the workout. [again] posts it even if nothing changed. */
    suspend fun refresh(again: Boolean = false): Unit = lock.withLock {
        val w = repo.training.active()?.let { repo.training.workout(it.id) }
        val left = w?.let { it.session.startedAt + LONGEST_MS - System.currentTimeMillis() } ?: 0
        if (w == null || left <= 0 || !repo.settings.prefs.value.liveWorkout || sp.getLong("dismissed", 0) == w.session.id) {
            notifier.hideWorkout()
            shown = null
            return
        }
        val s = statusOf(w, state.value)
        if (again || s != shown) shown = s.takeIf { notifier.showWorkout(s, left) }
    }

    companion object {
        /** A workout nobody finished stops showing after this long. */
        const val LONGEST_MS = 8 * 3_600_000L

        /** Whether this phone knows Live Updates, and whether they are switched off for this app. */
        val supported get() = Build.VERSION.SDK_INT >= 36
        fun blocked(context: Context) = Build.VERSION.SDK_INT >= 36 && !context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
    }
}
