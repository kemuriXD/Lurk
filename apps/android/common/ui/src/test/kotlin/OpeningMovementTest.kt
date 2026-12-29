package io.github.kemurixd.lurk.android.common.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The movement as it was signed off, at chosen moments. The numbers come from the drawing it was signed off with. */
class OpeningMovementTest {
    private val pose = OpeningPose()

    private fun assertPose(
        millis: Int,
        zoom: Float = 1f,
        top: Float = 1f,
        foot: Float = 1f,
        face: Float = 1f,
        look: Pair<Float, Float> = 0f to 0f,
        lid: Float = 1f,
        hole: Float = 0f,
        dim: Float = 0f,
        page: Float = 0f,
    ) {
        pose.moveTo(millis.toFloat())
        val expected = listOf(zoom, top, foot, face, look.first, look.second, lid, hole, dim, page)
        val actual =
            with(pose) { listOf(zoom, top, foot, face, lookX, lookY, lid, hole, dim, this.page) }
        expected.zip(actual).forEachIndexed { index, (wanted, got) ->
            assertEquals("value $index at $millis ms", wanted, got, 0.002f)
        }
    }

    @Test
    fun atRestItIsTheLogo() =
        with(pose) {
            assertEquals(
                listOf(1f, 1f, 1f, 1f, 0.54f, 0.43f, 1f, 0f, 0f, 0f),
                listOf(zoom, top, foot, face, lookX, lookY, lid, hole, dim, page),
            )
        }

    @Test
    fun itStartsWithNothing() = assertPose(0, zoom = 0f, top = 0f, foot = 0f, face = 0f, look = 1f to 0.43f)

    @Test
    fun theWallGoesUp() {
        assertPose(60, zoom = 0.9884f, top = 0f, foot = 0f, face = 0f, look = 1f to 0.43f)
        assertPose(120, zoom = 1.0018f, top = 0.3972f, foot = 0f, face = 0f, look = 1f to 0.43f)
        assertPose(200, top = 0.9459f, foot = 0f, face = 0f, look = 1f to 0.43f)
    }

    @Test
    fun theFootRollsOutALittleTooFarAndSettles() {
        assertPose(300, top = 1.0147f, foot = 0.603f, face = 0f, look = 1f to 0.43f)
        assertPose(400, foot = 1.0118f, face = 0f, look = 1f to 0.43f)
    }

    @Test
    fun theFaceComesOutALittleTooFarAndSettles() {
        assertPose(600, face = 0.8538f, look = 1f to 0.43f)
        assertPose(700, face = 1.088f, look = 1f to 0.43f)
    }

    @Test
    fun itTurnsToTheViewerAndBlinks() {
        assertPose(850, look = 0.3443f to 0.1481f, lid = 0.1f)
        assertPose(900, look = 0.0259f to 0.0111f, lid = 0.5091f)
        assertPose(960)
    }

    @Test
    fun thePupilOpensAndTheLogoGoesDark() {
        assertPose(1_100, hole = 0.0564f, dim = 0.0645f)
        assertPose(1_200, hole = 0.1995f, dim = 0.7097f)
        assertPose(1_300, hole = 0.4798f, dim = 1f, page = 0.4583f)
        assertPose(1_400, hole = 0.8463f, dim = 1f, page = 1f)
        assertPose(OPENING_MILLIS, hole = 1f, dim = 1f, page = 1f)
    }

    @Test
    fun thePageFadesInOnceTheLogoIsDark() {
        pose.moveTo(1_245f)
        assertEquals(1f to 0f, pose.dim to pose.page)
        pose.moveTo(1_365f)
        assertEquals(1f, pose.page)
    }
}
