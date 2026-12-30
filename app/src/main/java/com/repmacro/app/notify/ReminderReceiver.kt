package com.repmacro.app.notify

import com.repmacro.app.data.earned
import com.repmacro.app.data.cardioKcal
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.repmacro.app.App
import com.repmacro.app.MainActivity
import com.repmacro.app.data.Reminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Fires reminders, and puts them back after a restart, an update or a clock change (all of which clear alarms). */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val pending: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = app.repo.settings.prefs.value
                when (intent.action) {
                    REST -> {
                        if (!MainActivity.visible) app.notifier.showRestOver()
                        app.live.refresh(again = true)
                    }
                    REST_MORE, REST_SKIP -> {
                        app.live.changeRest(if (intent.action == REST_MORE) 15 else null)
                        app.live.refresh()
                    }
                    DISMISSED -> app.live.dismissed()
                    REMIND -> {
                        val r = Reminder.entries.find { it.name == intent.getStringExtra("reminder") } ?: return@launch
                        app.notifier.schedule(r, prefs)
                        if (!prefs.reminders.getValue(r).on) return@launch
                        val today = LocalDate.now()
                        val active = app.repo.training.active()?.let { app.repo.training.workout(it.id) }
                        val workouts = app.repo.training.recent() + listOfNotNull(active)
                        messageFor(r, today, app.repo.dao.allOn(today), workouts, prefs.goals, prefs.measures, prefs.earned(null, workouts.cardioKcal(today)), app.repo.body.latest())
                            ?.let { app.notifier.show(r, it) }
                    }
                    else -> {
                        app.notifier.scheduleAll(prefs)
                        app.live.refresh(again = true)
                    }
                }
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        const val REMIND = "com.repmacro.app.REMIND"
        const val REST = "com.repmacro.app.REST"
        const val REST_MORE = "com.repmacro.app.REST_MORE"
        const val REST_SKIP = "com.repmacro.app.REST_SKIP"
        const val DISMISSED = "com.repmacro.app.WORKOUT_DISMISSED"
    }
}
