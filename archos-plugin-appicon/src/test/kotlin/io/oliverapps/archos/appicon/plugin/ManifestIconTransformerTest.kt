package io.oliverapps.archos.appicon.plugin

import org.gradle.api.GradleException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

class ManifestIconTransformerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val ns = ManifestIconTransformer.ANDROID_NS

    private val icons = listOf(
        IconConfigInput("Default", "@mipmap/ic_launcher", "@mipmap/ic_launcher_round", isDefault = true),
        IconConfigInput("PG Pixel", "@mipmap/ic_pg", "", isDefault = false),
        IconConfigInput("dark-mode", "@drawable/ic_dark", "", isDefault = false)
    )

    private fun manifest(activities: String, pkg: String = "com.example.app") = """
        <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg">
            <application android:label="Fixture">
                $activities
            </application>
        </manifest>
    """.trimIndent()

    private fun launcher(name: String, extra: String = "") = """
        <activity android:name="$name" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
                $extra
            </intent-filter>
        </activity>
    """

    private class Output(val target: String, val root: Element)

    private fun run(xml: String, namespace: String, configs: List<IconConfigInput> = icons): Output {
        val input = tmp.newFile().apply { writeText(xml) }
        val output = tmp.newFile()
        val result = ManifestIconTransformer.transform(input, output, namespace, configs)
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(output)
        return Output(result.targetActivity, doc.documentElement)
    }

    private fun Element.elements(tag: String): List<Element> {
        val list = getElementsByTagName(tag)
        return (0 until list.length).map { list.item(it) as Element }
    }

    @Test
    fun `resolveClassName follows platform rules`() {
        val r = ManifestIconTransformer::resolveClassName
        assertEquals("com.ns.MainActivity", r(".MainActivity", "com.ns"))
        assertEquals("com.ns.ui.home.MainActivity", r(".ui.home.MainActivity", "com.ns"))
        assertEquals("com.ns.MainActivity", r("MainActivity", "com.ns"))
        assertEquals("org.other.Entry", r("org.other.Entry", "com.ns"))
        assertEquals("com.ns.MainActivity", r("  .MainActivity ", "com.ns"))
        assertThrows(GradleException::class.java) { r(".MainActivity", "") }
        assertThrows(GradleException::class.java) { r("", "com.ns") }
    }

    @Test
    fun `relative names resolve against namespace not applicationId package`() {
        // Merged manifests carry the applicationId (here with a .debug suffix) in `package`.
        val out = run(manifest(launcher(".ui.LauncherActivity"), pkg = "com.example.app.debug"), namespace = "com.example.app")
        assertEquals("com.example.app.ui.LauncherActivity", out.target)

        val aliases = out.root.elements("activity-alias")
        assertEquals(
            listOf(
                "com.example.app.ui.LauncherActivityDefault",
                "com.example.app.ui.LauncherActivityPGPixel",
                "com.example.app.ui.LauncherActivityDarkMode"
            ),
            aliases.map { it.getAttributeNS(ns, "name") }
        )
        aliases.forEach { assertEquals("com.example.app.ui.LauncherActivity", it.getAttributeNS(ns, "targetActivity")) }
    }

    @Test
    fun `fully qualified names in another package are kept`() {
        val out = run(manifest(launcher("org.other.entry.SplashActivity")), namespace = "com.example.app")
        assertEquals("org.other.entry.SplashActivity", out.target)
    }

    @Test
    fun `falls back to package attribute when namespace is blank`() {
        val out = run(manifest(launcher("HomeActivity")), namespace = "")
        assertEquals("com.example.app.HomeActivity", out.target)
    }

    @Test
    fun `exactly the default alias is enabled, recorded in metadata, and round icon is optional`() {
        val configs = listOf(
            IconConfigInput("Autumn", "@mipmap/ic_pg", "", isDefault = false),
            IconConfigInput("Default", "@mipmap/ic_launcher", "@mipmap/ic_launcher_round", isDefault = true),
            IconConfigInput("dark-mode", "@drawable/ic_dark", "", isDefault = false)
        )
        val root = run(manifest(launcher(".MainActivity")), "com.example.app", configs).root
        val aliases = root.elements("activity-alias")
        assertEquals(listOf("false", "true", "false"), aliases.map { it.getAttributeNS(ns, "enabled") })
        assertEquals("@mipmap/ic_launcher_round", aliases[1].getAttributeNS(ns, "roundIcon"))
        assertFalse(aliases[0].hasAttributeNS(ns, "roundIcon"))
        aliases.forEach { assertEquals("true", it.getAttributeNS(ns, "exported") ) }

        val meta = root.elements("meta-data").single {
            it.getAttributeNS(ns, "name") == ManifestIconTransformer.META_DEFAULT_COMPONENT
        }
        assertEquals("com.example.app.MainActivityDefault", meta.getAttributeNS(ns, "value"))
    }

    @Test
    fun `first icon is enabled when none is marked default`() {
        val configs = icons.map { it.copy(isDefault = false) }
        val aliases = run(manifest(launcher(".MainActivity")), "com.example.app", configs).root.elements("activity-alias")
        assertEquals(listOf("true", "false", "false"), aliases.map { it.getAttributeNS(ns, "enabled") })
    }

    @Test
    fun `launcher filter is removed from the target activity`() {
        val root = run(manifest(launcher(".MainActivity")), "com.example.app").root
        val activity = root.elements("activity").single()
        assertTrue(activity.elements("intent-filter").isEmpty())
    }

    @Test
    fun `other entries sharing the launcher filter survive`() {
        val tv = """<category android:name="android.intent.category.LEANBACK_LAUNCHER" />"""
        val activity = run(manifest(launcher(".MainActivity", extra = tv)), "com.example.app").root
            .elements("activity").single()
        val categories = activity.elements("category").map { it.getAttributeNS(ns, "name") }
        assertEquals(listOf("android.intent.category.LEANBACK_LAUNCHER"), categories)
    }

    @Test
    fun `picks the activity with MAIN and LAUNCHER, ignoring others`() {
        val activities = """
            <activity android:name=".SettingsActivity">
                <intent-filter>
                    <action android:name="android.intent.action.VIEW" />
                    <category android:name="android.intent.category.LAUNCHER" />
                </intent-filter>
            </activity>
            ${launcher(".RealLauncher")}
        """
        assertEquals("com.example.app.RealLauncher", run(manifest(activities), "com.example.app").target)
    }

    @Test
    fun `fails clearly when there is no launcher activity`() {
        val e = assertThrows(GradleException::class.java) {
            run(manifest("""<activity android:name=".MainActivity" />"""), "com.example.app")
        }
        assertTrue(e.message!!.contains("MAIN/LAUNCHER"))
    }
}
