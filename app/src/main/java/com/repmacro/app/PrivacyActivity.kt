package com.repmacro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.repmacro.app.ui.BackBar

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
                        "RepMacro writes the meals, workouts and weigh-ins you log to Health Connect so other apps you choose can show them. " +
                            "It reads steps, active calories, weight and body fat only to show them in the app and to keep your suggested goals up to date.\n\n" +
                            "What it reads from Health Connect is never uploaded, shared or used for ads. " +
                            "Only if you set up the assistant with Google's Gemini and let it see your diary, the food, workouts and goals you entered in RepMacro itself go to Google along with your questions.\n\n" +
                            "You can withdraw access at any time in Health Connect.",
                        Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}
