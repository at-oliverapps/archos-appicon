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
    fun `pascal case handles spaces hyphens underscores and mixed case`() {
        assertEquals("Default", "Default".toPascalCaseIdentifier())
        assertEquals("PGPixel", "PG Pixel".toPascalCaseIdentifier())
        assertEquals("DarkMode", "dark-mode".toPascalCaseIdentifier())
        assertEquals("Summer2024", "summer_2024".toPascalCaseIdentifier())
        assertEquals("SayHi", "say \"hi\"".toPascalCaseIdentifier())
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
    fun `generated registry uses escaped names and resolved default`() {
        val source = GenerateAppIconsRegistryTask.generateSource(
            appPackage = "com.example",
            baseActivity = "com.example.MainActivity",
            icons = listOf(icon("Say \"Hi\""), icon("dark-mode", isDefault = true, iconRes = "@drawable/ic_dark"))
        )
        assertTrue(source.contains("import com.example.R"))
        assertTrue(source.contains("import io.oliverapps.archos.appicon.runtime.AppIconManager"))
        assertTrue(source.contains("""displayName = "Say \"Hi\"""""))
        assertTrue(source.contains("""componentClassName = "com.example.MainActivitySayHi""""))
        assertTrue(source.contains("iconRes = R.drawable.ic_dark"))
        assertTrue(source.contains("isDefault = true"))
        assertTrue(source.contains("@get:JvmName(\"getDefaultIcon\")"))
        assertTrue(source.contains("val default: AppIcon = DarkMode"))
        assertTrue(source.contains("AppIconManager.registerCatalog(all)"))
    }
}
