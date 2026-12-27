package io.github.kemurixd.lurk.android.common.app.player

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.hls.HlsDataSourceFactory

/**
 * The HLS data sources of [PlaybackService]'s player. Every playlist ([C.DATA_TYPE_MANIFEST]: the master and each
 * media playlist) loads through [current]'s session; segments, init segments and keys load straight from the CDN
 * through [http], with the grant's headers. A segment never touches the session.
 */
@UnstableApi
class PlayerDataSourceFactory(
    private val current: CurrentSession,
    private val http: DataSource.Factory,
) : HlsDataSourceFactory {
    override fun createDataSource(dataType: Int): DataSource =
        if (dataType == C.DATA_TYPE_MANIFEST) {
            SessionPlaylistDataSource(current)
        } else {
            ResolvingDataSource(http.createDataSource()) { spec ->
                val headers = current.headers
                if (headers.isEmpty()) spec else spec.withAdditionalHeaders(headers)
            }
        }
}
