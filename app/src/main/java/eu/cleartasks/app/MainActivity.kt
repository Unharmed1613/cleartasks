package eu.cleartasks.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import eu.cleartasks.app.ui.theme.clearColors
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClearTasksTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = clearColors.page) {}
            }
        }
    }

    // The process may live on for days, so its start alone is not every start of the app.
    override fun onStart() {
        super.onStart()
        val app = application as App
        app.scope.launch { app.reminders.refresh() }
    }
}
