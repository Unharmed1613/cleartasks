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
}
