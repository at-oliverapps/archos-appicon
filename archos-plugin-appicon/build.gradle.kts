import com.vanniktech.maven.publish.GradlePlugin
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    `kotlin-dsl`
    alias(libs.plugins.vanniktech.maven.publish)
}

group = "io.oliverapps"
version = libs.versions.archosAppIcon.get()

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// AGP (and its transitive deps) injected into the GradleRunner plugin-under-test classpath, so the
// fixture projects load AGP and this plugin from the same classloader, as they do in a real build.
val functionalTestAgp: Configuration = configurations.create("functionalTestAgp") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    compileOnly(libs.android.gradlePlugin)

    testImplementation(libs.junit)
    testImplementation(gradleTestKit())
    testImplementation(libs.android.gradlePlugin)

    functionalTestAgp(libs.android.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("appIconPlugin") {
            id = "io.oliverapps.archos-plugin-appicon"
            implementationClass = "io.oliverapps.archos.appicon.plugin.AppIconPlugin"
            displayName = "ArchOS App Icon Switcher"
            description = "Generates launcher <activity-alias> entries and a typed AppIcon registry for dynamic Android launcher icon switching."
        }
    }
}

mavenPublishing {

    coordinates(
        groupId = "io.oliverapps",
        artifactId = "archos-plugin-appicon",
        version = libs.versions.archosAppIcon.get()
    )

    pom {
        name.set("ArchOS App Icon Gradle Plugin")
        description.set("Gradle plugin that generates launcher <activity-alias> entries and a typed AppIcon registry for dynamic Android launcher icon switching.")
        inceptionYear.set("2026")
        url.set("https://github.com/at-oliverapps/archos-appicon")

        organization {
            name.set("@oliverapps")
            url.set("https://oliverapps.io")
        }

        licenses {
            license {
                name.set("The Apache Software License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }

        developers {
            developer {
                id.set("oliverlauritsen")
                name.set("Oliver Lauritsen")
                email.set("sonatype@oliverapps.io")
                url.set("https://oliverapps.io")
                organization.set("@oliverapps")
                organizationUrl.set("https://oliverapps.io")
            }
        }

        scm {
            connection.set("scm:git:https://github.com/at-oliverapps/archos-appicon.git")
            developerConnection.set("scm:git:ssh://git@github.com/at-oliverapps/archos-appicon.git")
            url.set("https://github.com/at-oliverapps/archos-appicon")
        }

        issueManagement {
            system.set("GitHub Issues")
            url.set("https://github.com/at-oliverapps/archos-appicon/issues")
        }

        ciManagement {
            system.set("GitHub Actions")
            url.set("https://github.com/at-oliverapps/archos-appicon/actions")
        }
    }

    configure(
        GradlePlugin(
            javadocJar = JavadocJar.Javadoc(),
            sourcesJar = SourcesJar.Sources()
        )
    )

    publishToMavenCentral()

    if (
        providers.gradleProperty("signingInMemoryKey").isPresent ||
        providers.gradleProperty("signing.keyId").isPresent ||
        providers.gradleProperty("signing.gnupg.keyName").isPresent
    ) {
        signAllPublications()
    }
}

tasks.withType<org.gradle.api.publish.maven.tasks.PublishToMavenRepository>().configureEach {
    notCompatibleWithConfigurationCache("com.vanniktech.maven.publish SonatypeRepositoryBuildService injects BuildFeatures")
}

tasks.pluginUnderTestMetadata {
    pluginClasspath.from(functionalTestAgp)
}

// The functional tests build real Android fixture projects and need an SDK. Resolve it the same
// way AGP does: root local.properties first, then the environment. Tests are skipped without one.
val androidSdkDir: Provider<String> = providers.fileContents(
    layout.projectDirectory.file("../local.properties")
).asText.map { text ->
    Properties().apply { load(text.reader()) }.getProperty("sdk.dir").orEmpty()
}.filter { it.isNotBlank() }
    .orElse(providers.environmentVariable("ANDROID_HOME"))
    .orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
    .orElse("")

tasks.test {
    systemProperty("appicon.androidSdkDir", androidSdkDir.get())
    systemProperty("appicon.agpVersion", libs.versions.agp.get())
    // Each fixture is a full Android build; give them room and avoid parallel forks fighting.
    maxParallelForks = 1
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}