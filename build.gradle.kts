// Top-level build file for the ArchOS App Icon libraries and Gradle plugin.
plugins {
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.vanniktech.maven.publish) apply false
}

// Running `./gradlew publishToMavenLocal` from the root publishes the runtime AARs and the
// Gradle plugin (along with its plugin marker artifact) to ~/.m2/repository.
tasks.register("publishToMavenLocal") {
    group = "publishing"
    description = "Publishes archos-appicon, archos-appicon-compose, and archos-plugin-appicon to Maven Local."
    dependsOn(":archos-appicon:publishToMavenLocal")
    dependsOn(":archos-appicon-compose:publishToMavenLocal")
    dependsOn(gradle.includedBuild("archos-plugin-appicon").task(":publishToMavenLocal"))
}

// Running `./gradlew publishRelease` publishes the runtime libraries and the Gradle plugin
// (including its plugin marker artifact) to Sonatype Maven Central.
tasks.register("publishRelease") {
    group = "publishing"
    description = "Publishes archos-appicon, archos-appicon-compose, and archos-plugin-appicon to Sonatype Maven Central."
    dependsOn(":archos-appicon:publishAndReleaseToMavenCentral")
    dependsOn(":archos-appicon-compose:publishAndReleaseToMavenCentral")
    dependsOn(gradle.includedBuild("archos-plugin-appicon").task(":publishAndReleaseToMavenCentral"))
}