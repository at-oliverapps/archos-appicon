# ArchOS App Icon Switcher — Demo Application (`demo` branch)

This branch contains the standalone Android demo application for **ArchOS App Icon Switcher**. It demonstrates how an Android app integrates the `io.oliverapps.archos-plugin-appicon` Gradle plugin and `io.oliverapps:archos-appicon` runtime library to dynamically switch launcher icons at runtime and revert back to the default icon.

> Looking for the runtime library and Gradle plugin source code? Switch to the **`plugin`** branch.

---

## Purpose

The `demo` branch serves as:
1. **A Reference Integration**: Shows the exact minimal setup required in a consumer Android app (`settings.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, and `AndroidManifest.xml`).
2. **An Interactive Testbed**: Provides a Jetpack Compose UI using Material 3 `ToggleButton`s to test switching between multiple launcher icons (`Default`, `Red`, `Blue`, `Yellow`), inspecting the currently active icon, and reverting to the default launcher icon (`AppIconManager.revertToDefault`).

---

## Prerequisites

Because this demo consumes `io.oliverapps:archos-appicon:1.0.0` and `io.oliverapps.archos-plugin-appicon:1.0.0` from `mavenLocal()`, you must first publish the artifacts from the **`plugin`** branch to your local Maven repository (`~/.m2/repository`):

```bash
# 1. Checkout the plugin branch (or clone it in a separate directory)
git checkout plugin

# 2. Publish both the runtime library and Gradle plugin to Maven Local
./gradlew publishToMavenLocal
```

Once published to `mavenLocal()`, switch back to the `demo` branch:

```bash
git checkout demo
```

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                  # Applies plugin, runtime dependency, and appIconSwitching {} DSL
│   └── src/main/
│       ├── AndroidManifest.xml           # Standard manifest with MainActivity (LAUNCHER intent-filter)
│       ├── java/io/oliverapps/archos/appiconswitcher/
│       │   ├── MainActivity.kt           # Compose UI for switching & reverting launcher icons
│       │   └── AppIconImage.kt           # Helper composable to render adaptive/bitmap mipmap icons
│       └── res/
│           ├── mipmap-anydpi-v26/        # Adaptive icon XML definitions (Default, Red, Blue, Yellow)
│           └── mipmap-*/                 # Foreground/background & legacy WebP assets
├── gradle/
│   └── libs.versions.toml                # Version catalog defining archosAppIcon = "1.0.0"
├── build.gradle.kts
└── settings.gradle.kts                   # Configures mavenLocal() for plugin & dependency resolution
```

---

## How the Demo Is Configured

### 1. Repository Configuration (`settings.gradle.kts`)

`mavenLocal()` is included in both `pluginManagement` and `dependencyResolutionManagement` so Gradle can resolve the plugin and runtime library locally:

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

### 2. Version Catalog (`gradle/libs.versions.toml`)

```toml
[versions]
archosAppIcon = "1.0.0"

[libraries]
archos-appicon = { group = "io.oliverapps", name = "archos-appicon", version.ref = "archosAppIcon" }

[plugins]
archos-plugin-appicon = { id = "io.oliverapps.archos-plugin-appicon", version.ref = "archosAppIcon" }
```

### 3. App Module Configuration (`app/build.gradle.kts`)

In `app/build.gradle.kts`, only three things are needed:
1. Apply the `io.oliverapps.archos-plugin-appicon` plugin.
2. Add the `io.oliverapps:archos-appicon` dependency.
3. Configure the `appIconSwitching {}` block:

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.archos.plugin.appicon)
}

