package io.github.kemurixd.lurk.feature.common

import kotlin.test.Test
import kotlin.test.assertFalse

class FeaturesTest {
    @Test
    fun nothingThatComesLaterIsReady() {
        Feature.entries.forEach { assertFalse(Features.ready(it), it.name) }
    }
}
