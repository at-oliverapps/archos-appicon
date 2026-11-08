package io.oliverapps.archos.appicon.plugin

/**
 * Converts a free-form icon display name (such as `"PG Pixel"`, `"dark-mode"`, or `"summer_2024"`) into a
 * PascalCase identifier string suitable for Android `<activity-alias>` component names (e.g. `"PGPixel"`,
 * `"DarkMode"`, `"Summer2024"`).
 *
 * Special characters and whitespace are stripped, and words are capitalized. Returns an empty string
 * if the input contains no ASCII letters or digits.
 *
 * @receiver The raw display name string.
 * @return A sanitized PascalCase identifier, or an empty string if no valid characters exist.
 */
fun String.toPascalCaseIdentifier(): String {
    return this.split(Regex("[^a-zA-Z0-9]"))
        .filter { it.isNotBlank() }
        .joinToString("") { part ->
            part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
}
