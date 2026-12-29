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
                    REST -> if (!MainActivity.visible) app.notifier.showRestOver()
                    REMIND -> {
                        val r = Reminder.entries.find { it.name == intent.getStringExtra("reminder") } ?: return@launch
                        app.notifier.schedule(r, prefs)
                        if (!prefs.reminders.getValue(r).on) return@launch
                        val today = LocalDate.now()
                        val active = app.repo.training.active()?.let { app.repo.training.workout(it.id) }
                        messageFor(r, today, app.repo.dao.allOn(today), app.repo.training.recent() + listOfNotNull(active), prefs.goals, prefs.measures)
                            ?.let { app.notifier.show(r, it) }
                    }
                    else -> app.notifier.scheduleAll(prefs)
                }
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        const val REMIND = "com.macrolog.app.REMIND"
        const val REST = "com.macrolog.app.REST"
    }
}
