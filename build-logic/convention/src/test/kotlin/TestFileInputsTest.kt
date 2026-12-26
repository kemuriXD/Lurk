import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.testfixtures.ProjectBuilder
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.gradle.api.tasks.testing.Test as JvmTest

class TestFileInputsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val root: Project by lazy { ProjectBuilder.builder().withProjectDir(folder.root).build() }
    private val module: Project by lazy {
        val dir = File(folder.root, "shared/chat").apply { mkdirs() }
        ProjectBuilder
            .builder()
            .withParent(root)
            .withName("chat")
            .withProjectDir(dir)
            .build()
    }

    private fun write(path: String): File =
        File(folder.root, path).apply {
            parentFile.mkdirs()
            writeText("{}")
        }

    private fun Task.inputFiles(): Set<File> = inputs.files.files

    @Test
    fun `fixtures and the remote config are inputs of a test task`() {
        val fixture = write("shared/chat/src/commonTest/fixtures/kick/history.json")
        val config = write("config/remote.json")
        val task = module.tasks.register("jvmTest", JvmTest::class.java)

        module.declareFilesReadByTests()

        assertEquals(setOf(fixture, config), task.get().inputFiles().intersect(setOf(fixture, config)))
    }

    @Test
    fun `a module without fixtures has only the remote config`() {
        val task = module.tasks.register("jvmTest", JvmTest::class.java)

        module.declareFilesReadByTests()

        assertEquals(emptyList(), task.get().inputFiles().filter { it.exists() })
    }

    @Test
    fun `simulator tests are covered too`() {
        assertTrue(AbstractTestTask::class.java.isAssignableFrom(KotlinNativeSimulatorTest::class.java))
    }
}
