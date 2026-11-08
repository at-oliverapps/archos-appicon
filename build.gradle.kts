// Top-level build file for the ArchOS App Icon library and Gradle plugin.
plugins {
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.vanniktech.maven.publish) apply false
}

// Running `./gradlew publishToMavenLocal` from the root publishes both the runtime AAR and the
// Gradle plugin (along with its plugin marker artifact) to ~/.m2/repository.
tasks.register("publishToMavenLocal") {
    group = "publishing"
    description = "Publishes archos-appicon and archos-plugin-appicon to Maven Local."
    dependsOn(":archos-appicon:publishToMavenLocal")
    dependsOn(gradle.includedBuild("archos-plugin-appicon").task(":publishToMavenLocal"))
}

// Running `./gradlew publishRelease` publishes both the runtime library and the Gradle plugin
// (including its plugin marker artifact) to Sonatype Maven Central.
tasks.register("publishRelease") {
    group = "publishing"
    description = "Publishes archos-appicon and archos-plugin-appicon to Sonatype Maven Central."
    dependsOn(":archos-appicon:publishAndReleaseToMavenCentral")
    dependsOn(gradle.includedBuild("archos-plugin-appicon").task(":publishAndReleaseToMavenCentral"))
}