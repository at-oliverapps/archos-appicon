# Changelog

All notable changes to **ArchOS App Icon Switcher** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.0.0] - 2026-12-27

### Added
- **Icon Grouping (`group` / `groups`)**:
  - **`archos-appicon` (`io.oliverapps:archos-appicon:2.0.0`)**: Added `groups: Set<String> = emptySet()` to `AppIcon` so apps can filter icons by paywall tier, entitlement, or UI section (e.g., `AppIconManager.icons.filter { "plus" in it.groups }`).
  - **`archos-plugin-appicon` (`io.oliverapps.archos-plugin-appicon:2.0.0`)**: Added support for both block-level `group("...") { ... }` (including nested and multi-group blocks) and inline `groups("...", ...)` / `groups = setOf(...)` inside `appIconSwitching { icons { ... } }`, validated at build time and emitted into `GeneratedAppIcons`.

## [1.0.0] - 2026-12-01

### Added
- **`archos-plugin-appicon` (`io.oliverapps.archos-plugin-appicon:1.0.0`)**:
  - Declarative `appIconSwitching { icons { create("...") { ... } } }` Gradle DSL for defining default and alternate launcher icons.
  - Automatic `MAIN` / `LAUNCHER` `<activity>` discovery and merged `AndroidManifest.xml` transformation via AGP's `SingleArtifact.MERGED_MANIFEST` Variant API (`TransformManifestForIconsTask`).
  - Automatic injection of `<activity-alias>` entries and `io.oliverapps.archos.appicon.DEFAULT_COMPONENT` metadata.
  - Compile-time generation of `GeneratedAppIcons` registry (`GenerateAppIconsRegistryTask`) with automatic self-registration into `AppIconManager`.
- **`archos-appicon` (`io.oliverapps:archos-appicon:1.0.0`)**:
  - Zero-boilerplate `AppIconManager` API (`icons`, `defaultIcon`, `currentIcon`, `lockIconSwitching`) requiring no `Context` parameters.
  - Automatic foreground switch postponing via `ActivityLifecycleCallbacks` so active tasks are never unexpectedly terminated by the launcher.
  - Self-healing startup and app-update recovery via `AppIconAutoRecoveryProvider` and `AppIconPackageReplacedReceiver` (`ACTION_MY_PACKAGE_REPLACED`).
- **`archos-appicon-compose` (`io.oliverapps:archos-appicon-compose:1.0.0`)**:
  - `AdaptiveAppIconImage` composable for rendering launcher icons with the device's native OEM adaptive launcher mask.
  - `AppIconImage` composable for rendering unmasked, full-bleed launcher icons suitable for custom clipping and shaping.
  - Transitive exposure of `io.oliverapps:archos-appicon` via `api()`.
- **Demo Application (`demo` branch)**:
  - Interactive Jetpack Compose Material 3 reference application showcasing immediate/postponed switching, default icon reset (`currentIcon = null`), switch locking, and unlimited background icon scheduling via `WorkManager` and Hilt.
