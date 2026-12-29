package com.macrolog.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.macrolog.app.ui.BackBar

/** Health Connect links here from its permission screens. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val look = (application as App).repo.settings.prefs.value.look
        setThemedContent({ look }, look) {
            Scaffold { pad ->
                Column(Modifier.padding(pad)) {
                    BackBar("How RepMacro uses health data", ::finish)
                    Text(
                        "RepMacro writes the meals and workouts you log to Health Connect so other apps you choose can show them. " +
                            "It reads steps and active calories only to show them in the app.\n\n" +
                            "Health data is never uploaded, shared or used for ads. You can withdraw access at any time in Health Connect.",
                        Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}
