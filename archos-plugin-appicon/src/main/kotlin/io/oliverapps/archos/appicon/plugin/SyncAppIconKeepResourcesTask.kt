package io.oliverapps.archos.appicon.plugin

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Gradle task that writes and updates `src/main/res/values/archos_appicon_keep.xml` containing
 * `tools:keep` attributes for all configured app icons and their adaptive icon layers.
 *
 * This task is wired to:
 * - `preBuild` and `transform<Variant>ManifestForIcons` (so it runs before every build)
 * - `clean` via `finalizedBy` (so running **Build → Clean Project** in Android Studio immediately
 *   restores/verifies `src/main/res/values/archos_appicon_keep.xml`, protecting icons even if the
 *   user runs **Refactor → Remove Unused Resources...** right after cleaning without building).
 */
@DisableCachingByDefault(because = "Synchronizes a small tools:keep XML file directly into src/main/res/values/")
abstract class SyncAppIconKeepResourcesTask : DefaultTask() {

    @get:Nested
    abstract val iconConfigs: ListProperty<IconConfigInput>

    @get:Internal
    abstract val resDirectory: DirectoryProperty

    @get:OutputFile
    abstract val keepXmlOutput: RegularFileProperty

    @TaskAction
    fun sync() {
        val icons = iconConfigs.get()
        if (icons.isEmpty()) return

        val resDir = resDirectory.orNull?.asFile
        val xmlContent = AppIconKeepResourcesGenerator.generateKeepXml(resDir, icons)
        val keepFile = keepXmlOutput.get().asFile

        if (!keepFile.isFile || keepFile.readText() != xmlContent) {
            keepFile.parentFile?.mkdirs()
            keepFile.writeText(xmlContent)
        }
    }
}
