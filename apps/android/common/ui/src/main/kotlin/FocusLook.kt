package io.github.kemurixd.lurk.android.common.ui

/** How a TV shows what has the focus. */
enum class FocusLook {
    /** A line around anything with a picture, and around tabs and filters, where white already means chosen. */
    OUTLINE,

    /** A solid fill behind buttons and rows of text only. What stands on it has to change its colour too. */
    FILL,
}
