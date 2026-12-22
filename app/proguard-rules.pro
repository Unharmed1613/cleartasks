# State saved by one version of the app is restored by the next. It finds these classes of the
# libraries by name, which R8 would otherwise give anew in every build. The app's own state holds
# texts and numbers only; SavedStateTest lists what it finds.
-keepnames class androidx.compose.runtime.ParcelableSnapshotMutable*State
-keepnames class androidx.compose.ui.platform.ParcelableMapHolder
-keepnames class androidx.compose.material3.SheetValue
-keepnames class androidx.activity.result.ActivityResult
