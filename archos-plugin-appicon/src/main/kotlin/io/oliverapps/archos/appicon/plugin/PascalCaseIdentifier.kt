package io.oliverapps.archos.appicon.plugin

import java.text.Normalizer

/**
 * Converts a free-form icon display name (such as `"PG Pixel"`, `"dark-mode"`, `"Day 1"`, `"45"`,
 * `"1234 Tivoli"`, or `"Blå"`) into a valid PascalCase Kotlin & Android `<activity-alias>` identifier
 * (e.g., `"PGPixel"`, `"DarkMode"`, `"DayOne"`, `"FortyFive"`, `"OneThousandTwoHundredThirtyFourTivoli"`,
 * `"Blaa"`).
 *
 * Edge cases handled automatically:
 * - **Numbers anywhere in the name**: Converted into natural English PascalCase words (`"1"` → `"One"`,
 *   `"12"` → `"Twelve"`, `"45"` → `"FortyFive"`, `"1234 Tivoli"` → `"OneThousandTwoHundredThirtyFourTivoli"`,
 *   `"Day 1"` / `"Day1"` → `"DayOne"`), ensuring an identifier never starts with a digit.
 * - **Nordic & International Latin characters**: Transliterated cleanly (`æ` → `ae`, `ø` → `oe`, `å` → `aa`,
 *   `ß` → `ss`, accented characters like `é` → `e`, `ü` → `u`) before stripping non-ASCII symbols.
 * - **Special characters and whitespace**: Stripped cleanly while capitalizing word boundaries.
 *
 * Note: The original human-readable string is always preserved untouched in `AppIcon.displayName`.
 *
 * @receiver The raw display name string from `appIconSwitching { icons { create("...") } }`.
 * @return A sanitized PascalCase identifier starting with an uppercase ASCII letter, or an empty string
 *   if no letters or digits exist.
 */
fun String.toPascalCaseIdentifier(): String {
    val transliterated = transliterateLatinCharacters(this)

    // Split on non-alphanumeric characters AND boundaries between letters and digits (e.g. "Day1" -> ["Day", "1"])
    return transliterated
        .split(Regex("[^a-zA-Z0-9]+|(?<=[a-zA-Z])(?=[0-9])|(?<=[0-9])(?=[a-zA-Z])"))
        .filter { it.isNotBlank() }
        .joinToString("") { part ->
            if (part.all { it.isDigit() }) {
                digitsToEnglishPascalCase(part)
            } else {
                part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        }
}

private val ONES = arrayOf(
    "",
    "One",
    "Two",
    "Three",
    "Four",
    "Five",
    "Six",
    "Seven",
    "Eight",
    "Nine",
    "Ten",
    "Eleven",
    "Twelve",
    "Thirteen",
    "Fourteen",
    "Fifteen",
    "Sixteen",
    "Seventeen",
    "Eighteen",
    "Nineteen"
)

private val TENS = arrayOf(
    "",
    "",
    "Twenty",
    "Thirty",
    "Forty",
    "Fifty",
    "Sixty",
    "Seventy",
    "Eighty",
    "Ninety"
)

private val SCALES = listOf(
    1_000_000_000_000_000_000L to "Quintillion",
    1_000_000_000_000_000L to "Quadrillion",
    1_000_000_000_000L to "Trillion",
    1_000_000_000L to "Billion",
    1_000_000L to "Million",
    1_000L to "Thousand"
)

private val DIGIT_WORDS = arrayOf(
    "Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine"
)

/**
 * Converts a sequence of ASCII digits (e.g., `"1"`, `"12"`, `"45"`, `"1234"`) into natural English
 * PascalCase words (`"One"`, `"Twelve"`, `"FortyFive"`, `"OneThousandTwoHundredThirtyFour"`).
 */
internal fun digitsToEnglishPascalCase(digits: String): String {
    if (digits.isEmpty()) return ""
    if (digits.all { it == '0' }) {
        return "Zero".repeat(digits.length)
    }

    val leadingZeros = digits.takeWhile { it == '0' }.length
    val leadingZeroPrefix = "Zero".repeat(leadingZeros)
    val significantDigits = digits.drop(leadingZeros)

    val number = significantDigits.toLongOrNull()
        ?: return leadingZeroPrefix + significantDigits.map { DIGIT_WORDS[it - '0'] }.joinToString("")

    return leadingZeroPrefix + numberToEnglishPascalCase(number)
}

private fun numberToEnglishPascalCase(number: Long): String {
    if (number == 0L) return "Zero"

    var remaining = number
    val builder = StringBuilder()

    for ((scaleValue, scaleName) in SCALES) {
        if (remaining >= scaleValue) {
            val count = (remaining / scaleValue).toInt()
            builder.append(hundredsToEnglishPascalCase(count)).append(scaleName)
            remaining %= scaleValue
        }
    }

    if (remaining > 0L) {
        builder.append(hundredsToEnglishPascalCase(remaining.toInt()))
    }

    return builder.toString()
}

private fun hundredsToEnglishPascalCase(n: Int): String {
    val builder = StringBuilder()
    var rem = n
    if (rem >= 100) {
        builder.append(ONES[rem / 100]).append("Hundred")
        rem %= 100
    }
    if (rem >= 20) {
        builder.append(TENS[rem / 10])
        rem %= 10
        if (rem > 0) {
            builder.append(ONES[rem])
        }
    } else if (rem > 0) {
        builder.append(ONES[rem])
    }
    return builder.toString()
}

private fun transliterateLatinCharacters(input: String): String {
    val preMapped = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                'æ', 'Æ' -> append(if (ch.isUpperCase()) "Ae" else "ae")
                'ø', 'Ø' -> append(if (ch.isUpperCase()) "Oe" else "oe")
                'å', 'Å' -> append(if (ch.isUpperCase()) "Aa" else "aa")
                'ß' -> append("ss")
                'ð', 'Ð' -> append(if (ch.isUpperCase()) "D" else "d")
                'þ', 'Þ' -> append(if (ch.isUpperCase()) "Th" else "th")
                'ł', 'Ł' -> append(if (ch.isUpperCase()) "L" else "l")
                else -> append(ch)
            }
        }
    }
    // Strip combining diacritical marks (e.g., é -> e, ü -> u, ñ -> n)
    val normalized = Normalizer.normalize(preMapped, Normalizer.Form.NFD)
    return normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
}
