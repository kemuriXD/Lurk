plugins {
    `kotlin-dsl`
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.roborazzi.gradlePlugin)
    implementation(libs.spotless.gradlePlugin)
    implementation(libs.detekt.gradlePlugin)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlin.gradlePlugin)
}

tasks.withType<Test>().configureEach { useJUnit() }

gradlePlugin {
    plugins {
        register("lurkKmpLibrary") {
            id = "lurk.kmp.library"
            implementationClass = "LurkKmpLibraryPlugin"
        }
        register("lurkAndroidApplication") {
            id = "lurk.android.application"
            implementationClass = "LurkAndroidApplicationPlugin"
        }
        register("lurkAndroidLibrary") {
            id = "lurk.android.library"
            implementationClass = "LurkAndroidLibraryPlugin"
        }
        register("lurkQuality") {
            id = "lurk.quality"
            implementationClass = "LurkQualityPlugin"
        }
    }
}
