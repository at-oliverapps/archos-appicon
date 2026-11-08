# ArchOS App Icon Switcher — Library & Gradle Plugin (`plugin` branch)

**ArchOS App Icon Switcher** is a zero-boilerplate dynamic launcher icon switching solution for Android. It combines a compile-time Android Gradle Plugin (`io.oliverapps.archos-plugin-appicon`) with a lightweight runtime library (`io.oliverapps:archos-appicon`) so consumer apps never have to manually maintain `<activity-alias>` blocks in `AndroidManifest.xml` or worry about vanishing launcher icons across app updates.

> Looking for a complete working example app? Switch to the **`demo`** branch.

---

## Artifacts

| Component | Group / ID | Artifact / Plugin ID | Version |
| :--- | :--- | :--- | :--- |
| **Runtime Library** | `io.oliverapps` | `archos-appicon` | `1.0.0` |
| **Gradle Plugin** | `io.oliverapps.archos-plugin-appicon` | `io.oliverapps:archos-plugin-appicon` | `1.0.0` |

---

## Key Features

- **Single Declarative Gradle DSL**: Define your default and alternate icons once in `app/build.gradle.kts` using `appIconSwitching { icons { create("...") { ... } } }`.
- **Automatic Launcher Activity Discovery & Manifest Transformation**: Uses the Android Gradle Plugin `SingleArtifact.MERGED_MANIFEST` Variant API (`TransformManifestForIconsTask` / `ManifestIconTransformer`) to:
  - Automatically locate your app's `MAIN`/`LAUNCHER` `<activity>` in the merged `AndroidManifest.xml` (no need to specify the activity class name manually).
  - Remove `android.intent.category.LAUNCHER` from the original `<activity>` so it doesn't duplicate the launcher icon.
  - Inject `<activity-alias>` entries (`<TargetActivity><PascalCaseKey>`) for every configured icon, enabling the default icon alias (`isDefault = true`) and disabling alternate aliases (`isDefault = false`) by default.
  - Inject `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT" ... />` so runtime auto-recovery and `revertToDefault` always know which component is the configured default icon.
- **Type-Safe Code Generation**: `GenerateAppIconsRegistryTask` generates `io.oliverapps.archos.appicon.generated.GeneratedAppIcons` containing `GeneratedAppIcons.all`, `GeneratedAppIcons.default`, and properties for every configured icon, automatically resolving resources against the consumer variant's `R` class namespace.
- **Deterministic Auto-Recovery**: Includes `AppIconAutoRecoveryProvider` (runs at process start before any `Activity`) and `AppIconPackageReplacedReceiver` (`MY_PACKAGE_REPLACED` broadcast on app update) to guarantee:
  - Existing users upgrading from a standard app to one using this library keep a working launcher icon.
  - Users whose active alternate icon alias is removed or renamed in a future app update are automatically restored to the **default** icon (never an arbitrary alphabetical alias).
  - If multiple aliases ever become active simultaneously, duplicate launcher icons are prevented automatically.
- **Paid/Subscription Feature Support**: Provides `AppIconManager.revertToDefault(context)` and `AppIconManager.isDefaultActive(context)` which read the manifest metadata directly and only require a `Context`—making it trivial to revert to the default icon from a billing manager or background worker when a subscription expires.

---

## Repository Structure

