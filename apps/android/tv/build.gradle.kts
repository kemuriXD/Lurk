plugins {
    id("lurk.android.library")
}

dependencies {
    implementation(project(":apps:android:common:ui"))
    implementation(project(":apps:android:common:app"))
    implementation(libs.compose.foundation)
}
