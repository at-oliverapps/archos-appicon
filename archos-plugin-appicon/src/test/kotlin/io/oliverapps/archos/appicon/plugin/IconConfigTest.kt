package io.oliverapps.archos.appicon.plugin

import io.oliverapps.archos.appicon.plugin.GenerateAppIconsRegistryTask.Companion.toKotlinStringLiteral
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IconConfigTest {

    private fun icon(
        name: String,
        isDefault: Boolean = false,
        iconRes: String = "@mipmap/ic_launcher",
        groups: List<String> = emptyList()
    ) = IconConfigInput(name = name, iconRes = iconRes, roundIconRes = "", isDefault = isDefault, groups = groups)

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

    @Test
    fun `rejects blank group names during validation`() {
        val e1 = assertThrows(GradleException::class.java) {
            listOf(icon("A", groups = listOf(""))).validateAndResolveDefault()
        }
        assertTrue(e1.message!!.contains("blank group name"))

        val e2 = assertThrows(GradleException::class.java) {
            listOf(icon("A", groups = listOf("plus", "   "))).validateAndResolveDefault()
        }
        assertTrue(e2.message!!.contains("blank group name"))
    }

    @Test
    fun `generated registry emits emptySet and escaped distinct group sets in order`() {
        val source = GenerateAppIconsRegistryTask.generateSource(
            appPackage = "com.example",
            baseActivity = "com.example.MainActivity",
            icons = listOf(
                icon("Default", isDefault = true),
                icon("Gold", groups = listOf("plus", "seasonal", "plus")),
                icon("VIP", groups = listOf("Pro \"Tier\" $5"))
            )
        )
        assertTrue(source.contains("groups = emptySet()"))
        assertTrue(source.contains("""groups = setOf("plus", "seasonal")"""))
        assertTrue(source.contains("""groups = setOf("Pro \"Tier\" \$5")"""))
    }

    @Test
    fun `dsl supports inline groups, block groups, nested blocks, mixed usage, and preserves declaration order`() {
        val project = ProjectBuilder.builder().build()
        val extension = project.extensions.create("appIconSwitching", AppIconExtension::class.java)

        extension.icons {
            create("Default") {
                iconRes = "@mipmap/ic_launcher"
                isDefault = true
            }
            create("Classic") {
                iconRes = "@mipmap/ic_classic"
                groups("free")
            }
            group("plus") {
                create("Gold") {
                    iconRes = "@mipmap/ic_gold"
                }
                create("WinterGold") {
                    iconRes = "@mipmap/ic_winter_gold"
                    groups("seasonal", "plus")
                }
                create("AssignedGold") {
                    iconRes = "@mipmap/ic_assigned_gold"
                    groups = setOf("limited")
                }
                group("seasonal") {
                    create("HolidayGold") {
                        iconRes = "@mipmap/ic_holiday_gold"
                    }
                    register("RegisteredGold") {
                        iconRes = "@mipmap/ic_registered_gold"
                        groups("limited")
                    }
                }
            }
            group("plus", "patreon") {
                create("PatronSpecial") {
                    iconRes = "@mipmap/ic_patron"
                }
            }
        }

        val ordered = extension.icons.sortedBy { it.declarationOrder }
        assertEquals(
            listOf(
                "Default",
                "Classic",
                "Gold",
                "WinterGold",
                "AssignedGold",
                "HolidayGold",
                "RegisteredGold",
                "PatronSpecial"
            ),
            ordered.map { it.name }
        )

        val byName = ordered.associate { it.name to it.groups.toList() }
        assertEquals(emptyList<String>(), byName["Default"])
        assertEquals(listOf("free"), byName["Classic"])
        assertEquals(listOf("plus"), byName["Gold"])
        assertEquals(listOf("plus", "seasonal"), byName["WinterGold"])
        assertEquals(listOf("plus", "limited"), byName["AssignedGold"])
        assertEquals(listOf("plus", "seasonal"), byName["HolidayGold"])
        assertEquals(listOf("plus", "seasonal", "limited"), byName["RegisteredGold"])
        assertEquals(listOf("plus", "patreon"), byName["PatronSpecial"])
    }

    @Test
    fun `dsl group block rejects empty or blank group names`() {
        val project = ProjectBuilder.builder().build()
        val extension = project.extensions.create("appIconSwitching", AppIconExtension::class.java)

        assertThrows(GradleException::class.java) {
            extension.icons {
                group("") {
                    create("Bad") { iconRes = "@mipmap/ic_launcher" }
                }
            }
        }
        assertThrows(GradleException::class.java) {
            extension.icons {
                group("plus", "   ") {
                    create("Bad2") { iconRes = "@mipmap/ic_launcher" }
                }
            }
        }
        assertThrows(GradleException::class.java) {
            extension.icons {
                group {
                    create("Bad3") { iconRes = "@mipmap/ic_launcher" }
                }
            }
        }
    }
}
