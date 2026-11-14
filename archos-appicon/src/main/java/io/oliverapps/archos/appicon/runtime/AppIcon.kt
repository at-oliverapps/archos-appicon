package io.oliverapps.archos.appicon.runtime

import androidx.annotation.DrawableRes

/**
 * Represents a selectable launcher app icon and its corresponding `<activity-alias>` component.
 *
 * Instances are generated at compile time by the ArchOS App Icon Gradle plugin inside
 * `io.oliverapps.archos.appicon.generated.GeneratedAppIcons` (e.g., `GeneratedAppIcons.all`,
 * `GeneratedAppIcons.default`, or individual named properties like `GeneratedAppIcons.Red`).
 *
 * ### Example Usage in Jetpack Compose:
 * ```kotlin
 * val icons = GeneratedAppIcons.all
 * var activeIcon by remember {
 *     mutableStateOf(AppIconManager.currentIcon ?: GeneratedAppIcons.default)
 * }
 *
 * LaunchedEffect(activeIcon) {
 *     AppIconManager.currentIcon = activeIcon
 * }
 *
 * LazyColumn {
 *     items(icons, key = { it.id }) { icon ->
 *         ToggleButton(
 *             checked = activeIcon.id == icon.id,
 *             onCheckedChange = { activeIcon = icon },
 *             icon = { AppIconImage(icon.iconRes, icon.displayName) },
 *             content = { Text(icon.displayName) }
 *         )
 *     }
 * }
 * ```
 *
 * @property id The unique PascalCase identifier for this icon (e.g., `"Default"`, `"Red"`, `"Day15"`),
 *   derived from the name passed to `icons.create("...")` in the Gradle DSL.
 * @property displayName The human-readable label shown to the user in settings and UI pickers.
 * @property iconRes The Android `@DrawableRes` / `@MipmapRes` integer referencing the icon asset.
 * @property componentClassName The fully qualified class name of the Android `<activity-alias>`
 *   associated with this icon in `AndroidManifest.xml`.
 * @property isDefault Whether this icon is configured as the initial default launcher icon.
 *
 * @see AppIconManager
 */
data class AppIcon(
    val id: String,
    val displayName: String,
    @DrawableRes val iconRes: Int,
    val componentClassName: String,
    val isDefault: Boolean = false
)