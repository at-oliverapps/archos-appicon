package io.oliverapps.archos.appicon.plugin

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.variant.AndroidComponentsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.TaskProvider

/**
 * Gradle plugin for declarative, zero-boilerplate dynamic Android app icon switching in ArchOS.
 *
 * `AppIconPlugin` hooks directly into the Android Gradle Plugin (AGP) 7.0+ Variant API lifecycle
 * to automate the entire `<activity-alias>` manifest generation and strongly typed Kotlin registry
 * synthesis:
 *
 * 1. **Manifest Transformation**: Intercepts the merged manifest (`SingleArtifact.MERGED_MANIFEST`)
 *    via [TransformManifestForIconsTask]. It locates the launcher `<activity>`, removes its
 *    `android.intent.category.LAUNCHER` category, records the default component name in
 *    `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT">`, and synthesizes
 *    an `<activity-alias>` for every configured icon.
 *
 * 2. **Type-Safe Code Generation**: Runs [GenerateAppIconsRegistryTask] to synthesize the
 *    `GeneratedAppIcons` object in package `io.oliverapps.archos.appicon.generated`. It automatically
 *    registers generated sources with AGP variant sources and binds to `compile<Variant>Kotlin`
 *    tasks so the registry is instantly accessible in application code.
 *
 * 3. **Robolectric & Preview Compatibility**: Automatically configures
 *    `testOptions.unitTests.isIncludeAndroidResources = true` to ensure Compose Previews and
 *    unit tests resolve launcher resources without manual Gradle flags.
 *
 * ### Quickstart Setup
 *
 * Apply the plugin in your Android application module's `build.gradle.kts`:
 * ```kotlin
 * plugins {
 *     alias(libs.plugins.android.application)
 *     alias(libs.plugins.kotlin.android)
 *     id("io.oliverapps.archos-plugin-appicon")
 * }
 *
 * appIconSwitching {
 *     icons {
 *         create("Default") {
 *             iconRes = "@mipmap/ic_launcher"
 *             roundIconRes = "@mipmap/ic_launcher_round"
 *             isDefault = true
 *         }
 *         create("Red") {
 *             iconRes = "@mipmap/ic_launcher_red"
 *             roundIconRes = "@mipmap/ic_launcher_red_round"
 *         }
 *         create("Blue") {
 *             iconRes = "@mipmap/ic_launcher_blue"
 *             roundIconRes = "@mipmap/ic_launcher_blue_round"
 *         }
 *         create("Yellow") {
 *             iconRes = "@mipmap/ic_launcher_yellow"
 *             roundIconRes = "@mipmap/ic_launcher_yellow_round"
 *         }
 *     }
 * }
 * ```
 *
 * @see AppIconExtension
 * @see TransformManifestForIconsTask
 * @see GenerateAppIconsRegistryTask
 */
class AppIconPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extension = project.extensions.create("appIconSwitching", AppIconExtension::class.java)

        // 1. Auto-configure Android options to prevent Compose Preview crashes
        project.extensions.findByType(CommonExtension::class.java)?.apply {
            testOptions.unitTests.isIncludeAndroidResources = true
        }

        val iconInputsProvider = project.provider {
            extension.icons.sortedBy { it.declarationOrder }.map {
                IconConfigInput(
                    name = it.name,
                    iconRes = it.iconRes,
                    roundIconRes = it.roundIconRes,
                    isDefault = it.isDefault,
                    groups = it.groups.toList()
                )
            }
        }

        // 2. Register the keep-resources synchronization task (`src/main/res/values/archos_appicon_keep.xml`)
        //    so Android Studio's "Refactor -> Remove Unused Resources" (even immediately after "Build -> Clean Project")
        //    and R8 resource shrinking never delete configured launcher icons or their adaptive layers.
        val syncKeepTask = project.tasks.register(
            "syncAppIconKeepResources",
            SyncAppIconKeepResourcesTask::class.java
        ) {
            iconConfigs.set(iconInputsProvider)
            resDirectory.set(project.layout.projectDirectory.dir("src/main/res"))
            keepXmlOutput.set(
                project.layout.projectDirectory.file(AppIconKeepResourcesGenerator.KEEP_FILE_RELATIVE_PATH)
            )
        }

        // Ensure `Build -> Clean Project` in Android Studio immediately restores/verifies
        // `src/main/res/values/archos_appicon_keep.xml` after wiping `build/`, and `preBuild` also runs it.
        project.tasks.configureEach {
            when (name) {
                "clean" -> finalizedBy(syncKeepTask)
                "preBuild" -> dependsOn(syncKeepTask)
            }
        }

        // Also write `src/main/res/values/archos_appicon_keep.xml` immediately during Android Studio Gradle Sync
        // so the safeguard is active before the user even runs their first build.
        if (System.getProperty("idea.sync.active") == "true") {
            project.afterEvaluate {
                AppIconKeepResourcesGenerator.syncKeepFile(
                    projectDir = project.projectDir,
                    icons = iconInputsProvider.get()
                )
            }
        }

        val androidComponents = project.extensions.findByType(AndroidComponentsExtension::class.java)
            ?: throw IllegalStateException("AppIconPlugin requires Android Gradle Plugin (AGP) 7.0+.")

        androidComponents.onVariants { variant ->
            val capitalizedVariant = variant.name.replaceFirstChar { it.uppercase() }

            val targetActivityFile = project.layout.buildDirectory.file(
                "intermediates/app_icon_plugin/${variant.name}/targetActivity.txt"
            )

            // 3. Register Manifest Transformation Task FIRST (finds the launcher Activity)
            val manifestTask = project.tasks.register(
                "transform${capitalizedVariant}ManifestForIcons",
                TransformManifestForIconsTask::class.java
            ) {
                dependsOn(syncKeepTask)
                namespace.set(project.provider { variant.namespace.get() })
                targetActivityOutput.set(targetActivityFile)
                iconConfigs.set(iconInputsProvider)
            }

            // Hook into AGP merged manifest artifact pipeline
            variant.artifacts.use(manifestTask)
                .wiredWithFiles(
                    TransformManifestForIconsTask::mergedManifest,
                    TransformManifestForIconsTask::updatedManifest
                )
                .toTransform(SingleArtifact.MERGED_MANIFEST)

            // 4. Register Code Generation Task (receives the discovered launcher Activity)
            val codeGenTask: TaskProvider<GenerateAppIconsRegistryTask> = project.tasks.register(
                "generate${capitalizedVariant}AppIconsRegistry",
                GenerateAppIconsRegistryTask::class.java
            ) {
                targetActivityInput.set(manifestTask.flatMap { it.targetActivityOutput })
                generatedSourcesDir.set(
                    project.layout.buildDirectory.dir("generated/source/appIcons/${variant.name}")
                )
                appPackage.set(project.provider { variant.namespace.get() })
                iconConfigs.set(iconInputsProvider)
            }

            // 5. Register generated sources with AGP
            variant.sources.java?.addGeneratedSourceDirectory(
                codeGenTask,
                GenerateAppIconsRegistryTask::generatedSourcesDir
            )

            // 6. Automatically bind to Kotlin compilation task internally
            val kotlinTaskName = "compile${capitalizedVariant}Kotlin"
            project.tasks.configureEach {
                if (name == kotlinTaskName) {
                    dependsOn(codeGenTask)
                    val taskInputs = inputs
                    taskInputs.dir(codeGenTask.flatMap { it.generatedSourcesDir })
                }
            }
        }
    }
}