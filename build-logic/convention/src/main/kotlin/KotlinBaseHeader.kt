import java.io.File

/**
 * Corrects the Objective-C header through which Swift gets Kotlin objects.
 *
 * The runtime hands a wrapper over already retained, but the header does not say so. Swift then retains it once more
 * and never lets go, so every Kotlin object that is returned to Swift stays in memory. Kotlin makes the same correction
 * from 2.5.10 on (KT-90382); this can go once the project uses that.
 */
object KotlinBaseHeader {
    const val NAME = "KotlinBase.h"
    private const val RETAINED = "NS_RETURNS_RETAINED"
    private val swiftNames = listOf("__createClassWrapper(", "__createProtocolWrapper(").map { "NS_SWIFT_NAME($it" }

    fun withOwnership(header: String): String =
        swiftNames.fold(header) { text, name ->
            check(name in text) { "$NAME has no $name...). See if this correction is still needed." }
            if ("$RETAINED $name" in text) text else text.replace(name, "$RETAINED $name")
        }

    /** Corrects every copy under [folder]. */
    fun correctIn(folder: File) {
        val copies = folder.walkTopDown().filter { it.name == NAME }.toList()
        check(copies.isNotEmpty()) { "No $NAME under $folder" }
        copies.forEach { it.writeText(withOwnership(it.readText())) }
    }
}