```text
.
├── archos-appicon/                       # Android Runtime Library (io.oliverapps:archos-appicon)
│   ├── build.gradle.kts
│   ├── consumer-rules.keep
│   └── src/main/
│       ├── AndroidManifest.xml           # Registers AppIconAutoRecoveryProvider & AppIconPackageReplacedReceiver
│       ├── keepRules/rules.keep
│       └── java/io/oliverapps/archos/appicon/runtime/
│           ├── AppIcon.kt                # Data model representing a launcher icon & alias component
│           ├── AppIconManager.kt         # Public API for switching, querying, and reverting icons
│           └── AppIconAutoRecoveryProvider.kt # Startup ContentProvider & MY_PACKAGE_REPLACED BroadcastReceiver
├── archos-plugin-appicon/                # Gradle Plugin Composite Build (io.oliverapps.archos-plugin-appicon)
│   ├── build.gradle.kts
│   ├── settings.gradle.kts               # Isolates plugin buildscript classpath from AGP Kotlin version
│   └── src/
│       ├── main/kotlin/io/oliverapps/archos/appicon/plugin/
│       │   ├── AppIconPlugin.kt                  # Entry point wiring Variant API tasks per Android variant
│       │   ├── AppIconExtension.kt               # Gradle DSL (appIconSwitching { icons { create(...) } })
│       │   ├── GenerateAppIconsRegistryTask.kt   # Generates GeneratedAppIcons.kt
│       │   ├── IconConfigInput.kt                # Serializable task input & default icon validation
│       │   ├── ManifestIconTransformer.kt        # DOM XML transformation for merged AndroidManifest.xml
│       │   ├── PascalCaseIdentifier.kt           # Identifier normalization for alias & Kotlin property names
│       │   └── TransformManifestForIconsTask.kt  # Cacheable Gradle task wrapping ManifestIconTransformer
│       └── test/kotlin/io/oliverapps/archos/appicon/plugin/
│           ├── AppIconPluginFunctionalTest.kt
│           ├── IconConfigTest.kt
│           └── ManifestIconTransformerTest.kt
├── build.gradle.kts
└── settings.gradle.kts
```

---

## Building & Publishing to Maven Local

To build and publish both the runtime library (`io.oliverapps:archos-appicon:1.0.0`) and the Gradle plugin (`io.oliverapps.archos-plugin-appicon:1.0.0`) to your local Maven repository (`~/.m2/repository`):

```bash
./gradlew publishToMavenLocal
```

To run the unit test suite for the plugin:

```bash
./gradlew :archos-plugin-appicon:test
```

---

## Consumer Integration Guide

Consumer applications only need **3 additions** in their project to use ArchOS App Icon Switcher:

### Step 1: Ensure `mavenLocal()` (or your Maven repository) is registered in `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal()
        google()
        mavenCentral()
    }
}
```

### Step 2: Apply the Plugin, Dependency, and `appIconSwitching {}` DSL in `app/build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.archos.plugin.appicon) // id("io.oliverapps.archos-plugin-appicon") version "1.0.0"
}

dependencies {
    implementation(libs.archos.appicon) // "io.oliverapps:archos-appicon:1.0.0"
}

appIconSwitching {
    icons {
        create("Default") {
            iconRes = "@mipmap/ic_launcher"
            roundIconRes = "@mipmap/ic_launcher_round"
            isDefault = true
        }
        create("Red") {
            iconRes = "@mipmap/ic_launcher_red"
            roundIconRes = "@mipmap/ic_launcher_red_round"
            isDefault = false
        }
        create("Blue") {
            iconRes = "@mipmap/ic_launcher_blue"
            roundIconRes = "@mipmap/ic_launcher_blue_round"
            isDefault = false
        }
        create("Yellow") {
            iconRes = "@mipmap/ic_launcher_yellow"
            roundIconRes = "@mipmap/ic_launcher_yellow_round"
            isDefault = false
        }
    }
}
```

> **Note**: Keep your `MainActivity` with its standard `MAIN` + `LAUNCHER` `<intent-filter>` in `src/main/AndroidManifest.xml`. The Gradle plugin automatically finds your launcher activity and transfers the `LAUNCHER` entry point to the generated `<activity-alias>` entries in the merged manifest.

---

### Step 3: Switch, Query, or Revert Icons in Kotlin

The Gradle plugin generates `io.oliverapps.archos.appicon.generated.GeneratedAppIcons` at compile time. Combine it with `AppIconManager`:

#### 1. Get all configured icons & the currently active icon
```kotlin
import io.oliverapps.archos.appicon.generated.GeneratedAppIcons
import io.oliverapps.archos.appicon.runtime.AppIconManager

