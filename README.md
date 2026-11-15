# ArchOS App Icon Switcher — Demo Application (`demo` branch)

This branch contains the standalone Android demo application for **ArchOS App Icon Switcher**. It demonstrates how an Android app integrates the `io.oliverapps.archos-plugin-appicon` Gradle plugin and `io.oliverapps:archos-appicon` runtime library to dynamically switch and schedule launcher icons at runtime using the zero-boilerplate `AppIconManager` API.

> Looking for the runtime library and Gradle plugin source code? Switch to the **`plugin`** branch.

---

## Purpose

The `demo` branch serves as:
1. **A Reference Integration**: Shows the exact minimal setup required in a consumer Android app (`settings.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, and `AndroidManifest.xml`).
2. **An Interactive Testbed**:
   - **Immediate / Postponed Switching**: Jetpack Compose UI using Material 3 `ToggleButton`s bound to `AppIconManager.icons` and `AppIconManager.currentIcon`.
   - **Revert to Default**: Demonstrates resetting the launcher icon with `AppIconManager.currentIcon = null`.
   - **Freeze Switching**: Demonstrates locking/unlocking icon changes globally via `AppIconManager.lockIconSwitching`.
   - **Background Scheduling (`WorkManager`)**: A Material 3 `ModalBottomSheet` (`ScheduleIconChangeBottomSheet.kt`) with `DatePickerDialog` and `TimePicker` to queue an unlimited number of future icon changes via `ScheduledIconWorker`, and a `SwipeToDismissBox` list to cancel scheduled changes.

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
│       │   ├── MainActivity.kt                  # Entry activity hosting App()
│       │   ├── App.kt                           # Main Compose screen (icon toggles, revert, freeze, scheduled list)
│       │   ├── ScheduleIconChangeBottomSheet.kt # ModalBottomSheet & stateless SheetContent for scheduling
│       │   ├── ScheduledIconWorker.kt           # WorkManager CoroutineWorker for background icon switching
│       │   └── AppIconImage.kt                  # Helper composable to render adaptive/bitmap mipmap icons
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
- Generates `GeneratedAppIcons` in `io.oliverapps.archos.appicon.generated` with strongly-typed `AppIcon` entries (`GeneratedAppIcons.Default`, `GeneratedAppIcons.Red`, `GeneratedAppIcons.Blue`, `GeneratedAppIcons.Yellow`, `GeneratedAppIcons.all`) and an `init` block that self-registers the catalog into `AppIconManager.icons`.
- Injects an `<activity-alias>` for every configured icon (with the `isDefault = true` alias enabled by default and alternate aliases disabled).
- Injects `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT" ... />` so `AppIconAutoRecoveryProvider` and `AppIconManager.currentIcon = null` always know which component is the default icon.

---

## Runtime Usage in the Demo App

The demo UI in `App.kt`, `ScheduleIconChangeBottomSheet.kt`, and `ScheduledIconWorker.kt` only needs to import `AppIconManager` — no `Context` parameter or `GeneratedAppIcons` import required:

```kotlin
import io.oliverapps.archos.appicon.runtime.AppIconManager

// 1. Read all configured icons and the currently active icon
val icons = AppIconManager.icons
var activeIcon by remember {
    mutableStateOf(AppIconManager.currentIcon)
}

// 2. Switch to a selected icon (automatically postponed until user leaves the app)
AppIconManager.currentIcon = icon
activeIcon = AppIconManager.currentIcon

// 3. Revert back to the default icon using null
AppIconManager.currentIcon = null
activeIcon = AppIconManager.currentIcon // Immediately resolves to AppIconManager.defaultIcon

// 4. Freeze / unfreeze icon switching globally
AppIconManager.lockIconSwitching = freeze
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
3. Tap any icon toggle button in the app, return to the Android home screen / launcher, and observe the launcher icon update. Tap **Revert to Default** to restore the `Default` icon, or tap **+ Add Schedule** to queue future icon changes with `WorkManager`.
