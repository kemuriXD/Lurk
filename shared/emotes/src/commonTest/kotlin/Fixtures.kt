package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.testing.readModuleFile

/** Reads a file under `src/commonTest/fixtures`. */
fun fixture(path: String): String = readModuleFile("src/commonTest/fixtures/$path")
