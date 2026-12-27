# ArchOS App Icon Switcher — Libraries & Gradle Plugin (`plugin` branch)

[![Maven Central](https://img.shields.io/maven-central/v/io.oliverapps/archos-appicon?label=Maven%20Central)](https://central.sonatype.com/namespace/io.oliverapps)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

**ArchOS App Icon Switcher** is a zero-boilerplate dynamic launcher icon switching solution for Android. It combines a compile-time Android Gradle Plugin (`io.oliverapps.archos-plugin-appicon`) with a lightweight runtime library (`io.oliverapps:archos-appicon`) and a Jetpack Compose UI companion library (`io.oliverapps:archos-appicon-compose`) so consumer apps never have to manually maintain `<activity-alias>` blocks in `AndroidManifest.xml`, pass `Context` around at runtime, or worry about vanishing launcher icons across app updates.

> Looking for a complete working example app? Switch to the **`demo`** branch.

---

## Artifacts

| Component | Group / ID | Artifact / Plugin ID | Version |
| :--- | :--- | :--- | :--- |
| **Runtime Library** | `io.oliverapps` | `archos-appicon` | `2.0.0` |
| **Compose Companion Library** | `io.oliverapps` | `archos-appicon-compose` *(transitively includes `archos-appicon` via `api()`)* | `2.0.0` |
| **Gradle Plugin** | `io.oliverapps.archos-plugin-appicon` | `io.oliverapps:archos-plugin-appicon` | `2.0.0` |

---

## Key Features

- **Zero-Boilerplate Runtime API (`AppIconManager`)**:
  - `AppIconManager.icons`: Read-only `List<AppIcon>` of all configured icons, automatically populated from `GeneratedAppIcons` and always available in the IDE even before the first build.
  - `AppIconManager.defaultIcon`: The configured default `AppIcon` (`isDefault = true`).
  - `AppIconManager.currentIcon`: Read the active icon, assign a new `AppIcon` to switch (postponed automatically if in foreground, applied immediately if in background), or assign `null` to reset to `defaultIcon`.
  - `AppIconManager.lockIconSwitching`: Set `true` to freeze icon switches while users compose unsaved work, and `false` to unfreeze.
  - **No `Context` parameters needed** — `AppIconAutoRecoveryProvider` auto-captures the application `Context` at startup, and `GeneratedAppIcons` self-registers its catalog on load.
- **Jetpack Compose UI Components (`archos-appicon-compose`)**:
  - `AdaptiveAppIconImage`: Renders a launcher icon resource with the device's native adaptive launcher mask applied.
  - `AppIconImage`: Renders an **unmasked**, full-bleed variant of the launcher icon (combining adaptive `background` and `foreground` layers without the system mask) so you can apply your own custom shapes or `Modifier.clip(...)`.
- **Single Declarative Gradle DSL**: Define your default and alternate icons once in `app/build.gradle.kts` using `appIconSwitching { icons { create("...") { ... } } }`, with optional `group("...") { ... }` blocks and inline `groups(...)` exposed on `AppIcon.groups` for paywall tiers, UI sections, and filtering.
- **Automatic Launcher Activity Discovery & Manifest Transformation**: Uses the Android Gradle Plugin `SingleArtifact.MERGED_MANIFEST` Variant API (`TransformManifestForIconsTask` / `ManifestIconTransformer`) to:
  - Automatically locate your app's `MAIN`/`LAUNCHER` `<activity>` in the merged `AndroidManifest.xml` (no need to specify the activity class name manually).
  - Remove `android.intent.category.LAUNCHER` from the original `<activity>` so it doesn't duplicate the launcher icon.
  - Inject `<activity-alias>` entries (`<TargetActivity><PascalCaseKey>`) for every configured icon, enabling the default icon alias (`isDefault = true`) and disabling alternate aliases (`isDefault = false`) by default.
  - Inject `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT" ... />` so runtime auto-recovery and default reset (`currentIcon = null`) always know which component is the configured default icon.
- **Type-Safe Code Generation**: `GenerateAppIconsRegistryTask` generates `io.oliverapps.archos.appicon.generated.GeneratedAppIcons` containing `GeneratedAppIcons.all`, `GeneratedAppIcons.Default`, `GeneratedAppIcons.keptResourceIds`, and named properties for every configured icon (`GeneratedAppIcons.Red`, `GeneratedAppIcons.Blue`, etc.), automatically resolving resources against the consumer variant's `R` class namespace and self-registering the catalog into `AppIconManager`.
- **Android Studio "Remove Unused Resources" & R8 Shrinking Protection**: `SyncAppIconKeepResourcesTask` (`AppIconKeepResourcesGenerator`) automatically generates and maintains `src/main/res/values/archos_appicon_keep.xml` with `tools:keep` entries for every configured `iconRes`, `roundIconRes`, and their transitive `<adaptive-icon>` background/foreground layers (`@drawable/*`, `@color/*`). Hooked into IDE Gradle Sync, `preBuild`, and `clean` (`finalizedBy`), so running **Refactor → Remove Unused Resources...** in Android Studio — even immediately after **Build → Clean Project** — never deletes your launcher icon resources.
- **Deterministic Auto-Recovery**: Includes `AppIconAutoRecoveryProvider` (runs at process start before any `Activity`) and `AppIconPackageReplacedReceiver` (`MY_PACKAGE_REPLACED` broadcast on app update) to guarantee:
  - Existing users upgrading from a standard app to one using this library keep a working launcher icon.
  - Users whose active alternate icon alias is removed or renamed in a future app update are automatically restored to the **default** icon (never an arbitrary alphabetical alias).
  - If multiple aliases ever become active simultaneously, duplicate launcher icons are prevented automatically.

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
│           ├── AppIconManager.kt         # Public API: icons, defaultIcon, currentIcon, lockIconSwitching
│           └── AppIconAutoRecoveryProvider.kt # Startup ContentProvider & MY_PACKAGE_REPLACED BroadcastReceiver
├── archos-appicon-compose/               # Jetpack Compose Companion Library (io.oliverapps:archos-appicon-compose)
│   ├── build.gradle.kts                  # Exposes :archos-appicon transitively via api()
│   ├── consumer-rules.keep
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── keepRules/rules.keep
│       └── java/io/oliverapps/archos/appicon/compose/
│           ├── AdaptiveAppIconImage.kt   # Masked launcher icon composable (system adaptive mask)
│           └── AppIconImage.kt           # Unmasked full-bleed launcher icon composable (custom clipping)
├── archos-plugin-appicon/                # Gradle Plugin Composite Build (io.oliverapps.archos-plugin-appicon)
│   ├── build.gradle.kts
│   ├── settings.gradle.kts               # Isolates plugin buildscript classpath from AGP Kotlin version
│   └── src/
│       ├── main/kotlin/io/oliverapps/archos/appicon/plugin/
│       │   ├── AppIconPlugin.kt                  # Entry point wiring Variant API tasks per Android variant
│       │   ├── AppIconExtension.kt               # Gradle DSL (appIconSwitching { icons { create(...) } })
│       │   ├── AppIconKeepResourcesGenerator.kt  # Generates tools:keep XML including adaptive icon layers
│       │   ├── GenerateAppIconsRegistryTask.kt   # Generates GeneratedAppIcons.kt with auto-registration
│       │   ├── IconConfigInput.kt                # Serializable task input & default icon validation
│       │   ├── ManifestIconTransformer.kt        # DOM XML transformation for merged AndroidManifest.xml
│       │   ├── PascalCaseIdentifier.kt           # Identifier normalization for alias & Kotlin property names
│       │   ├── SyncAppIconKeepResourcesTask.kt   # Keeps src/main/res/values/archos_appicon_keep.xml synced across clean & build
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

To build and publish the runtime library (`io.oliverapps:archos-appicon:2.0.0`), the Compose companion library (`io.oliverapps:archos-appicon-compose:2.0.0`), and the Gradle plugin (`io.oliverapps.archos-plugin-appicon:2.0.0`) to your local Maven repository (`~/.m2/repository`):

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

### Step 1: Ensure `mavenLocal()` (or Maven Central) is registered in `settings.gradle.kts`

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
    alias(libs.plugins.archos.plugin.appicon) // id("io.oliverapps.archos-plugin-appicon") version "2.0.0"
}

dependencies {
    // Use archos-appicon-compose for Jetpack Compose apps (includes archos-appicon automatically via api()),
    // or archos-appicon for non-Compose apps:
    implementation(libs.archos.appicon.compose) // "io.oliverapps:archos-appicon-compose:2.0.0"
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
        }
        create("Blue") {
            iconRes = "@mipmap/ic_launcher_blue"
            roundIconRes = "@mipmap/ic_launcher_blue_round"
        }
        create("Yellow") {
            iconRes = "@mipmap/ic_launcher_yellow"
            roundIconRes = "@mipmap/ic_launcher_yellow_round"
        }
    }
}
```

> **Note**: `isDefault` defaults to `false`, so you only need to set `isDefault = true` on your default icon (if omitted on all icons, the first declared icon becomes the default). Keep your `MainActivity` with its standard `MAIN` + `LAUNCHER` `<intent-filter>` in `src/main/AndroidManifest.xml` — the Gradle plugin automatically finds your launcher activity and transfers the `LAUNCHER` entry point to the generated `<activity-alias>` entries in the merged manifest.

#### Optional: Grouping Icons (Paywall Tiers, Themes & Sections)

You can assign icons to one or more groups using `group("...") { ... }` blocks, inline `groups(...)`, or both mixed together:

```kotlin
appIconSwitching {
    icons {
        create("Default") {
            iconRes = "@mipmap/ic_launcher"
            isDefault = true
        }
        create("Classic") {
            iconRes = "@mipmap/ic_launcher_classic"
            groups("free")
        }
        group("plus") {
            create("Gold") {
                iconRes = "@mipmap/ic_launcher_gold"
            }
            group("seasonal") {
                create("WinterGold") {
                    iconRes = "@mipmap/ic_launcher_winter_gold"
                    // belongs to both "plus" and "seasonal"
                }
            }
            create("PatronGold") {
                iconRes = "@mipmap/ic_launcher_patron_gold"
                groups("patreon") // belongs to both "plus" and "patreon"
            }
        }
    }
}
```

At runtime, every `AppIcon` exposes `icon.groups: Set<String>` (defaulting to `emptySet()`), making paywall filtering and sectioned pickers trivial:

```kotlin
val paidIcons = AppIconManager.icons.filter { "plus" in it.groups || "patreon" in it.groups }
```

---

### Step 3: Switch, Query, or Revert Icons in Kotlin

Everything is accessible directly on `AppIconManager` — no `Context` parameter required:

```kotlin
import io.oliverapps.archos.appicon.runtime.AppIconManager

