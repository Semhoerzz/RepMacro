package com.macrolog.app

import android.app.Application
import com.macrolog.app.data.ExerciseLibrary
import com.macrolog.app.data.MacroDb
import com.macrolog.app.data.OpenFoodFacts
import com.macrolog.app.data.Repo
import com.macrolog.app.data.SettingsStore
import com.macrolog.app.data.Updater
import com.macrolog.app.data.Usda
import com.macrolog.app.health.Health
import com.macrolog.app.notify.LiveWorkout
import com.macrolog.app.notify.Notifier

class App : Application() {
    val health by lazy { Health(this) }
    val library by lazy { ExerciseLibrary(this) }
    val notifier by lazy { Notifier(this) }
    /** Installed just now rather than updated from an earlier version. */
    private val fresh by lazy { packageManager.getPackageInfo(packageName, 0).let { it.firstInstallTime == it.lastUpdateTime } }
    val repo by lazy {
        val db = MacroDb.open(this)
        Repo(db.dao(), db.training(), Usda(this), OpenFoodFacts(), health, SettingsStore(this, fresh))
    }
    val updater by lazy { Updater(this) }
    val live by lazy { LiveWorkout(this, repo, notifier) }
}
