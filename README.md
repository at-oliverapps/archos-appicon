# ArchOS App Icon Switcher — Demo Application (`demo` branch)

This branch contains the standalone Android demo application for **ArchOS App Icon Switcher**. It demonstrates how an Android app integrates the `io.oliverapps.archos-plugin-appicon` Gradle plugin and `io.oliverapps:archos-appicon-compose` UI/runtime library to dynamically switch and schedule launcher icons at runtime using the zero-boilerplate `AppIconManager` API.

> Looking for the core runtime library and Gradle plugin source code? Switch to the **`plugin`** branch.  
> Looking for the Jetpack Compose UI library source code? Switch to the **`archos-appicon-compose`** branch.

---

## Purpose

The `demo` branch serves as:
1. **A Reference Integration**: Shows the exact minimal setup required in a consumer Android Compose app (`settings.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, and `AndroidManifest.xml`).
2. **An Interactive Testbed**:
   - **Immediate / Postponed Switching**: Jetpack Compose UI using Material 3 `ToggleButton`s (`AppIconToggleButton`) rendering icons with `AdaptiveAppIconImage` from `io.oliverapps:archos-appicon-compose` and bound to `AppIconManager.icons` and `AppIconManager.currentIcon`.
   - **Revert to Default**: Demonstrates resetting the launcher icon with `AppIconManager.currentIcon = null`.
   - **Freeze Switching**: Demonstrates locking/unlocking icon changes globally via `AppIconManager.lockIconSwitching`.
   - **Background Scheduling (`WorkManager`)**: A Material 3 `ModalBottomSheet` (`ScheduleIconChangeBottomSheet.kt`) with `DatePickerDialog` and `TimePicker` to queue an unlimited number of future icon changes via `ScheduledIconWorker`, and a `SwipeToDismissBox` list (`ScheduleListItemWithSwipeActions`) to cancel scheduled changes.

---

## Prerequisites

Because this demo consumes `io.oliverapps.archos-plugin-appicon:1.0.0`, `io.oliverapps:archos-appicon:1.0.0`, and `io.oliverapps:archos-appicon-compose:1.0.0` from `mavenLocal()`, publish the artifacts from the **`plugin`** and **`archos-appicon-compose`** branches to your local Maven repository (`~/.m2/repository`) first:

```bash
# 1. Publish core runtime library and Gradle plugin
git checkout plugin
./gradlew publishToMavenLocal

# 2. Publish Compose companion library
git checkout archos-appicon-compose
./gradlew publishToMavenLocal

# 3. Switch back to the demo branch
git checkout demo
```

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                  # Applies plugin, archos-appicon-compose dependency, and appIconSwitching {} DSL
│   └── src/main/
│       ├── AndroidManifest.xml           # Standard manifest with MainActivity (LAUNCHER intent-filter)
│       ├── java/io/oliverapps/archos/appiconswitcher/
│       │   ├── MainActivity.kt                  # Entry activity hosting App()
│       │   ├── App.kt                           # Main Compose screen (icon toggles, revert, freeze, scheduled list)
│       │   ├── components/
│       │   │   ├── AppIconToggleButton.kt       # ToggleButton rendering AdaptiveAppIconImage
│       │   │   ├── FreezeToggleButton.kt        # ToggleButton for AppIconManager.lockIconSwitching
│       │   │   └── ResetButton.kt               # OutlinedButton for AppIconManager.currentIcon = null
│       │   └── scheduling/
│       │       ├── ScheduleIconChangeBottomSheet.kt    # ModalBottomSheet & stateless SheetContent
│       │       ├── ScheduleListItem.kt                 # ListItem rendering AdaptiveAppIconImage
│       │       ├── ScheduleListItemWithSwipeActions.kt # SwipeToDismissBox wrapper
│       │       └── ScheduledIconWorker.kt              # WorkManager CoroutineWorker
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

### 1. Version Catalog (`gradle/libs.versions.toml`)

```toml
[versions]
archosAppIcon = "1.0.0"

[libraries]
archos-appicon-compose = { group = "io.oliverapps", name = "archos-appicon-compose", version.ref = "archosAppIcon" }

[plugins]
archos-plugin-appicon = { id = "io.oliverapps.archos-plugin-appicon", version.ref = "archosAppIcon" }
```

### 2. App Module Configuration (`app/build.gradle.kts`)

Because `io.oliverapps:archos-appicon-compose` declares `api("io.oliverapps:archos-appicon:1.0.0")`, adding `implementation(libs.archos.appicon.compose)` provides both the `AppIconManager` runtime API and the `AdaptiveAppIconImage` / `AppIconImage` composables:

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.archos.plugin.appicon)
}

dependencies {
    // ...
    implementation(libs.archos.appicon.compose)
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

---

## Runtime & Compose Usage in the Demo App

```kotlin
import io.oliverapps.archos.appicon.compose.AdaptiveAppIconImage
import io.oliverapps.archos.appicon.runtime.AppIconManager

// 1. Read all configured icons and the currently active icon
val icons = AppIconManager.icons
var activeIcon by remember {
    mutableStateOf(AppIconManager.currentIcon)
}

// 2. Render the adaptive launcher icon in Compose UI
AdaptiveAppIconImage(
    iconRes = appIcon.iconRes,
    contentDescription = appIcon.displayName
)

// 3. Switch to a selected icon (automatically postponed until user leaves the app)
AppIconManager.currentIcon = icon
activeIcon = AppIconManager.currentIcon

// 4. Revert back to the default icon using null
AppIconManager.currentIcon = null
activeIcon = AppIconManager.currentIcon // Immediately resolves to AppIconManager.defaultIcon

// 5. Freeze / unfreeze icon switching globally
AppIconManager.lockIconSwitching = freeze
```
