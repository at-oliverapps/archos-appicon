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

// Running `./gradlew publishToMavenCentral` uploads and validates all three artifacts on
// Sonatype Central Portal (leaving them in the VALIDATED state without releasing publicly,
// so you can click "Publish" on https://central.sonatype.com/publishing/deployments on launch day).
tasks.register("publishToMavenCentral") {
    group = "publishing"
    description = "Uploads and validates archos-appicon, archos-appicon-compose, and archos-plugin-appicon on Sonatype Central Portal without releasing publicly."
    dependsOn(":archos-appicon:publishToMavenCentral")
    dependsOn(":archos-appicon-compose:publishToMavenCentral")
    dependsOn(gradle.includedBuild("archos-plugin-appicon").task(":publishToMavenCentral"))
}

// Running `./gradlew publishRelease` uploads AND immediately releases the runtime libraries and
// the Gradle plugin (including its plugin marker artifact) to Sonatype Maven Central.
tasks.register("publishRelease") {
    group = "publishing"
    description = "Publishes and immediately releases archos-appicon, archos-appicon-compose, and archos-plugin-appicon to Sonatype Maven Central."
    dependsOn(":archos-appicon:publishAndReleaseToMavenCentral")
    dependsOn(":archos-appicon-compose:publishAndReleaseToMavenCentral")
    dependsOn(gradle.includedBuild("archos-plugin-appicon").task(":publishAndReleaseToMavenCentral"))
}