// 1. Reading all configured icons & the currently active icon
val allIcons = AppIconManager.icons
val defaultIcon = AppIconManager.defaultIcon
val activeIcon = AppIconManager.currentIcon

// 2. Switching icon (safely postponed if in foreground, immediate if in background)
AppIconManager.currentIcon = selectedIcon // or GeneratedAppIcons.Red

// 3. Resetting back to default icon
AppIconManager.currentIcon = null
// Note: Reading AppIconManager.currentIcon immediately after setting null returns AppIconManager.defaultIcon!

// 4. Freezing switches during critical/unsaved UI flow
DisposableEffect(Unit) {
    AppIconManager.lockIconSwitching = true
    onDispose {
        AppIconManager.lockIconSwitching = false
    }
}
```

> **Automatic Foreground Postponing:**
> On Android, disabling the currently active `<activity-alias>` while the user has the app open can cause the launcher to close the foreground task. Setting `AppIconManager.currentIcon = ...` automatically defers the `PackageManager` switch until the user voluntarily leaves the app if the app is currently in the foreground, or applies it immediately if the app is already in the background. While a switch is queued, reading `AppIconManager.currentIcon` immediately returns the pending `AppIcon` (or `AppIconManager.defaultIcon` when reset via `null`) so your UI stays in sync.

---

### Step 4: Render Launcher Icons in Jetpack Compose (`archos-appicon-compose`)

#### 1. `AdaptiveAppIconImage` (System Launcher Mask)
Renders the icon exactly as the device's OEM launcher shapes it (circle, squircle, teardrop, etc.):

```kotlin
import io.oliverapps.archos.appicon.compose.AdaptiveAppIconImage

