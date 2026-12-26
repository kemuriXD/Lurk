plugins {
    id("lurk.kmp.library")
}

// Helpers for tests. Used only as a commonTest dependency.
kotlin {
    sourceSets.commonMain.dependencies {
        api(libs.kotlinx.io.core)
    }
}
