package io.oliverapps.archos.appicon.plugin

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Cacheable Gradle task that synthesizes the type-safe Kotlin registry `GeneratedAppIcons`.
 *
 * This task reads the discovered launcher activity component from [targetActivityInput] (written by
 * [TransformManifestForIconsTask]) and the configured icon entries from [iconConfigs]. It generates
 * a strongly typed Kotlin object `io.oliverapps.archos.appicon.generated.GeneratedAppIcons` containing:
 * - Named `AppIcon` properties for each configured icon (e.g., `GeneratedAppIcons.Default`, `GeneratedAppIcons.Red`).
 * - `all: List<AppIcon>`: The complete list of declared app icons with resource references and component names.
 * - `baseActivityClass: String`: The fully qualified launcher activity class name.
 * - `init { AppIconManager.registerCatalog(all) }`: Self-registers the catalog into `AppIconManager`
 *   upon class initialization so `AppIconManager.icons`, `AppIconManager.defaultIcon`, and `AppIconManager.currentIcon`
 *   work out-of-the-box.
 *
 * ### Consumption in Application Code
 *
 * ```kotlin
 * import io.oliverapps.archos.appicon.generated.GeneratedAppIcons
 * import io.oliverapps.archos.appicon.runtime.AppIconManager
 *
 * // Query all icons and active icon
 * val allIcons = AppIconManager.icons
 * val currentIcon = AppIconManager.currentIcon
 *
 * // Switch icon dynamically
 * AppIconManager.currentIcon = GeneratedAppIcons.Red
 *
 * // Reset to default icon
 * AppIconManager.currentIcon = null
 * ```
 *
 * @see AppIconPlugin
 * @see TransformManifestForIconsTask
 */
@CacheableTask
abstract class GenerateAppIconsRegistryTask : DefaultTask() {

    /**
     * The application variant namespace (e.g., `com.example.myapp`), used to import `<namespace>.R`.
     */
    @get:Input
    abstract val appPackage: Property<String>

    /**
     * File containing the fully qualified class name of the target launcher activity,
     * produced by [TransformManifestForIconsTask].
     */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val targetActivityInput: RegularFileProperty

    /**
     * The validated list of icon configurations declared in the `appIconSwitching` DSL.
     */
    @get:Nested
    abstract val iconConfigs: ListProperty<IconConfigInput>

    /**
     * The output directory where `io/oliverapps/archos/appicon/generated/GeneratedAppIcons.kt` is written.
     * Registered with the Android Gradle Plugin as a generated source directory.
     */
    @get:OutputDirectory
    abstract val generatedSourcesDir: DirectoryProperty

    /**
     * Executes code generation. Wipes stale sources and writes `GeneratedAppIcons.kt`.
     */
    @TaskAction
    fun generate() {
        val outDir = generatedSourcesDir.get().asFile
        // Clear stale output so a removed/renamed icon never lingers in the generated sources.
        outDir.deleteRecursively()
        val targetPackageDir = File(outDir, GENERATED_PACKAGE.replace('.', '/'))
        targetPackageDir.mkdirs()

        File(targetPackageDir, "GeneratedAppIcons.kt").writeText(
            generateSource(
                appPackage = appPackage.get(),
                baseActivity = targetActivityInput.get().asFile.readText().trim(),
                icons = iconConfigs.get()
            )
        )
    }

    companion object {
        const val GENERATED_PACKAGE = "io.oliverapps.archos.appicon.generated"

        private val RESERVED_PROPERTY_NAMES = setOf("baseActivityClass", "all", "keptResourceIds")

        /**
         * Synthesizes the Kotlin code for the `GeneratedAppIcons` object.
         *
         * @param appPackage The application namespace package.
         * @param baseActivity The resolved fully qualified launcher activity class name.
         * @param icons The list of configured icon specifications.
         * @return The complete Kotlin source code string.
         */
        internal fun generateSource(appPackage: String, baseActivity: String, icons: List<IconConfigInput>): String {
            val defaultIcon = icons.validateAndResolveDefault()
            return buildString {
                appendLine("package $GENERATED_PACKAGE")
                appendLine()
                appendLine("import io.oliverapps.archos.appicon.runtime.AppIcon")
                appendLine("import io.oliverapps.archos.appicon.runtime.AppIconManager")
                appendLine("import $appPackage.R")
                appendLine()
                appendLine("object GeneratedAppIcons {")
                appendLine("    const val baseActivityClass: String = ${baseActivity.toKotlinStringLiteral()}")
                appendLine()

                val propNames = icons.map { icon ->
                    val rawKey = icon.key
                    val validStart = if (rawKey.first().isDigit()) "_$rawKey" else rawKey
                    if (validStart in RESERVED_PROPERTY_NAMES) "_$validStart" else validStart
                }

                val keptResReferences = LinkedHashSet<String>()

                icons.forEachIndexed { index, icon ->
                    val propName = propNames[index]
                    val resIdentifier = icon.iconRes.removePrefix("@").replace('/', '.')
                    keptResReferences.add("R.$resIdentifier")
                    if (icon.roundIconRes.isNotBlank()) {
                        val roundResIdentifier = icon.roundIconRes.removePrefix("@").replace('/', '.')
                        keptResReferences.add("R.$roundResIdentifier")
                    }
                    val isDefaultFlag = (icon == defaultIcon)
                    val distinctGroups = icon.groups.distinct()
                    val groupsExpr = if (distinctGroups.isEmpty()) {
                        "emptySet()"
                    } else {
                        distinctGroups.joinToString(prefix = "setOf(", postfix = ")") { it.toKotlinStringLiteral() }
                    }
                    appendLine("    val $propName: AppIcon = AppIcon(")
                    appendLine("        id = ${icon.key.toKotlinStringLiteral()},")
                    appendLine("        displayName = ${icon.name.toKotlinStringLiteral()},")
                    appendLine("        iconRes = R.$resIdentifier,")
                    appendLine("        componentClassName = ${"$baseActivity${icon.key}".toKotlinStringLiteral()},")
                    appendLine("        isDefault = $isDefaultFlag,")
                    appendLine("        groups = $groupsExpr")
                    appendLine("    )")
                    appendLine()
                }

                // If the user didn't already name an icon "Default", generate a `val Default: AppIcon`
                // alias pointing to the resolved default icon so `GeneratedAppIcons.Default` is always available!
                if ("Default" !in propNames) {
                    val defaultIndex = icons.indexOf(defaultIcon)
                    appendLine("    val Default: AppIcon = ${propNames[defaultIndex]}")
                    appendLine()
                }

                appendLine("    @get:JvmName(\"getAllIcons\")")
                appendLine("    val all: List<AppIcon> = listOf(${propNames.joinToString(", ")})")
                appendLine()
                appendLine("    // Explicit R.* references to every configured iconRes and roundIconRes so")
                appendLine("    // static analysis and Android Studio UnusedResources refactoring treat them as referenced.")
                appendLine("    @JvmStatic")
                appendLine("    val keptResourceIds: IntArray = intArrayOf(${keptResReferences.joinToString(", ")})")
                appendLine()
                appendLine("    init {")
                appendLine("        AppIconManager.registerCatalog(all)")
                appendLine("    }")
                appendLine("}")
            }
        }

        /** Quotes and escapes a value so names like `Say "Hi" $5` compile. */
        internal fun String.toKotlinStringLiteral(): String = buildString {
            append('"')
            for (c in this@toKotlinStringLiteral) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '$' -> append("\\$")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }
    }
}