AdaptiveAppIconImage(
    iconRes = icon.iconRes,
    contentDescription = icon.displayName,
    size = 48.dp
)
```

#### 2. `AppIconImage` (Unmasked / Custom Shape)
Renders the adaptive icon's `background` and `foreground` layers **unmasked** and full-bleed so you can clip or shape the icon yourself:

```kotlin
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.oliverapps.archos.appicon.compose.AppIconImage

AppIconImage(
    iconRes = icon.iconRes,
    contentDescription = icon.displayName,
    size = 48.dp,
    modifier = Modifier.clip(RoundedCornerShape(12.dp))
)
```

---

## How Auto-Recovery Protects Your App

A common pitfall with Android `<activity-alias>` icon switching is that if a user's currently enabled alias is removed or renamed in an app update—or if an existing app adds this library in an update—the launcher icon can disappear from the home screen.

`archos-appicon` prevents this automatically without requiring any manual setup in `MainActivity.onCreate()`:

1. **Manifest Metadata Injection**:
   During build time, `ManifestIconTransformer` writes `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT" ... />` into `<application>` pointing to the configured default alias (`isDefault = true`, or the first declared icon if none is explicitly marked).

2. **Self-Healing Triggers**:
   - **`AppIconPackageReplacedReceiver`**: Listens for `Intent.ACTION_MY_PACKAGE_REPLACED` immediately after the APK is updated, running recovery right at install/update time even before the user opens the app.
   - **`AppIconAutoRecoveryProvider`**: A lightweight `ContentProvider` that executes during process initialization before any `Activity` is created, auto-capturing the application `Context` and verifying launcher state.

