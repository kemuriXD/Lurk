package io.github.kemurixd.lurk.feature.player

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase

// Without a name every driver gets a database of its own.
internal actual fun inMemoryDriver(): SqlDriver =
    NativeSqliteDriver(
        schema = LurkDatabase.Schema,
        name = "",
        onConfiguration = { it.copy(name = null, inMemory = true) },
    )
