package io.oliverapps.archos.appicon.plugin

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Cacheable AGP manifest transformation task that rewrites the merged Android manifest for dynamic icon switching.
 *
 * This task is wired to AGP's [SingleArtifact.MERGED_MANIFEST] artifact pipeline. It delegates XML manipulation
 * to [ManifestIconTransformer] to perform the following transformations:
 *
 * 1. **Discovers Target Launcher Activity**: Scans `<activity>` tags in the merged manifest for the intent filter
 *    containing `android.intent.action.MAIN` and `android.intent.category.LAUNCHER`.
 * 2. **Removes Base Launcher Category**: Drops `android.intent.category.LAUNCHER` from the target activity's intent
 *    filter so the raw activity is never displayed directly as a duplicate launcher entry.
 * 3. **Emits Default Component Metadata**: Adds a `<meta-data>` entry under `<application>` with key
 *    `io.oliverapps.archos.appicon.DEFAULT_COMPONENT` specifying the fully qualified component name of the default alias,
 *    used by `AppIconAutoRecoveryProvider` for resilient runtime recovery.
 * 4. **Synthesizes Activity Aliases**: Appends an `<activity-alias>` element for each configured icon. The designated
 *    default icon is set to `android:enabled="true"`, while all alternative aliases are set to `android:enabled="false"`.
 * 5. **Emits Discovered Activity Name**: Writes the resolved class name to [targetActivityOutput] so
 *    [GenerateAppIconsRegistryTask] can reference it when generating type-safe Kotlin bindings.
 *
 * @see AppIconPlugin
 * @see ManifestIconTransformer
 * @see GenerateAppIconsRegistryTask
 */
@CacheableTask
abstract class TransformManifestForIconsTask : DefaultTask() {

    /**
     * The input merged manifest produced by AGP.
     * Path sensitivity is [PathSensitivity.NONE] because only the manifest content affects transformation.
     */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    /**
     * Variant namespace (e.g. `com.example.myapp`), used to resolve relative activity class names (such as `.MainActivity`).
     */
    @get:Input
    abstract val namespace: Property<String>

    /**
     * The configured list of app icon definitions.
     */
    @get:Nested
    abstract val iconConfigs: ListProperty<IconConfigInput>

    /**
     * The destination file for the transformed manifest containing `<activity-alias>` elements.
     */
    @get:OutputFile
    abstract val updatedManifest: RegularFileProperty

    /**
     * An intermediate text file containing the fully qualified class name of the discovered launcher activity.
     * Consumed as an input by [GenerateAppIconsRegistryTask].
     */
    @get:OutputFile
    abstract val targetActivityOutput: RegularFileProperty

    /**
     * Executes the manifest transformation and records the target launcher activity name.
     */
    @TaskAction
    fun taskAction() {
        val result = ManifestIconTransformer.transform(
            input = mergedManifest.get().asFile,
            output = updatedManifest.get().asFile,
            namespace = namespace.get(),
            icons = iconConfigs.get()
        )

        val targetActFile = targetActivityOutput.get().asFile
        targetActFile.parentFile.mkdirs()
        targetActFile.writeText(result.targetActivity)
    }
}