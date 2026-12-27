import com.vanniktech.maven.publish.AndroidSingleVariantLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.vanniktech.maven.publish)
}

group = "io.oliverapps"
version = libs.versions.archosAppIcon.get()

android {
    namespace = "io.oliverapps.archos.appicon.runtime"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 24

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.keep")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

mavenPublishing {

    coordinates(
        groupId = "io.oliverapps",
        artifactId = "archos-appicon",
        version = libs.versions.archosAppIcon.get()
    )

    pom {
        name.set("ArchOS App Icon")
        description.set("Runtime library for dynamic Android launcher icon switching and auto-recovery.")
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
        AndroidSingleVariantLibrary(
            variant = "release",
            sourcesJar = SourcesJar.Sources(),
            javadocJar = JavadocJar.Empty()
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

dependencies {
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}