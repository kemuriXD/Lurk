plugins {
    id("lurk.android.library")
}

dependencies {
    implementation(project(":apps:android:common:ui"))
    implementation(project(":apps:android:common:app"))
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.koin.compose.viewmodel)

    testImplementation(libs.recyclerview)
    testImplementation(project(":shared:feature:testing"))
    testImplementation(project(":shared:core:config"))
    testImplementation(project(":shared:core:network"))
    testImplementation(project(":shared:core:storage"))
    testImplementation(libs.androidx.test.core)
    // The tests play made-up streams through the real core, which reads their playlists from this.
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.sqldelight.sqlite.driver)
}