val icons = GeneratedAppIcons.all
val activeIcon = AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default
```

#### 2. Switch to a target icon
```kotlin
AppIconManager.switchIcon(
    context = context,
    allIcons = GeneratedAppIcons.all,
    targetIcon = targetIcon,
    postpone = false // Optional (default = false). Pass true to defer if the app is in the foreground.
)
```

> **Postponing icon changes (`postpone = true`):**
> On Android, disabling the currently active `<activity-alias>` while the user has the app open can cause the launcher to close the foreground task. Passing `postpone = true` defers the `PackageManager` switch until the user leaves the app (or turns off the screen) if the app is currently in the foreground, or applies it immediately if the app is already in the background. While a switch is postponed, `AppIconManager.getActiveIcon(...)` and `AppIconManager.isDefaultActive(...)` immediately reflect the queued icon so your UI stays in sync.

#### 3. Revert to the default icon (e.g. when a paid subscription expires)
`revertToDefault` reads the plugin-injected manifest metadata directly (or accepts an optional `defaultIcon`), so you can call it from anywhere with a `Context`:
```kotlin
// Restores the default icon alias and disables all alternate icon aliases
AppIconManager.revertToDefault(
    context = context,
    postpone = false // Optional (default = false). Pass true to wait until the user leaves the app.
)

// Check whether the default icon is currently active
val isDefault: Boolean = AppIconManager.isDefaultActive(context)
```

#### 4. Lock icon switching during unsaved user work (`AppIconManager.lockSwitching(Boolean)`)
If the user is on a screen with unsaved state (such as composing a calendar event or editing a draft) and temporarily switches to another app (e.g., Messages at 23:59) while a midnight/background worker runs, you can lock all icon switches until the user finishes or exits that screen:
```kotlin
// Lock all icon switches (even if the user temporarily switches to another app)
AppIconManager.lockSwitching(true)

// Unlock once the user saves or closes the editor
AppIconManager.lockSwitching(false)
```
In Jetpack Compose, you can tie this directly to a screen's lifecycle with `DisposableEffect`:
```kotlin
@Composable
fun AddEventScreen() {
    DisposableEffect(Unit) {
        AppIconManager.lockSwitching(true)
        onDispose {
            AppIconManager.lockSwitching(false)
        }
    }
    // ...
}
```

---

## How Auto-Recovery Protects Your App

A common pitfall with Android `<activity-alias>` icon switching is that if a user's currently enabled alias is removed or renamed in an app update—or if an existing app adds this library in an update—the launcher icon can disappear from the home screen.

`archos-appicon` prevents this automatically without requiring any manual setup in `MainActivity.onCreate()`:

1. **Manifest Metadata Injection**:
   During build time, `ManifestIconTransformer` writes `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT" ... />` into `<application>` pointing to the configured default alias (`isDefault = true`, or the first declared icon if none is explicitly marked).

2. **Self-Healing Triggers**:
   - **`AppIconPackageReplacedReceiver`**: Listens for `Intent.ACTION_MY_PACKAGE_REPLACED` immediately after the APK is updated, running recovery right at install/update time even before the user opens the app.
   - **`AppIconAutoRecoveryProvider`**: A lightweight `ContentProvider` that executes during process initialization before any `Activity` is created.

3. **Deterministic Default Fallback**:
   - Queries `PackageManager` for currently active launcher components belonging to the app.
   - If **zero** launcher aliases are currently active (e.g., an active alias was removed or renamed in an update), it reads `DEFAULT_COMPONENT` and enables the **default** icon alias.
   - If **multiple** launcher aliases are active simultaneously (e.g., a new default alias was introduced while a user-selected alias was already explicitly enabled), it keeps the user's explicitly enabled alias and disables the rest to prevent duplicate icons.

---

## Use Cases Beyond Manual Selection

Because `AppIconManager.switchIcon(...)` and `AppIconManager.revertToDefault(...)` only require a standard `Context` (no `Activity` needed) and support `postpone = true`, you can safely trigger icon changes from a background `Service`, `WorkManager` `CoroutineWorker`, or `BroadcastReceiver` — even if the user happens to be browsing the app when the background job fires!

