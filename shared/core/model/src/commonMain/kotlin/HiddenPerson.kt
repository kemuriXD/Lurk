package io.github.kemurixd.lurk.core.model

import kotlinx.serialization.Serializable

/**
 * Somebody whose messages the viewer doesn't want to see, in any chat of [platform]. [id] is the number the service
 * knows them by. Whoever has the same name on the other service is somebody else. [name] is for showing only.
 */
@Serializable
data class HiddenPerson(
    val platform: Platform,
    val id: String,
    val name: String,
)
