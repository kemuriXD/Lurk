package io.github.kemurixd.lurk.platform.twitch

import io.github.kemurixd.lurk.core.testing.modulePath
import io.github.kemurixd.lurk.core.testing.readModuleFile
import kotlinx.io.files.SystemFileSystem

/** Reads a file under `src/commonTest/fixtures`. */
fun fixture(path: String): String = readModuleFile("src/commonTest/fixtures/$path")

/** Reads every file directly inside a fixture directory as (name, text), sorted by name. */
fun fixtureDir(path: String): List<Pair<String, String>> =
    SystemFileSystem
        .list(modulePath("src/commonTest/fixtures/$path"))
        .map { it.name to fixture("$path/${it.name}") }
        .sortedBy { it.first }
