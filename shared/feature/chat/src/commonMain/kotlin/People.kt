package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.HiddenPerson
import io.github.kemurixd.lurk.core.model.Platform

/** Some of Kick's notices name a person without a number, and the name stands in for it. */
internal val ChatAuthor.hasNumber: Boolean get() = !id.equals(name, ignoreCase = true)

internal fun ChatAuthor.isSameAs(other: ChatAuthor) = id == other.id || login == other.login

/** Those of one service. A number is for good, and the name finds those who come without one. */
internal data class HiddenPeople(
    private val ids: Set<String> = emptySet(),
    private val logins: Set<String> = emptySet(),
) {
    fun has(author: ChatAuthor) = author.id in ids || author.login in logins
}

internal fun List<HiddenPerson>.on(platform: Platform): HiddenPeople {
    val here = filter { it.platform == platform }
    return HiddenPeople(here.mapTo(HashSet()) { it.id }, here.mapTo(HashSet()) { it.name })
}
