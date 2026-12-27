package io.github.kemurixd.lurk.android.common.ui.images

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import okhttp3.OkHttpClient

/** Where Twitch serves its previews from. */
private const val TWITCH_PICTURES = "static-cdn.jtvnw.net"

/** The loader for every picture in the app. */
fun lurkImageLoader(context: Context): ImageLoader =
    ImageLoader
        .Builder(context)
        .components {
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = {
                        OkHttpClient.Builder().addInterceptor(MissingPreviewInterceptor(setOf(TWITCH_PICTURES))).build()
                    },
                ),
            )
        }.build()

/**
 * A channel's live preview. Its address changes every few minutes, so the picture shown before stays until the new one
 * has arrived. A size that is not at hand yet starts with the one another part of the app has shown.
 */
@Composable
fun Preview(
    url: String,
    channel: Any,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var before by remember(channel) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val request =
        remember(url) {
            ImageRequest
                .Builder(context)
                .data(url)
                .memoryCacheKey(url)
                .placeholderMemoryCacheKey(before ?: url)
                .build()
        }
    AsyncImage(
        model = request,
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
        onSuccess = { before = url },
    )
}
