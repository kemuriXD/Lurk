import org.jetbrains.kotlin.gradle.plugin.mpp.export.SwiftExportVisibility
import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl

plugins {
    id("lurk.kmp.library")
}

kotlin {
    export {
        @OptIn(ExperimentalSwiftExportDsl::class)
        swift {
            moduleName = "LurkShared"
            rootPackage = "io.github.kemurixd.lurk"
            xcodeIntegration {
                // Swift gets the types LurkCore's signatures name. An Outcome loses its type argument there, so
                // ResolvedStream is not one of them unless its whole module is exported.
                configure(project(":shared:playback")) {
                    moduleName = "LurkSharedPlayback"
                    visibility = SwiftExportVisibility.EXPOSED
                }
                // Its texts and rules are functions, which nothing in LurkCore's signatures leads to.
                configure(project(":shared:feature:common")) {
                    moduleName = "LurkSharedFeatureCommon"
                    visibility = SwiftExportVisibility.EXPOSED
                }
                // The playback module's signatures reach the platforms, and through them chat. Swift only gets
                // the rows of the chat feature, and the bridge generated for its sender doesn't compile.
                configure(project(":shared:chat")) { visibility = SwiftExportVisibility.HIDDEN }
                // Only the playback module's own wiring mentions it.
                configure(libs.koin.core) { visibility = SwiftExportVisibility.HIDDEN }
            }
        }
    }

    // Only Apple has code here.
    sourceSets {
        appleMain.dependencies {
            implementation(project(":shared:core:common"))
            implementation(project(":shared:core:config"))
            implementation(project(":shared:core:model"))
            implementation(project(":shared:core:network"))
            implementation(project(":shared:core:storage"))
            implementation(project(":shared:auth"))
            implementation(project(":shared:playback"))
            implementation(project(":shared:chat"))
            implementation(project(":shared:emotes"))
            implementation(project(":shared:platform:api"))
            implementation(project(":shared:platform:twitch"))
            implementation(project(":shared:platform:kick"))
            implementation(project(":shared:feature:browse"))
            implementation(project(":shared:feature:common"))
            implementation(project(":shared:feature:player"))
            implementation(project(":shared:feature:chat"))
        }
        appleTest.dependencies {
            implementation(project(":shared:feature:testing"))
            implementation(libs.ktor.client.mock)
        }
    }
}

// Without this, every Kotlin object that Swift is given stays in memory.
tasks.named(KotlinBaseHeader::isWrittenBy).configureEach {
    doLast {
        outputs.files.files
            .filter { it.isDirectory }
            .forEach(KotlinBaseHeader::correctIn)
    }
}

// If Kotlin renames that task, the correction above matches nothing. Only a Swift export needs it.
gradle.taskGraph.whenReady {
    KotlinBaseHeader.requireWriter(allTasks.filter { it.project == project }.map { it.name })
}
