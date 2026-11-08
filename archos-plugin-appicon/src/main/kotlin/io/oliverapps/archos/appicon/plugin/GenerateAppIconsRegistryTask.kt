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
 * - `all: List<AppIcon>`: The complete list of declared app icons with resource references and component names.
 * - `default: AppIcon`: The designated default icon.
 * - `baseActivityClass: String`: The fully qualified launcher activity class name.
 *
 * ### Consumption in Application Code
 *
 * ```kotlin
 * import io.oliverapps.archos.appicon.generated.GeneratedAppIcons
 * import io.oliverapps.archos.appicon.runtime.AppIconManager
 *
 * // Query active icon in UI or ViewModel
 * val currentIcon = AppIconManager.getActiveIcon(context, GeneratedAppIcons.all)
 *
 * // Switch icon dynamically
 * AppIconManager.switchIcon(
 *     context = context,
 *     allIcons = GeneratedAppIcons.all,
 *     targetIcon = GeneratedAppIcons.all.first { it.displayName == "Red" }
 * )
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
                appendLine("import $appPackage.R")
                appendLine()
                appendLine("object GeneratedAppIcons {")
                appendLine("    const val baseActivityClass: String = ${baseActivity.toKotlinStringLiteral()}")
                appendLine()
                appendLine("    val all: List<AppIcon> = listOf(")
                icons.forEachIndexed { index, icon ->
                    val resIdentifier = icon.iconRes.removePrefix("@").replace('/', '.')
                    val comma = if (index == icons.lastIndex) "" else ","
                    append("        AppIcon(")
                    append("id = ${icon.key.toKotlinStringLiteral()}, ")
                    append("displayName = ${icon.name.toKotlinStringLiteral()}, ")
                    append("iconRes = R.$resIdentifier, ")
                    append("componentClassName = ${"$baseActivity${icon.key}".toKotlinStringLiteral()}")
                    appendLine(")$comma")
                }
                appendLine("    )")
                appendLine()
                appendLine("    val default: AppIcon get() = all.first { it.id == ${defaultIcon.key.toKotlinStringLiteral()} }")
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