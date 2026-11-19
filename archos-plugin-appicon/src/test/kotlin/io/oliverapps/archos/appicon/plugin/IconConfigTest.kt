package io.oliverapps.archos.appicon.plugin

import io.oliverapps.archos.appicon.plugin.GenerateAppIconsRegistryTask.Companion.toKotlinStringLiteral
import org.gradle.api.GradleException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IconConfigTest {

    private fun icon(name: String, isDefault: Boolean = false, iconRes: String = "@mipmap/ic_launcher") =
        IconConfigInput(name = name, iconRes = iconRes, roundIconRes = "", isDefault = isDefault)

    @Test
    fun `pascal case handles spaces hyphens underscores numbers and international characters`() {
        assertEquals("Default", "Default".toPascalCaseIdentifier())
        assertEquals("PGPixel", "PG Pixel".toPascalCaseIdentifier())
        assertEquals("DarkMode", "dark-mode".toPascalCaseIdentifier())
        assertEquals("SummerTwoThousandTwentyFour", "summer_2024".toPascalCaseIdentifier())
        assertEquals("SayHi", "say \"hi\"".toPascalCaseIdentifier())
        assertEquals("One", "1".toPascalCaseIdentifier())
        assertEquals("Twelve", "12".toPascalCaseIdentifier())
        assertEquals("FortyFive", "45".toPascalCaseIdentifier())
        assertEquals("DayOne", "Day 1".toPascalCaseIdentifier())
        assertEquals("DayOne", "Day1".toPascalCaseIdentifier())
        assertEquals("OneThousandTwoHundredThirtyFourTivoli", "1234 Tivoli".toPascalCaseIdentifier())
        assertEquals("Zero", "0".toPascalCaseIdentifier())
        assertEquals("ZeroZeroSevenBond", "007 Bond".toPascalCaseIdentifier())
        assertEquals("Blaa", "Blå".toPascalCaseIdentifier())
        assertEquals("Roed", "Rød".toPascalCaseIdentifier())
        assertEquals("Groen", "Grøn".toPascalCaseIdentifier())
        assertEquals("Cafe", "Café".toPascalCaseIdentifier())
        assertEquals("", "✨ --- ✨".toPascalCaseIdentifier())
    }

    @Test
    fun `default falls back to first icon when none is marked`() {
        val icons = listOf(icon("One"), icon("Two"))
        assertEquals("One", icons.validateAndResolveDefault().name)
    }

    @Test
    fun `explicit default wins`() {
        val icons = listOf(icon("One"), icon("Two", isDefault = true))
        assertEquals("Two", icons.validateAndResolveDefault().name)
    }

    @Test
    fun `rejects empty list`() {
        assertThrows(GradleException::class.java) { emptyList<IconConfigInput>().validateAndResolveDefault() }
    }

    @Test
    fun `rejects more than one default`() {
        val e = assertThrows(GradleException::class.java) {
            listOf(icon("A", isDefault = true), icon("B", isDefault = true)).validateAndResolveDefault()
        }
        assertTrue(e.message!!.contains("only one icon"))
    }

    @Test
    fun `rejects names that collapse to the same alias`() {
        val e = assertThrows(GradleException::class.java) {
            listOf(icon("PG Pixel"), icon("PG-Pixel")).validateAndResolveDefault()
        }
        assertTrue(e.message!!.contains("'PGPixel'"))
    }

    @Test
    fun `rejects names without letters or digits`() {
        assertThrows(GradleException::class.java) { listOf(icon("!!!")).validateAndResolveDefault() }
    }

    @Test
    fun `rejects malformed resource references`() {
        assertThrows(GradleException::class.java) {
            listOf(icon("A", iconRes = "mipmap/ic_launcher")).validateAndResolveDefault()
        }
        assertThrows(GradleException::class.java) {
            listOf(icon("A", iconRes = "@android:drawable/sym_def_app_icon")).validateAndResolveDefault()
        }
    }

    @Test
    fun `kotlin string literals are escaped`() {
        assertEquals("\"Say \\\"Hi\\\" \\$5 \\\\o/\"", "Say \"Hi\" $5 \\o/".toKotlinStringLiteral())
    }

    @Test
    fun `generated registry converts numbers to natural english while preserving exact displayName`() {
        val source = GenerateAppIconsRegistryTask.generateSource(
            appPackage = "com.example",
            baseActivity = "com.example.MainActivity",
            icons = listOf(
                IconConfigInput(
                    name = "Say \"Hi\"",
                    iconRes = "@mipmap/ic_launcher",
                    roundIconRes = "@mipmap/ic_launcher_round",
                    isDefault = false
                ),
                icon("Day 1", isDefault = false, iconRes = "@drawable/ic_day_1"),
                icon("1234 Tivoli", isDefault = false, iconRes = "@drawable/ic_tivoli"),
                icon("dark-mode", isDefault = true, iconRes = "@drawable/ic_dark")
            )
        )
        assertTrue(source.contains("import com.example.R"))
        assertTrue(source.contains("import io.oliverapps.archos.appicon.runtime.AppIconManager"))
        assertTrue(source.contains("""displayName = "Say \"Hi\"""""))
        assertTrue(source.contains("""componentClassName = "com.example.MainActivitySayHi""""))
        assertTrue(source.contains("val DayOne: AppIcon = AppIcon("))
        assertTrue(source.contains("""id = "DayOne""""))
        assertTrue(source.contains("""displayName = "Day 1""""))
        assertTrue(source.contains("val OneThousandTwoHundredThirtyFourTivoli: AppIcon = AppIcon("))
        assertTrue(source.contains("""id = "OneThousandTwoHundredThirtyFourTivoli""""))
        assertTrue(source.contains("""displayName = "1234 Tivoli""""))
        assertTrue(source.contains("iconRes = R.drawable.ic_dark"))
        assertTrue(source.contains("isDefault = true"))
        assertTrue(source.contains("val Default: AppIcon = DarkMode"))
        assertTrue(source.contains("val keptResourceIds: IntArray = intArrayOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round, R.drawable.ic_day_1, R.drawable.ic_tivoli, R.drawable.ic_dark)"))
        assertTrue(source.contains("AppIconManager.registerCatalog(all)"))
    }

    @Test
    fun `keep xml includes iconRes, roundIconRes, and transitive adaptive icon layers`() {
        val tempProjectDir = java.nio.file.Files.createTempDirectory("keep_xml_test").toFile()
        try {
            val mipmapDir = tempProjectDir.resolve("src/main/res/mipmap-anydpi-v26").apply { mkdirs() }
            val drawableDir = tempProjectDir.resolve("src/main/res/drawable").apply { mkdirs() }

            mipmapDir.resolve("ic_launcher_red.xml").writeText(
                """
                <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
                    <background android:drawable="@drawable/ic_launcher_red_background" />
                    <foreground android:drawable="@drawable/ic_launcher_red_foreground" />
                </adaptive-icon>
                """.trimIndent()
            )
            drawableDir.resolve("ic_launcher_red_background.xml").writeText(
                """
                <vector xmlns:android="http://schemas.android.com/apk/res/android">
                    <path android:fillColor="@color/red_brand_bg" />
                </vector>
                """.trimIndent()
            )

            val icons = listOf(
                IconConfigInput(
                    name = "Red",
                    iconRes = "@mipmap/ic_launcher_red",
                    roundIconRes = "@mipmap/ic_launcher_red_round",
                    isDefault = true
                )
            )

            val keepFile = AppIconKeepResourcesGenerator.syncKeepFile(tempProjectDir, icons)
            assertTrue(keepFile != null && keepFile.isFile)
            val xml = keepFile!!.readText()
            assertTrue(xml.contains("@mipmap/ic_launcher_red"))
            assertTrue(xml.contains("@mipmap/ic_launcher_red_round"))
            assertTrue(xml.contains("@drawable/ic_launcher_red_background"))
            assertTrue(xml.contains("@drawable/ic_launcher_red_foreground"))
            assertTrue(xml.contains("@color/red_brand_bg"))
        } finally {
            tempProjectDir.deleteRecursively()
        }
    }
}