3. **Deterministic Default Fallback**:
   - Queries `PackageManager` for currently active launcher components belonging to the app.
   - If **zero** launcher aliases are currently active (e.g., an active alias was removed or renamed in an update), it reads `DEFAULT_COMPONENT` and enables the **default** icon alias.
   - If **multiple** launcher aliases are active simultaneously (e.g., a new default alias was introduced while a user-selected alias was already explicitly enabled), it keeps the user's explicitly enabled alias and disables the rest to prevent duplicate icons.

---

## Use Cases Beyond Manual Selection

Because `AppIconManager.currentIcon` requires no `Context` or `Activity` and automatically postpones switches when the app is in the foreground, you can safely trigger icon changes from a background `Service`, `WorkManager` `CoroutineWorker`, or `BroadcastReceiver` — even if the user happens to be browsing the app when the background job fires!

### 1. Dynamic Weather App Icon (`WorkManager` / `Service`)
Pre-define your weather condition icons (`Sunny`, `Rainy`, `Snowy`, `Stormy`, `ClearNight`, etc.) in `appIconSwitching { icons { ... } }`, and update the launcher icon periodically in the background whenever the weather condition changes:

```kotlin
class WeatherIconWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val condition = fetchCurrentWeatherCondition()
        AppIconManager.currentIcon = when (condition) {
            Weather.SUNNY -> GeneratedAppIcons.Sunny
            Weather.RAINY -> GeneratedAppIcons.Rainy
            Weather.SNOWY -> GeneratedAppIcons.Snowy
            Weather.STORMY -> GeneratedAppIcons.Stormy
            else -> null // Reverts to default
        }
        return Result.success()
    }
}
```

### 2. Dynamic Calendar App Icon (Days 1–31)
Because `appIconSwitching` is a Kotlin Gradle DSL, you can generate all 31 daily aliases (`GeneratedAppIcons.DayOne` through `GeneratedAppIcons.DayThirtyOne`) in a 7-line `for` loop in `app/build.gradle.kts`:

```kotlin
appIconSwitching {
    icons {
        for (day in 1..31) {
            create("Day $day") {
                iconRes = "@mipmap/ic_calendar_day_$day"
                roundIconRes = "@mipmap/ic_calendar_day_${day}_round"
                isDefault = (day == 1)
            }
        }
    }
}
```

Then, in a daily `BroadcastReceiver` or midnight `WorkManager` job, switch to today's day-of-month icon in a single line using `AppIconManager.icons`:

```kotlin
fun updateCalendarIconForToday() {
    val dayOfMonth = LocalDate.now().dayOfMonth // 1..31
    AppIconManager.currentIcon = AppIconManager.icons.firstOrNull { it.displayName == "Day $dayOfMonth" }
}
```

### 3. Seasonal / Holiday Auto-Theming
Automatically switch the app icon to a holiday theme (`GeneratedAppIcons.Christmas`, `GeneratedAppIcons.Halloween`) from a background job or push notification, and set `AppIconManager.currentIcon = null` once the holiday ends.

### 4. Paid / Subscription Custom Icons
Organize icons into entitlement groups (`group("plus") { ... }`, `groups("patreon")`) so your settings picker can lock or filter them cleanly, and automatically revert if a subscription expires:

```kotlin
val plusIcons = AppIconManager.icons.filter { "plus" in it.groups }

// Automatically revert if a user's Plus subscription expires:
val current = AppIconManager.currentIcon
if (current != null && "plus" in current.groups && !userHasPlus) {
    AppIconManager.currentIcon = null
}
```
