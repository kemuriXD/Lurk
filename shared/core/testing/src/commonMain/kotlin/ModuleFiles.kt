package io.github.kemurixd.lurk.core.testing

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString

/** The folder of the module under test, which paths in tests are relative to. */
internal expect fun moduleDirectory(): String

/** A file or folder given by its [path] from the folder of the module under test. */
fun modulePath(path: String): Path = Path(moduleDirectory(), path)

fun readModuleFile(path: String): String = SystemFileSystem.source(modulePath(path)).buffered().use { it.readString() }
