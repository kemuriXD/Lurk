plugins {
    id("lurk.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // The state and the engine's interface name playback types.
            api(project(":shared:playback"))
            api(project(":shared:feature:common"))
            implementation(project(":shared:platform:api"))
            implementation(project(":shared:core:network"))
            implementation(project(":shared:core:storage"))
        }
        commonTest.dependencies {
            implementation(project(":shared:feature:testing"))
            // The tests use a real PlaylistResolver from playbackModule, whose ad markers come from remote config.
            implementation(project(":shared:core:config"))
            implementation(libs.koin.test)
            implementation(libs.ktor.client.mock)
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        appleTest.dependencies {
            implementation(libs.sqldelight.native.driver)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
    }
}