### 1. Dynamic Weather App Icon (`WorkManager` / `Service`)
Pre-define your weather condition icons (`Sunny`, `Rainy`, `Snowy`, `Stormy`, `ClearNight`, etc.) in `appIconSwitching { icons { ... } }`, and update the launcher icon periodically in the background whenever the weather condition changes:

```kotlin
class WeatherIconWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val condition = fetchCurrentWeatherCondition()
        val targetIcon = when (condition) {
            Weather.SUNNY -> GeneratedAppIcons.Sunny
            Weather.RAINY -> GeneratedAppIcons.Rainy
            Weather.SNOWY -> GeneratedAppIcons.Snowy
            Weather.STORMY -> GeneratedAppIcons.Stormy
            else -> GeneratedAppIcons.default
        }

        // Only update PackageManager if the weather icon actually changed
        val current = AppIconManager.getActiveIcon(applicationContext, GeneratedAppIcons.all)
        if (current?.id != targetIcon.id) {
            AppIconManager.switchIcon(
                context = applicationContext,
                allIcons = GeneratedAppIcons.all,
                targetIcon = targetIcon,
                postpone = true // If user is inside the app, wait until they leave
            )
        }
        return Result.success()
    }
}
```
> **Best Practice for Background Switching:**
> - **Pre-bundle condition icons at compile time**: Android requires `<activity-alias>` resources (`@mipmap/...`) to be declared in the APK at build time, so pre-define discrete condition icons (`Sunny`, `Cloudy`, `Rain`, `Snow`, etc.) rather than trying to draw arbitrary bitmaps at runtime.
> - **Avoid high-frequency updates**: Every icon switch broadcasts `ACTION_PACKAGE_CHANGED` to the home screen launcher to refresh its icons. Always guard with `if (current?.id != targetIcon.id)` and schedule periodic updates at reasonable intervals (e.g., every 1–3 hours).

### 2. Dynamic Calendar App Icon (Days 1–31)
A calendar app is one of the best use cases for `archos-appicon`. Normally, supporting 31 daily icons on Android requires manually writing and maintaining **31 `<activity-alias>` blocks** (~400 lines of XML) in `AndroidManifest.xml`.

Because `appIconSwitching` is a Kotlin Gradle DSL, you can generate all 31 aliases in a 7-line `for` loop in `app/build.gradle.kts`:

```kotlin
appIconSwitching {
    icons {
        for (day in 1..31) {
            create("Day$day") {
                iconRes = "@mipmap/ic_calendar_day_$day"
                roundIconRes = "@mipmap/ic_calendar_day_${day}_round"
                isDefault = (day == 1)
            }
        }
    }
}
```

Then, in a daily `BroadcastReceiver` (listening for `ACTION_DATE_CHANGED` / `ACTION_TIMEZONE_CHANGED` / `ACTION_TIME_CHANGED`) or midnight `WorkManager` job, switch to today's day-of-month icon with `postpone = true` so if the user is browsing the calendar at 23:59 → 00:00, the app won't abruptly close on them:

```kotlin
fun updateCalendarIconForToday(context: Context) {
    val dayOfMonth = LocalDate.now().dayOfMonth // 1..31
    val targetId = "Day$dayOfMonth"
    val targetIcon = GeneratedAppIcons.all.firstOrNull { it.id == targetId } ?: return

    val current = AppIconManager.getActiveIcon(context, GeneratedAppIcons.all)
    if (current?.id != targetIcon.id) {
        AppIconManager.switchIcon(
            context = context,
            allIcons = GeneratedAppIcons.all,
            targetIcon = targetIcon,
            postpone = true
        )
    }
}
```

### 3. Seasonal / Holiday Auto-Theming
Automatically switch the app icon to a holiday theme (`Christmas`, `Halloween`, `Easter`) from a background job or push notification, and call `AppIconManager.revertToDefault(context, postpone = true)` once the holiday ends.

### 4. Paid / Subscription Custom Icons
Allow premium subscribers to pick custom icons in settings, and call `AppIconManager.revertToDefault(context, postpone = true)` directly from your billing/entitlement manager if their subscription expires.



