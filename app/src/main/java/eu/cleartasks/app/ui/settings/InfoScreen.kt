package eu.cleartasks.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import eu.cleartasks.app.BuildConfig
import eu.cleartasks.app.R
import eu.cleartasks.app.ui.theme.clearColors

const val SOURCE_URL = "https://github.com/Unharmed1613/cleartasks"

/** Google Play asks for this link in the app too. */
const val PRIVACY_URL = "https://clearapps.eu/cleartasks/privacy.html"

private const val APACHE = "Apache License 2.0"

/** What the app is built with, as its release classpath has it, and under which licence. */
private val LIBRARIES = listOf(
    "Jetpack Compose, Material 3" to APACHE,
    "AndroidX Activity, Annotation, Arch Core, Autofill, Collection, Concurrent, Core, " +
        "Core RemoteViews, CustomView, DataStore, Emoji2, Graphics, Interpolator, Lifecycle, " +
        "NavigationEvent, ProfileInstaller, Room, SavedState, SQLite, Startup, Tracing, VersionedParcelable, " +
        "Window" to APACHE,
    "Kotlin Standard Library" to APACHE,
    "kotlinx.atomicfu, kotlinx.coroutines, kotlinx.serialization" to APACHE,
    "JetBrains Annotations" to APACHE,
    "Guava ListenableFuture" to APACHE,
    "JSpecify" to APACHE,
    "Okio" to APACHE,
    "Protocol Buffers (AndroidX DataStore)" to "BSD 3-Clause",
)

/** Nothing happens without a browser; the address is there to read. */
fun openPage(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        // Not a fault of the app, and nothing it could put right.
    }
}

@Composable
fun InfoScreen(onBack: () -> Unit, onApacheLicense: () -> Unit, onBsdLicense: () -> Unit) {
    val context = LocalContext.current
    Subscreen(R.string.info, onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                Column {
                    Paragraph(stringResource(R.string.app_name))
                    Paragraph(stringResource(R.string.version, BuildConfig.VERSION_NAME))
                    SectionHeading(R.string.license)
                    Paragraph(stringResource(R.string.license_statement))
                    SettingRow(
                        title = stringResource(R.string.source_code),
                        value = SOURCE_URL,
                        onClick = { openPage(context, SOURCE_URL) },
                    )
                    SettingRow(
                        title = stringResource(R.string.privacy_policy),
                        value = PRIVACY_URL,
                        onClick = { openPage(context, PRIVACY_URL) },
                    )
                    SectionHeading(R.string.libraries)
                }
            }
            items(LIBRARIES) { (name, licence) -> Paragraph("$name\n$licence") }
            item { SettingRow(title = stringResource(R.string.license_apache), onClick = onApacheLicense) }
            item { SettingRow(title = stringResource(R.string.license_bsd), onClick = onBsdLicense) }
        }
    }
}

/**
 * The file breaks its lines for a wide page; the screen breaks them anew. Only a bullet keeps the
 * line to itself.
 */
internal fun licenseParagraphs(raw: String): List<String> = raw
    .split(Regex("\\n\\s*\\n"))
    .map {
        it.trim()
            .replace(Regex("\\s*\\n\\s*(?=\\* )"), "\n")
            .replace(Regex("[ \\t\\r]*\\n(?!\\* )\\s*"), " ")
    }
    .filter { it.isNotEmpty() }

/** A licence text that ships with the app, so that it can be read offline. */
@Composable
fun LicenseScreen(title: Int, text: Int, onBack: () -> Unit) {
    val resources = LocalResources.current
    val paragraphs = remember(text) {
        licenseParagraphs(resources.openRawResource(text).bufferedReader().use { it.readText() })
    }
    Subscreen(title, onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(paragraphs) { Paragraph(it) }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = clearColors.body,
    )
}
