import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

/** Kotlin Multiplatform library with Android, JVM, iOS and tvOS targets, for every module under `shared/`. */
class LurkKmpLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            pluginManager.apply("com.android.kotlin.multiplatform.library")

            val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

            extensions.configure<KotlinMultiplatformExtension> {
                (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryExtension> {
                    namespace = namespaceFor(path)
                    compileSdk = LurkSdk.COMPILE
                    minSdk = LurkSdk.MIN
                    withHostTest {}
                }
                jvm()
                appleTargets()
                jvmToolchain(LurkSdk.JDK)

                sourceSets.getByName("commonTest").dependencies {
                    implementation(kotlin("test"))
                    implementation(libs.findLibrary("kotlinx-coroutines-test").get())
                    implementation(libs.findLibrary("turbine").get())
                }
            }

            declareFilesReadByTests()

            // Simulator tests do not start in the module folder, and simctl only hands on variables with this prefix.
            tasks.withType<KotlinNativeSimulatorTest>().configureEach {
                environment("SIMCTL_CHILD_LURK_MODULE_DIR", projectDir.absolutePath, tracked = false)
            }
        }

    private fun KotlinMultiplatformExtension.appleTargets() {
        listOf(iosArm64(), iosSimulatorArm64(), tvosArm64(), tvosSimulatorArm64()).forEach { target ->
            target.binaries.configureEach {
                // The storage driver calls the system SQLite, and every binary that contains it has to link that.
                linkerOpts("-lsqlite3")
                // Reading the binary's own freeCompilerArgs would create the link task right away, before Swift export
                // has pointed its binary at the right compilation, and leave the bridge code out of the library.
                linkTaskProvider.configure {
                    toolOptions.freeCompilerArgs.addAll(
                        listOf("ios", "tvos").map { "-Xoverride-konan-properties=minVersion.$it=${LurkSdk.APPLE_MIN}" },
                    )
                }
            }
        }
    }

    /** `:shared:core:model` becomes `io.github.kemurixd.lurk.core.model`. */
    private fun namespaceFor(path: String): String {
        require(path == ":shared" || path.startsWith(":shared:")) {
            "lurk.kmp.library only applies under :shared, got $path"
        }
        return PackageLayout.rootPackageFor(path)
    }
}
