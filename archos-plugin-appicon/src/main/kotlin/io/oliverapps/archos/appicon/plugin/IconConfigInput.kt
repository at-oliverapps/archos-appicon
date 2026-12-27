package io.oliverapps.archos.appicon.plugin

import org.gradle.api.GradleException
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import java.io.Serializable

/**
 * Immutable snapshot of an [IconEntry] configured in the `appIconSwitching` DSL, passed as a Gradle task input.
 *
 * @property name The human-readable display name of the icon (e.g., "Default", "Red", "Dark Mode").
 * @property iconRes Android resource reference to the primary launcher icon (e.g., `"@mipmap/ic_launcher"`).
 * @property roundIconRes Optional Android resource reference to the round icon variant (e.g., `"@mipmap/ic_launcher_round"`).
 * @property isDefault Whether this icon is the default app launcher entry when the app is installed.
 * @property groups Optional ordered list of group names this icon belongs to (e.g., `listOf("plus", "seasonal")`).
 */
data class IconConfigInput(
    @get:Input val name: String,
    @get:Input val iconRes: String,
    @get:Input val roundIconRes: String,
    @get:Input val isDefault: Boolean,
    @get:Input val groups: List<String> = emptyList()
) : Serializable {
    /**
     * PascalCase identifier suffix appended to the base launcher activity's class name
     * to form the `<activity-alias>` component name.
     */
    @get:Internal
    val key: String get() = name.toPascalCaseIdentifier()
}

private val RESOURCE_REFERENCE = Regex("^@(mipmap|drawable)/[A-Za-z_][A-Za-z0-9_]*$")

/**
 * Validates the list of declared icon configurations and resolves the icon that will be enabled by default.
 *
 * Enforces strict build-time validation:
 * 1. **Non-Empty**: At least one icon must be declared (otherwise no launcher entry would exist in Android).
 * 2. **Valid Identifiers**: Icon names must contain at least one alphanumeric character so [IconConfigInput.key] is valid.
 * 3. **Resource Format**: Resource paths must strictly match `@mipmap/<identifier>` or `@drawable/<identifier>`.
 * 4. **Valid Groups**: Any declared group name must be non-blank.
 * 5. **No Collisions**: No two icons may produce the same PascalCase suffix (preventing duplicate component names).
 * 6. **Single Default**: At most one icon may specify `isDefault = true`. If none is specified, the first declared icon is default.
 *
 * Both the manifest transformer and the code generator invoke this validation so the generated manifest
 * and the generated Kotlin registry are guaranteed to stay in sync.
 *
 * @return The resolved default [IconConfigInput].
 * @throws GradleException if any validation constraint is violated.
 */
fun List<IconConfigInput>.validateAndResolveDefault(): IconConfigInput {
    if (isEmpty()) {
        throw GradleException(
            "AppIconPlugin: appIconSwitching { icons { ... } } must declare at least one icon. " +
                "With no icons the launcher intent-filter would be removed and the app would have no launcher entry."
        )
    }

    forEach { icon ->
        if (icon.key.isEmpty()) {
            throw GradleException(
                "AppIconPlugin: icon name '${icon.name}' must contain at least one ASCII letter or digit."
            )
        }
        if (!RESOURCE_REFERENCE.matches(icon.iconRes)) {
            throw GradleException(
                "AppIconPlugin: icon '${icon.name}' has iconRes '${icon.iconRes}'; expected '@mipmap/<name>' or '@drawable/<name>'."
            )
        }
        if (icon.roundIconRes.isNotEmpty() && !RESOURCE_REFERENCE.matches(icon.roundIconRes)) {
            throw GradleException(
                "AppIconPlugin: icon '${icon.name}' has roundIconRes '${icon.roundIconRes}'; expected '@mipmap/<name>' or '@drawable/<name>'."
            )
        }
        icon.groups.forEach { groupName ->
            if (groupName.isBlank()) {
                throw GradleException(
                    "AppIconPlugin: icon '${icon.name}' contains a blank group name. Group names must not be empty or blank."
                )
            }
        }
    }

    groupBy { it.key }.filterValues { it.size > 1 }.forEach { (key, clashing) ->
        throw GradleException(
            "AppIconPlugin: icon names ${clashing.joinToString { "'${it.name}'" }} all map to the alias suffix '$key'. Rename one of them."
        )
    }

    val defaults = filter { it.isDefault }
    if (defaults.size > 1) {
        throw GradleException(
            "AppIconPlugin: only one icon may set isDefault = true, found ${defaults.joinToString { "'${it.name}'" }}."
        )
    }
    return defaults.singleOrNull() ?: first()
}
