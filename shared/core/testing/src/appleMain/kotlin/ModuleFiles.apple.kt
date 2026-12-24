package io.github.kemurixd.lurk.core.testing

import platform.Foundation.NSProcessInfo

// Tests in a simulator start in its root folder, so the build passes the module folder along.
internal actual fun moduleDirectory(): String =
    checkNotNull(NSProcessInfo.processInfo.environment["LURK_MODULE_DIR"] as String?) { "LURK_MODULE_DIR is not set" }
