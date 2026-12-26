import org.gradle.api.Project
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.kotlin.dsl.withType

/**
 * Makes the files that shared tests read from disk inputs of every test task, on the JVM, Android and the simulators:
 * changing one must rerun the tests, never reuse an earlier pass. Tests should read no other file of the repository.
 */
internal fun Project.declareFilesReadByTests() {
    val fixtures = fileTree("src/commonTest/fixtures")
    val remoteConfig = rootProject.layout.projectDirectory.file("config/remote.json")
    tasks.withType<AbstractTestTask>().configureEach {
        inputs
            .files(fixtures)
            .withPropertyName("testFixtures")
            .withPathSensitivity(PathSensitivity.RELATIVE)
        inputs
            .files(remoteConfig)
            .withPropertyName("remoteConfig")
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }
}
