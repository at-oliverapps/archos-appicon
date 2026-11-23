plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.archos.plugin.appicon)
}

android {
    namespace = "io.oliverapps.archos.appiconswitcher"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.oliverapps.archos.appiconswitcher"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.archos.appicon.compose)
}

appIconSwitching {
    icons {
        create("Default") {
            iconRes = "@mipmap/ic_launcher"
            roundIconRes = "@mipmap/ic_launcher_round"
            isDefault = true
        }
        create("Red") {
            iconRes = "@mipmap/ic_launcher_red"
            roundIconRes = "@mipmap/ic_launcher_red_round"
            isDefault = false
        }
        create("Blue") {
            iconRes = "@mipmap/ic_launcher_blue"
            roundIconRes = "@mipmap/ic_launcher_blue_round"
            isDefault = false
        }
        create("Yellow") {
            iconRes = "@mipmap/ic_launcher_yellow"
            roundIconRes = "@mipmap/ic_launcher_yellow_round"
            isDefault = false
        }
    }
}
