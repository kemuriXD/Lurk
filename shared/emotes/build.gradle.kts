plugins {
    id("lurk.kmp.library")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":shared:core:model"))
            api(project(":shared:core:common"))
            api(project(":shared:core:network"))
            api(project(":shared:core:storage"))
            api(project(":shared:core:config"))
        }
        commonTest.dependencies {
            implementation(project(":shared:core:testing"))
            implementation(libs.ktor.client.mock)
            implementation(libs.koin.test)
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
