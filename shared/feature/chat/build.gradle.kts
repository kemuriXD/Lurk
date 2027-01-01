plugins {
    id("lurk.kmp.library")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":shared:feature:common"))
            // Kept off the API: the apps see rows, never the session, the emote services or the platforms.
            implementation(project(":shared:feature:player"))
            implementation(project(":shared:chat"))
            implementation(project(":shared:emotes"))
            implementation(project(":shared:platform:api"))
            implementation(project(":shared:auth"))
            implementation(project(":shared:core:config"))
            implementation(project(":shared:core:network"))
            implementation(project(":shared:core:storage"))
            implementation(libs.koin.core.viewmodel)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(project(":shared:feature:testing"))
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
