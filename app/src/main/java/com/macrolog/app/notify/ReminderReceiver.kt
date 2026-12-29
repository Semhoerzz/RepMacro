package com.macrolog.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.macrolog.app.App
import com.macrolog.app.MainActivity
import com.macrolog.app.data.Reminder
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
                        messageFor(r, today, app.repo.dao.allOn(today), app.repo.training.recent() + listOfNotNull(active), prefs.goals, prefs.measures)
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
        const val REMIND = "com.macrolog.app.REMIND"
        const val REST = "com.macrolog.app.REST"
        const val REST_MORE = "com.macrolog.app.REST_MORE"
        const val REST_SKIP = "com.macrolog.app.REST_SKIP"
        const val DISMISSED = "com.macrolog.app.WORKOUT_DISMISSED"
    }
}
