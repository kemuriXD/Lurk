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

    testImplementation(libs.androidx.test.core)
    testImplementation(project(":shared:feature:testing"))
    testImplementation(libs.okhttp.mockwebserver3)
}
