package io.oliverapps.archos.appicon.plugin

import groovy.lang.Closure
import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.NamedDomainObjectProvider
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
 *             groups("seasonal")
 *         }
 *         group("plus") {
 *             create("Gold") {
 *                 iconRes = "@mipmap/ic_launcher_gold"
 *                 roundIconRes = "@mipmap/ic_launcher_gold_round"
 *             }
 *             create("WinterGold") {
 *                 iconRes = "@mipmap/ic_launcher_winter_gold"
 *                 roundIconRes = "@mipmap/ic_launcher_winter_gold_round"
 *                 groups("seasonal") // belongs to both "plus" and "seasonal"
 *             }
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
 *   the fallback component during auto-recovery. Defaults to `false`; at most one icon may set `isDefault = true`
 *   (if none does, the first declared icon becomes the default).
 * @property groups Optional set of group names this icon belongs to (e.g. `"plus"`, `"patreon"`, `"seasonal"`).
 *   Populated via inline [groups] calls, direct assignment (`groups = setOf("plus")`), and/or enclosing
 *   `group("...") { ... }` blocks inside `icons { ... }`.
 */
open class IconEntry(val name: String) {
    internal var declarationOrder: Int = iconDeclarationCounter.getAndIncrement()

    /** Resource reference to the icon drawable or mipmap (e.g. `"@mipmap/ic_launcher"`). */
    var iconRes: String = ""

    /** Optional resource reference to the circular icon drawable or mipmap (e.g. `"@mipmap/ic_launcher_round"`). */
    var roundIconRes: String = ""

    /** Whether this entry serves as the default launcher icon. Defaults to `false`. */
    var isDefault: Boolean = false

    private val _groups: MutableSet<String> = LinkedHashSet()

    /**
     * Optional set of group names this icon belongs to, preserving declaration order.
     * Defaults to an empty set.
     */
    var groups: Set<String>
        get() = LinkedHashSet(_groups)
        set(value) {
            _groups.clear()
            _groups.addAll(value)
        }

    /**
     * Adds one or more group names to this icon entry.
     * Additive with any enclosing `group("...") { ... }` blocks.
     */
    fun groups(vararg names: String) {
        _groups.addAll(names)
    }

    internal fun prependGroups(inherited: Collection<String>) {
        if (inherited.isEmpty()) return
        val existing = LinkedHashSet(_groups)
        _groups.clear()
        _groups.addAll(inherited)
        _groups.addAll(existing)
    }
}

/**
 * Gradle container for [IconEntry] items inside `appIconSwitching { icons { ... } }`.
 *
 * Delegates all standard [NamedDomainObjectContainer] operations (`create`, `register`, etc.) to Gradle's
 * underlying container while adding [group] blocks that attach one or more shared group names to every
 * icon declared inside them. Nested `group(...)` blocks and inline [IconEntry.groups] calls compose additively.
 */
class AppIconContainer internal constructor(
    private val delegate: NamedDomainObjectContainer<IconEntry>,
    private val inheritedGroups: Set<String> = emptySet()
) : NamedDomainObjectContainer<IconEntry> by delegate {

    /**
     * Declares a group scope where all icons created inside [action] automatically belong to [name].
     * Can be nested with other `group(...)` blocks and combined with inline `groups(...)` calls.
     */
    fun group(name: String, action: Action<AppIconContainer>) {
        group(names = arrayOf(name), action = action)
    }

    /**
     * Declares a group scope where all icons created inside [action] automatically belong to all [names].
     * Can be nested with other `group(...)` blocks and combined with inline `groups(...)` calls.
     */
    fun group(vararg names: String, action: Action<AppIconContainer>) {
        if (names.isEmpty()) {
            throw GradleException("AppIconPlugin: group(...) requires at least one group name.")
        }
        names.forEach { groupName ->
            if (groupName.isBlank()) {
                throw GradleException("AppIconPlugin: group name must not be empty or blank.")
            }
        }
        val combined = LinkedHashSet<String>(inheritedGroups).apply { addAll(names) }
        action.execute(AppIconContainer(delegate, combined))
    }

    override fun create(name: String): IconEntry =
        delegate.create(name).apply { prependGroups(inheritedGroups) }

    override fun create(name: String, configureAction: Action<in IconEntry>): IconEntry =
        delegate.create(
            name,
            Action<IconEntry> {
                prependGroups(inheritedGroups)
                configureAction.execute(this)
                prependGroups(inheritedGroups)
            }
        )

    override fun create(name: String, configureClosure: Closure<*>): IconEntry =
        delegate.create(name, configureClosure).apply { prependGroups(inheritedGroups) }

    override fun maybeCreate(name: String): IconEntry =
        delegate.maybeCreate(name).apply { prependGroups(inheritedGroups) }

    override fun register(name: String): NamedDomainObjectProvider<IconEntry> {
        val order = iconDeclarationCounter.getAndIncrement()
        return delegate.register(name) {
            declarationOrder = order
            prependGroups(inheritedGroups)
        }
    }

    override fun register(
        name: String,
        configurationAction: Action<in IconEntry>
    ): NamedDomainObjectProvider<IconEntry> {
        val order = iconDeclarationCounter.getAndIncrement()
        return delegate.register(name) {
            declarationOrder = order
            prependGroups(inheritedGroups)
            configurationAction.execute(this)
            prependGroups(inheritedGroups)
        }
    }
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
 *         }
 *     }
 * }
 * ```
 *
 * ### Grouping Icons (e.g., Paywall Tiers & Themes):
 * ```kotlin
 * appIconSwitching {
 *     icons {
 *         create("Default") {
 *             iconRes = "@mipmap/ic_launcher"
 *             isDefault = true
 *         }
 *         group("plus") {
 *             create("Gold") {
 *                 iconRes = "@mipmap/ic_launcher_gold"
 *             }
 *             group("seasonal") {
 *                 create("WinterGold") {
 *                     iconRes = "@mipmap/ic_launcher_winter_gold"
 *                 }
 *             }
 *         }
 *         create("PatreonExclusive") {
 *             iconRes = "@mipmap/ic_launcher_patreon"
 *             groups("patreon", "supporter")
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

    private val iconDomainContainer: NamedDomainObjectContainer<IconEntry> =
        objects.domainObjectContainer(IconEntry::class.java)

    /** Container of all declared [IconEntry] items, supporting both inline `groups(...)` and `group("...") { ... }` blocks. */
    val icons: AppIconContainer = AppIconContainer(iconDomainContainer)

    /**
     * Configures the [icons] container using a Gradle configuration action block.
     */
    fun icons(action: Action<AppIconContainer>) {
        action.execute(icons)
    }
}