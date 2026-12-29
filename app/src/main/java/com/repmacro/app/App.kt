package com.repmacro.app

import android.app.Application
import com.repmacro.app.data.ExerciseLibrary
import com.repmacro.app.data.MacroDb
import com.repmacro.app.data.OpenFoodFacts
import com.repmacro.app.data.Pictures
import com.repmacro.app.data.Repo
import com.repmacro.app.data.SettingsStore
import com.repmacro.app.data.Updater
import com.repmacro.app.data.Usda
import com.repmacro.app.health.Health
import com.repmacro.app.notify.LiveWorkout
import com.repmacro.app.notify.Notifier
import com.repmacro.app.scale.ScaleReader

class App : Application() {
    val health by lazy { Health(this) }
    val library by lazy { ExerciseLibrary(this) }
    val notifier by lazy { Notifier(this) }
    /** Installed just now rather than updated from an earlier version. */
    private val fresh by lazy { packageManager.getPackageInfo(packageName, 0).let { it.firstInstallTime == it.lastUpdateTime } }
    val repo by lazy {
        val db = MacroDb.open(this)
        Repo(db.dao(), db.training(), db.body(), Usda(this), OpenFoodFacts(), health, SettingsStore(this, fresh))
    }
    val pictures by lazy { Pictures(this) }
    val scale by lazy { ScaleReader(this) }
    val updater by lazy { Updater(this) }
    val live by lazy { LiveWorkout(this, repo, notifier) }
}
