plugins {
    id("lurk.android.application")
}

android {
    namespace = "io.github.kemurixd.lurk.android.app"

    defaultConfig {
        applicationId = "io.github.kemurixd.lurk"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        // A release-like build for measuring on a device: R8, not debuggable. Signed with the debug key, so it installs
        // over a debug build. Not the release signing setup.
        create("benchmark") {
            initWith(getByName("release"))
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
}

dependencies {
    // The made-up chat of the build that is measured.
    "benchmarkImplementation"(project(":shared:feature:chat"))
    "benchmarkImplementation"(project(":shared:core:model"))
    "benchmarkImplementation"(libs.koin.core.viewmodel)
    implementation(project(":apps:android:common:ui"))
    implementation(project(":apps:android:common:app"))
    implementation(project(":apps:android:phone"))
    implementation(project(":apps:android:tv"))
    implementation(project(":shared:core:common"))
    implementation(project(":shared:core:config"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.splashscreen)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.media3.session)
    testImplementation(libs.ktor.client.mock)
    testImplementation(project(":shared:feature:testing"))
}
