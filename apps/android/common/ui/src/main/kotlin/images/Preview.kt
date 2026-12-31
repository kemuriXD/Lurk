package io.github.kemurixd.lurk.android.common.ui.images

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.decode.DataSource
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import io.github.kemurixd.lurk.android.common.ui.UsualTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/** Where Twitch serves its previews from. */
private const val TWITCH_PICTURES = "static-cdn.jtvnw.net"

/** How long a picture takes to come in over the grey shape. */
private const val FADE_MILLIS = 150

/** The loader for every picture in the app. */
fun lurkImageLoader(context: Context): ImageLoader = lurkImageLoader(context, firstDecode)

internal fun lurkImageLoader(
    context: Context,
    first: FirstDecode,
): ImageLoader =
    ImageLoader
        .Builder(context)
        .components {
            add(first)
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = {
                        OkHttpClient
                            .Builder()
                            .addInterceptor(FailedPictureInterceptor)
                            .addInterceptor(MissingPreviewInterceptor(setOf(TWITCH_PICTURES)))
                            .build()
                    },
                ),
            )
        }.build()

/**
 * A channel's live preview. Its address changes every few minutes, so the picture shown before stays until the new one
 * has arrived. A size that is not at hand yet starts with the one another part of the app has shown.
 *
 * In a list it [fadesIn], unless it is at hand. [onAnswer] is called with true once there is something to see, and with
 * false when nothing will come.
 */
@Composable
fun Preview(
    url: String,
    channel: Any,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fadesIn: Boolean = false,
    onAnswer: (Boolean) -> Unit = {},
) {
    var before by remember(channel) { mutableStateOf<String?>(null) }
    val coming = remember(channel) { Coming(isThere = !fadesIn) }
    val scope = rememberCoroutineScope()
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
        modifier =
            modifier.graphicsLayer {
                alpha = coming.strength
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
        contentScale = contentScale,
        onState = { state ->
            if (state is AsyncImagePainter.State.Success) before = url
            if (state.painter != null) {
                coming.show(isAtHand = !state.hasJustCome, scope)
                onAnswer(true)
            } else if (state is AsyncImagePainter.State.Error) {
                onAnswer(false)
            }
        },
    )
}

private val AsyncImagePainter.State.hasJustCome: Boolean
    get() = this is AsyncImagePainter.State.Success && result.dataSource != DataSource.MEMORY_CACHE

/** How far the first picture of a channel has come in. The ones after it take its place. */
private class Coming(
    isThere: Boolean,
) {
    private val share = Animatable(0f)
    private var isThere by mutableStateOf(isThere)
    private var isAsked = isThere

    /** To be read in a layer, so that nothing is drawn anew on the way. */
    val strength: Float get() = if (isThere) 1f else share.value

    fun show(
        isAtHand: Boolean,
        scope: CoroutineScope,
    ) {
        if (isAsked) return
        isAsked = true
        if (isAtHand) {
            isThere = true
        } else {
            scope.launch(UsualTime) { share.animateTo(1f, tween(FADE_MILLIS)) }
        }
    }
}
