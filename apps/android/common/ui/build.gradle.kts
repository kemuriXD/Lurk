plugins {
    id("lurk.android.library")
}

dependencies {
    // Rows are drawn from the core's streams and counts.
    api(project(":shared:feature:common"))
    implementation(libs.compose.foundation)
    implementation(libs.lifecycle.runtime.compose)
    // Loads the previews in the lists, over an OkHttp client that knows Twitch's "no preview" picture.
    api(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    // Whoever shows the video hands over the player that draws it.
    api(libs.media3.common)
    // Knows the video's shape and when its first picture is there.
    implementation(libs.media3.ui.compose)

    testImplementation(libs.androidx.test.core)
    testImplementation(project(":shared:feature:testing"))
    testImplementation(libs.okhttp.mockwebserver3)
}
