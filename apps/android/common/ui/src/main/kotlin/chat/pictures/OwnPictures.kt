package io.github.kemurixd.lurk.android.common.ui.chat.pictures

/** Where a build for measuring puts emotes that need no network. The app itself leaves it empty. */
object OwnPictures {
    /** The file at an address, or null when it is to be loaded as usual. */
    @Volatile
    var source: ((url: String) -> ByteArray?)? = null
}