dependencies {
    // ...
    implementation(libs.archos.appicon)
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

At build time, the Gradle plugin automatically:
- Finds the launcher `<activity>` (`MainActivity`) in `AndroidManifest.xml` without needing its class name specified manually.
- Removes `android.intent.category.LAUNCHER` from `MainActivity` in the merged `AndroidManifest.xml`.
- Generates `GeneratedAppIcons` in `io.oliverapps.archos.appicon.generated` with strongly-typed `AppIcon` entries (`GeneratedAppIcons.all`, `GeneratedAppIcons.default`, `GeneratedAppIcons.Default`, `GeneratedAppIcons.Red`, `GeneratedAppIcons.Blue`, `GeneratedAppIcons.Yellow`).
- Injects an `<activity-alias>` for every configured icon (with the `isDefault = true` alias enabled by default and alternate aliases disabled).
- Injects `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT" ... />` so `AppIconAutoRecoveryProvider` and `AppIconManager.revertToDefault` always know which component is the default icon.

---

## Runtime Usage in `MainActivity.kt`

The demo UI in `MainActivity.kt` demonstrates three core operations:

1. **Reading the Currently Active Icon**:
   ```kotlin
   val icons = GeneratedAppIcons.all
   var activeIcon by remember {
       mutableStateOf(AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default)
   }
   ```

2. **Switching to a Selected Icon**:
   ```kotlin
   ToggleButton(
       buttonSize = ToggleButtonSize.Medium,
       checked = activeIcon.id == icon.id,
       onCheckedChange = {
           AppIconManager.switchIcon(
               context = context,
               allIcons = icons,
               targetIcon = icon,
               postpone = true // Optional (default = false). Defers switch until the user leaves the app.
           )
           activeIcon = AppIconManager.getActiveIcon(context, icons) ?: icon
       },
       icon = { AppIconImage(icon.iconRes, icon.displayName) },
       content = { Text(icon.displayName) }
   )
   ```

3. **Reverting to the Default Icon** (e.g., when a user's premium subscription ends or on manual reset):
   ```kotlin
   OutlinedButton(
       onClick = {
           AppIconManager.revertToDefault(
               context = context,
               postpone = true // Optional (default = false)
           )
           activeIcon = AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default
       }
   ) {
       Text("Revert to Default")
   }
   ```
   > Note: `AppIconManager.revertToDefault(context)` reads the manifest metadata injected by the plugin, so it can be called from anywhere with a `Context` (such as a billing manager or background worker) without needing to pass `GeneratedAppIcons`.

4. **Locking Icon Switches During Critical / Unsaved User Flows (`AppIconManager.lockSwitching(Boolean)`)**:
   If a user is composing an event or editing unsaved work and temporarily switches to another app (e.g. Messages) right when a midnight/background worker runs, you can lock all icon switches until the flow finishes:
   ```kotlin
   DisposableEffect(Unit) {
       AppIconManager.lockSwitching(true)
       onDispose {
           AppIconManager.lockSwitching(false)
       }
   }
   ```

---

## Building and Running the Demo

1. Open this branch in **Android Studio** or run from the terminal:
   ```bash
   ./gradlew assembleDebug
   ```
2. Install and run on an emulator or physical device:
   ```bash
   ./gradlew installDebug
   ```
3. Tap any icon toggle button in the app, return to the Android home screen / launcher, and observe the launcher icon update. Tap **Revert to Default** to restore the `Default` icon.

---

## Use Cases Beyond Manual Selection

Because `AppIconManager.switchIcon(...)` and `AppIconManager.revertToDefault(...)` only require a standard `Context` (no `Activity` needed) and support `postpone = true`, you can safely trigger icon changes from a background `Service`, `WorkManager` `CoroutineWorker`, or `BroadcastReceiver` — even if the user happens to be browsing the app when the background job fires!

### Example 1: Dynamic Weather App Icon (`WorkManager` / `Service`)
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

### Example 2: Dynamic Calendar App Icon (Days 1–31)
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

### Example 3: Seasonal / Holiday Auto-Theming
Automatically switch the app icon to a holiday theme (`Christmas`, `Halloween`, `Easter`) from a background job or push notification, and call `AppIconManager.revertToDefault(context, postpone = true)` once the holiday ends.

### Example 4: Paid / Subscription Custom Icons
Allow premium subscribers to pick custom icons in settings, and call `AppIconManager.revertToDefault(context, postpone = true)` directly from your billing/entitlement manager if their subscription expires.



