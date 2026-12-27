package io.oliverapps.archos.appicon.plugin

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Builds real Android fixture projects with GradleRunner, covering icon names with spaces,
 * hyphens, underscores and quotes, and launcher activities declared as relative, bare and fully
 * qualified names. Skipped when no Android SDK is available.
 */
class AppIconPluginFunctionalTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val sdkDir = System.getProperty("appicon.androidSdkDir").orEmpty()
    private val androidNs = ManifestIconTransformer.ANDROID_NS

    @Before
    fun requireSdk() {
        assumeTrue("Android SDK not found; set sdk.dir in local.properties or ANDROID_HOME", sdkDir.isNotBlank() && File(sdkDir).isDirectory)
    }

    private val iconsBlock = """
        appIconSwitching {
            icons {
                create("Default") {
                    iconRes = "@drawable/ic_one"
                    roundIconRes = "@drawable/ic_one"
                }
                create("PG Pixel") {
                    iconRes = "@drawable/ic_two"
                    groups("free")
                }
                group("plus") {
                    create("dark-mode") {
                        iconRes = "@drawable/ic_two"
                        isDefault = true
                    }
                    group("seasonal") {
                        create("summer_2024") {
                            iconRes = "@drawable/ic_one"
                        }
                    }
                    create("Say \"Hi\"") {
                        iconRes = "@drawable/ic_one"
                        groups("patreon")
                    }
                }
            }
        }
    """.trimIndent()

    // Preserves the declaration order from appIconSwitching { icons { ... } }:
    // "Default", "PG Pixel", "dark-mode", "summer_2024", "Say \"Hi\"".
    private val expectedKeys = listOf("Default", "PGPixel", "DarkMode", "SummerTwoThousandTwentyFour", "SayHi")

    /**
     * @param activityName as written in the source manifest
     * @param activityPackage package the activity class lives in
     */
    private fun fixture(activityName: String, activityPackage: String, activityClass: String): File {
        val root = tmp.newFolder("fixture")
        root.resolve("settings.gradle.kts").writeText(
            """
            pluginManagement {
                repositories { google(); mavenCentral(); gradlePluginPortal() }
            }
            dependencyResolutionManagement {
                repositories { google(); mavenCentral() }
            }
            buildCache {
                local {
                    directory = file("build-cache")
                }
            }
            rootProject.name = "fixture"
            include(":app")
            """.trimIndent()
        )
        root.resolve("gradle.properties").writeText(
            """
            org.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8
            org.gradle.caching.debug=false
            """.trimIndent()
        )
        val escapedSdk = sdkDir.replace("\\", "\\\\")
        root.resolve("local.properties").writeText("sdk.dir=$escapedSdk\n")

        val app = root.resolve("app").apply { mkdirs() }
        app.resolve("build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application")
                id("io.oliverapps.archos-plugin-appicon")
            }

            android {
                namespace = "com.example.fixture"
                compileSdk {
                    version = release(37)
                }
                defaultConfig {
                    // Differs from the namespace on purpose, plus a debug suffix.
                    applicationId = "com.example.fixture.store"
                    minSdk = 24
                }
                buildTypes {
                    debug { applicationIdSuffix = ".debug" }
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_11
                    targetCompatibility = JavaVersion.VERSION_11
                }
            }

            """.trimIndent() + "\n" + iconsBlock + "\n"
        )

        val main = app.resolve("src/main").apply { mkdirs() }
        main.resolve("AndroidManifest.xml").writeText(
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application android:label="Fixture">
                    <activity android:name="$activityName" android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent()
        )

        val drawable = main.resolve("res/drawable").apply { mkdirs() }
        listOf("ic_one" to "#FF0000", "ic_two" to "#0000FF").forEach { (name, color) ->
            drawable.resolve("$name.xml").writeText(
                """<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="$color" /></shape>"""
            )
        }

        val src = main.resolve("java")
        src.resolve(activityPackage.replace('.', '/')).apply { mkdirs() }.resolve("$activityClass.kt").writeText(
            """
            package $activityPackage

            import io.oliverapps.archos.appicon.generated.GeneratedAppIcons

            class $activityClass : android.app.Activity() {
                // Referencing the generated registry proves it compiles against R and AppIcon.
                val icons = GeneratedAppIcons.all
                val fallback = GeneratedAppIcons.Default
            }
            """.trimIndent()
        )
        // Minimal stand-in for the runtime library so the fixture needs no extra dependency.
        val runtimeDir = src.resolve("io/oliverapps/archos/appicon/runtime").apply { mkdirs() }
        runtimeDir.resolve("AppIcon.kt").writeText(
            """
            package io.oliverapps.archos.appicon.runtime

            data class AppIcon(
                val id: String,
                val displayName: String,
                val iconRes: Int,
                val componentClassName: String,
                val isDefault: Boolean = false,
                val groups: Set<String> = emptySet()
            )

            object AppIconManager {
                @JvmStatic
                fun registerCatalog(icons: List<AppIcon>) {}
            }
            """.trimIndent()
        )
        return root
    }

    private fun runner(projectDir: File, vararg args: String): GradleRunner =
        GradleRunner.create()
            .withProjectDir(projectDir)
            .withPluginClasspath()
            .withArguments(listOf("--stacktrace") + args)

    private val buildTasks = arrayOf(":app:compileDebugKotlin", ":app:processDebugManifest")

    private fun transformedManifest(root: File): Element {
        val file = root.resolve("app/build/intermediates/merged_manifest/debug/transformDebugManifestForIcons/AndroidManifest.xml")
        assertTrue("transformed manifest missing at $file", file.isFile)
        return DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(file).documentElement
    }

    private fun generatedRegistry(root: File): String =
        root.resolve("app/build/generated").walkTopDown().single { it.name == "GeneratedAppIcons.kt" }.readText()

    private fun Element.elements(tag: String): List<Element> {
        val list = getElementsByTagName(tag)
        return (0 until list.length).map { list.item(it) as Element }
    }

    private fun assertAliases(root: File, expectedTarget: String) {
        val manifest = transformedManifest(root)

        val launcherCategories = manifest.elements("activity")
            .flatMap { it.elements("category") }
            .filter { it.getAttributeNS(androidNs, "name") == "android.intent.category.LAUNCHER" }
        assertTrue("launcher activity still has a LAUNCHER category", launcherCategories.isEmpty())

        val aliases = manifest.elements("activity-alias")
        assertEquals(expectedKeys.map { "$expectedTarget$it" }, aliases.map { it.getAttributeNS(androidNs, "name") })
        aliases.forEach { assertEquals(expectedTarget, it.getAttributeNS(androidNs, "targetActivity")) }
        assertEquals(
            listOf("$expectedTarget" + "DarkMode"),
            aliases.filter { it.getAttributeNS(androidNs, "enabled") == "true" }.map { it.getAttributeNS(androidNs, "name") }
        )

        val defaultMeta = manifest.elements("meta-data").single {
            it.getAttributeNS(androidNs, "name") == ManifestIconTransformer.META_DEFAULT_COMPONENT
        }
        assertEquals("${expectedTarget}DarkMode", defaultMeta.getAttributeNS(androidNs, "value"))

        val registry = generatedRegistry(root)
        assertTrue(registry.contains("import com.example.fixture.R"))
        assertTrue(registry.contains("const val baseActivityClass: String = \"$expectedTarget\""))
        assertTrue(registry.contains("displayName = \"Say \\\"Hi\\\"\""))
        assertTrue(registry.contains("groups = emptySet()"))
        assertTrue(registry.contains("""groups = setOf("free")"""))
        assertTrue(registry.contains("""groups = setOf("plus")"""))
        assertTrue(registry.contains("""groups = setOf("plus", "seasonal")"""))
        assertTrue(registry.contains("""groups = setOf("plus", "patreon")"""))
        assertTrue(registry.contains("val keptResourceIds: IntArray = intArrayOf(R.drawable.ic_one, R.drawable.ic_two)"))
        assertTrue(registry.contains("AppIconManager.registerCatalog(all)"))

        val keepXml = root.resolve("app/src/main/res/values/archos_appicon_keep.xml")
        assertTrue("keep xml missing at $keepXml", keepXml.isFile)
        assertTrue(keepXml.readText().contains("""tools:keep="@drawable/ic_one,@drawable/ic_two""""))
    }

    @Test
    fun `relative activity in sub-package resolves against namespace and tasks are cacheable`() {
        val root = fixture(".ui.LauncherActivity", "com.example.fixture.ui", "LauncherActivity")
        val cacheArgs = arrayOf("--configuration-cache", "--build-cache")

        val first = runner(root, *buildTasks, *cacheArgs).build()
        assertOutcome(first, TaskOutcome.SUCCESS)
        assertAliases(root, "com.example.fixture.ui.LauncherActivity")

        // Second run: configuration cache reused, both tasks up to date.
        val second = runner(root, *buildTasks, *cacheArgs).build()
        assertTrue("configuration cache was not reused", second.output.contains("Reusing configuration cache."))
        assertOutcome(second, TaskOutcome.UP_TO_DATE)

        // After a clean (and even if someone manually deleted archos_appicon_keep.xml prior to clean),
        // clean restores archos_appicon_keep.xml so "Remove Unused Resources" right after "Clean Project" is protected!
        val keepXml = root.resolve("app/src/main/res/values/archos_appicon_keep.xml")
        keepXml.delete()
        runner(root, ":app:clean", *cacheArgs).build()
        assertTrue("archos_appicon_keep.xml must be present right after clean", keepXml.isFile)
        assertTrue(keepXml.readText().contains("""tools:keep="@drawable/ic_one,@drawable/ic_two""""))

        val third = runner(root, *buildTasks, *cacheArgs).build()
        assertOutcome(third, TaskOutcome.FROM_CACHE)
        assertAliases(root, "com.example.fixture.ui.LauncherActivity")
    }

    @Test
    fun `bare activity name without package resolves against namespace`() {
        val root = fixture("HomeActivity", "com.example.fixture", "HomeActivity")
        runner(root, *buildTasks).build()
        assertAliases(root, "com.example.fixture.HomeActivity")
    }

    @Test
    fun `fully qualified activity outside the namespace is kept as is`() {
        val root = fixture("org.other.entry.SplashActivity", "org.other.entry", "SplashActivity")
        runner(root, *buildTasks).build()
        assertAliases(root, "org.other.entry.SplashActivity")
    }

    @Test
    fun `clashing icon names fail the build with a clear message`() {
        val root = fixture(".MainActivity", "com.example.fixture", "MainActivity")
        root.resolve("app/build.gradle.kts").appendText(
            """
            appIconSwitching { icons { create("PG-Pixel") { iconRes = "@drawable/ic_one" } } }
            """.trimIndent()
        )
        val result = runner(root, ":app:processDebugManifest").buildAndFail()
        assertTrue(result.output, result.output.contains("all map to the alias suffix 'PGPixel'"))
    }

    private fun assertOutcome(result: BuildResult, expected: TaskOutcome) {
        listOf(":app:transformDebugManifestForIcons", ":app:generateDebugAppIconsRegistry").forEach { path ->
            assertEquals("outcome of $path", expected, result.task(path)?.outcome)
        }
    }
}
