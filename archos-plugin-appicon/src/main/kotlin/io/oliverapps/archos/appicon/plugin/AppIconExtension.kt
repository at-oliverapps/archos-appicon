package io.oliverapps.archos.appicon.plugin

import org.gradle.api.Action
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.model.ObjectFactory
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

private val iconDeclarationCounter = AtomicInteger(0)

/**
 * Configuration entry for a single launcher icon inside the `appIconSwitching { icons { ... } }` DSL.
 *
 * ### Example in `app/build.gradle.kts`:
 * ```kotlin
 * appIconSwitching {
 *     icons {
 *         create("Default") {
 *             iconRes = "@mipmap/ic_launcher"
 *             roundIconRes = "@mipmap/ic_launcher_round"
 *             isDefault = true
 *         }
 *         create("Summer") {
 *             iconRes = "@mipmap/ic_launcher_summer"
 *             roundIconRes = "@mipmap/ic_launcher_summer_round"
 *             isDefault = false
 *         }
 *     }
 * }
 * ```
 *
 * @property name The unique name of the icon entry. Converted to PascalCase to form the `<activity-alias>`
 *   name suffix (e.g. `"Default"` -> `MainActivityDefault`) and the property name in `GeneratedAppIcons`.
 * @property iconRes Android resource path for the adaptive or legacy icon (e.g., `"@mipmap/ic_launcher"`).
 * @property roundIconRes Optional Android resource path for the round icon (e.g., `"@mipmap/ic_launcher_round"`).
 * @property isDefault `true` if this icon should be the default active launcher icon on fresh installs and
 *   the fallback component during auto-recovery. Exactly one icon in the project should set `isDefault = true`.
 */
open class IconEntry(val name: String) {
    internal val declarationOrder: Int = iconDeclarationCounter.getAndIncrement()

    /** Resource reference to the icon drawable or mipmap (e.g. `"@mipmap/ic_launcher"`). */
    var iconRes: String = ""

    /** Optional resource reference to the circular icon drawable or mipmap (e.g. `"@mipmap/ic_launcher_round"`). */
    var roundIconRes: String = ""

    /** Whether this entry serves as the default launcher icon. */
    var isDefault: Boolean = false
}

/**
 * Gradle configuration extension for ArchOS App Icon Switcher (`appIconSwitching { ... }`).
 *
 * Added to the Android application project by `io.oliverapps.archos-plugin-appicon`.
 *
 * ### Minimal Example:
 * ```kotlin
 * plugins {
 *     id("com.android.application")
 *     id("io.oliverapps.archos-plugin-appicon") version "1.0.0"
 * }
 *
 * appIconSwitching {
 *     icons {
 *         create("Default") {
 *             iconRes = "@mipmap/ic_launcher"
 *             roundIconRes = "@mipmap/ic_launcher_round"
 *             isDefault = true
 *         }
 *         create("Red") {
 *             iconRes = "@mipmap/ic_launcher_red"
 *             roundIconRes = "@mipmap/ic_launcher_red_round"
 *             isDefault = false
 *         }
 *     }
 * }
 * ```
 *
 * ### Calendar App Example (31 Days via Loop):
 * ```kotlin
 * appIconSwitching {
 *     icons {
 *         for (day in 1..31) {
 *             create("Day$day") {
 *                 iconRes = "@mipmap/ic_calendar_day_$day"
 *                 roundIconRes = "@mipmap/ic_calendar_day_${day}_round"
 *                 isDefault = (day == 1)
 *             }
 *         }
 *     }
 * }
 * ```
 */
open class AppIconExtension @Inject constructor(objects: ObjectFactory) {

    /** Container of all declared [IconEntry] items. */
    val icons: NamedDomainObjectContainer<IconEntry> = objects.domainObjectContainer(IconEntry::class.java)

    /**
     * Configures the [icons] container using a Gradle configuration action block.
     */
    fun icons(action: Action<NamedDomainObjectContainer<IconEntry>>) {
        action.execute(icons)
    }
}