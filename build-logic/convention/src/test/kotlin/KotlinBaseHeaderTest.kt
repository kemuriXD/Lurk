import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KotlinBaseHeaderTest {
    private val classWrapper =
        "+ (instancetype)_createClassWrapperForExternalRCRef:(void *)ref" +
            " NS_SWIFT_NAME(__createClassWrapper(externalRCRef:));"
    private val protocolWrapper =
        "+ (KotlinBase *)_createProtocolWrapperForExternalRCRef:(void *)ref\n" +
            "        conformsTo:(NS_NOESCAPE BOOL (^ _Nullable)(Class candidate))conformsTo" +
            " NS_SWIFT_NAME(__createProtocolWrapper(externalRCRef:conformsTo:));"
    private val header =
        """
        + (instancetype)createRetainedWrapper:(struct ObjHeader *)obj;
        /** @see `+_createProtocolWrapperForExternalRCRef:` */
        $classWrapper
        $protocolWrapper
        - (void *)externalRCRef NS_REFINED_FOR_SWIFT NS_RETURNS_INNER_POINTER;
        """.trimIndent()

    @Test
    fun `says that both wrappers are handed over retained`() {
        val fixed =
            header
                .replace("ref NS_SWIFT_NAME", "ref NS_RETURNS_RETAINED NS_SWIFT_NAME")
                .replace("conformsTo NS_SWIFT_NAME", "conformsTo NS_RETURNS_RETAINED NS_SWIFT_NAME")

        assertEquals(fixed, KotlinBaseHeader.withOwnership(header))
    }

    @Test
    fun `leaves a header alone that already says so`() {
        val fixed = KotlinBaseHeader.withOwnership(header)

        assertEquals(fixed, KotlinBaseHeader.withOwnership(fixed))
    }

    @Test
    fun `fails when a Swift export has no task that writes the header`() {
        val renamed = listOf("iosSimulatorArm64DebugWriteSPMPackage", "embedSwiftExportForXcode")

        assertFailsWith<IllegalStateException> { KotlinBaseHeader.requireWriter(renamed) }
    }

    @Test
    fun `accepts a Swift export that writes the header and builds without one`() {
        KotlinBaseHeader.requireWriter(listOf("iosSimulatorArm64DebugGenerateSPMPackage", "embedSwiftExportForXcode"))
        KotlinBaseHeader.requireWriter(listOf("compileKotlinIosSimulatorArm64", "jvmTest"))
    }

    @Test
    fun `fails when a wrapper is missing`() {
        assertFailsWith<IllegalStateException> { KotlinBaseHeader.withOwnership(header.replace(classWrapper, "")) }
    }
}
