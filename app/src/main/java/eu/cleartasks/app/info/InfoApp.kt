package eu.cleartasks.app.info

import eu.cleartasks.app.R

/** What the shared info page (InfoScreen.kt) shows about this app. */
val ThisApp = InfoApp(
    name = "cleartasks",
    icon = R.drawable.ic_launcher_foreground,
    websiteLanguages = setOf("en", "de"),
    // From `gradlew :app:dependencies --configuration releaseRuntimeClasspath`.
    libraries = listOf(
        InfoLibrary("Jetpack Compose, Material 3", Apache2),
        InfoLibrary(
            "AndroidX Activity, Annotation, Arch Core, Autofill, Collection, Concurrent, Core, " +
                "Core RemoteViews, CustomView, DataStore, Emoji2, Graphics, Interpolator, Lifecycle, " +
                "NavigationEvent, ProfileInstaller, Room, SavedState, SQLite, Startup, Tracing, VersionedParcelable, " +
                "Window",
            Apache2,
        ),
        InfoLibrary("Kotlin Standard Library", Apache2),
        InfoLibrary("kotlinx.atomicfu, kotlinx.coroutines, kotlinx.serialization", Apache2),
        InfoLibrary("JetBrains Annotations", Apache2),
        InfoLibrary("Guava ListenableFuture", Apache2),
        InfoLibrary("JSpecify", Apache2),
        InfoLibrary("Okio", Apache2),
        InfoLibrary("Protocol Buffers (AndroidX DataStore)", Protobuf),
    ),
    // In English only, like the privacy policy.
    extraLegal = listOf(InfoLink(R.string.terms_of_use, "https://clearapps.eu/cleartasks/terms.html")),
)
