plugins {
    id("lurk.android.library")
}

dependencies {
    // The apps start the core with a refresh style and take its view models from here.
    api(project(":shared:feature:browse"))
    api(project(":shared:feature:player"))
    implementation(project(":shared:core:common"))
    implementation(project(":shared:core:config"))
    implementation(project(":shared:core:model"))
    implementation(project(":shared:core:network"))
    implementation(project(":shared:core:storage"))
    implementation(project(":shared:auth"))
    implementation(project(":shared:playback"))
    implementation(project(":shared:platform:api"))
    implementation(project(":shared:platform:twitch"))
    implementation(project(":shared:platform:kick"))
    // The engine hands its player to whatever draws the picture.
    api(libs.media3.common)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.koin.core.viewmodel)
    // Dispatchers.Main on Android comes from this artifact at runtime.
    runtimeOnly(libs.kotlinx.coroutines.android)

    testImplementation(kotlin("test-junit"))
    testImplementation(project(":shared:feature:testing"))
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
