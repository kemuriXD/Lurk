// Generated. Change the source instead.
@file:Suppress("MagicNumber")

package io.github.kemurixd.lurk.android.common.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Immutable
data class ColorTokens(
    /** Behind everything. */
    val background: Color,
    /** Barely above the background. */
    val surfaceLow: Color,
    /** Bars, sheets, notices, quiet buttons and pictures still loading. */
    val surface: Color,
    /** What is chosen, and buttons on a surface. */
    val surfaceHigh: Color,
    /** Text and icons; also the fill of the main button and of a focused one. */
    val text: Color,
    /** On a fill in the text colour. */
    val onText: Color,
    /** Second lines and icons at rest. */
    val textQuiet: Color,
    /** Where you are, what is chosen, and waiting. */
    val accent: Color,
    /** On the accent. */
    val onAccent: Color,
    /** The live dot. */
    val live: Color,
    /** The sign-in button only. */
    val twitch: Color,
    /** On Twitch purple. */
    val onTwitch: Color,
    /** The sign-in button only. */
    val kick: Color,
    /** On Kick green. */
    val onKick: Color,
    /** Twitch's logo by itself. */
    val twitchLogo: Color,
    /** Kick's logo by itself. The bright green can't be read on white. */
    val kickLogo: Color,
    /** Text and icons over a picture. */
    val onVideo: Color,
    /** Second lines over a picture. */
    val onVideoQuiet: Color,
    /** Behind numbers on a picture. */
    val videoLabel: Color,
    /** Over the page behind a sheet. */
    val dim: Color,
)

object Tokens {
    val dark: ColorTokens =
        ColorTokens(
            background = Color(0xFF0E0F11),
            surfaceLow = Color(0xFF14161A),
            surface = Color(0xFF1A1C20),
            surfaceHigh = Color(0xFF26292F),
            text = Color(0xFFF4F5F7),
            onText = Color(0xFF0E0F11),
            textQuiet = Color(0xFFA0A6B0),
            accent = Color(0xFF4FD1DE),
            onAccent = Color(0xFF06262B),
            live = Color(0xFFFF5252),
            twitch = Color(0xFF9146FF),
            onTwitch = Color(0xFFFFFFFF),
            kick = Color(0xFF53FC18),
            onKick = Color(0xFF0B1A05),
            twitchLogo = Color(0xFFA970FF),
            kickLogo = Color(0xFF53FC18),
            onVideo = Color(0xFFF4F5F7),
            onVideoQuiet = Color(0xFFD5D8DD),
            videoLabel = Color(0xB8000000),
            dim = Color(0x94000000),
        )

    val light: ColorTokens =
        ColorTokens(
            background = Color(0xFFF7F8FA),
            surfaceLow = Color(0xFFEFF1F4),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFE6E9ED),
            text = Color(0xFF14161A),
            onText = Color(0xFFFFFFFF),
            textQuiet = Color(0xFF5B626D),
            accent = Color(0xFF0F6B78),
            onAccent = Color(0xFFFFFFFF),
            live = Color(0xFFFF5252),
            twitch = Color(0xFF9146FF),
            onTwitch = Color(0xFFFFFFFF),
            kick = Color(0xFF53FC18),
            onKick = Color(0xFF0B1A05),
            twitchLogo = Color(0xFF9146FF),
            kickLogo = Color(0xFF1F9A00),
            onVideo = Color(0xFFF4F5F7),
            onVideoQuiet = Color(0xFFD5D8DD),
            videoLabel = Color(0xB8000000),
            dim = Color(0x94000000),
        )

    /** The colours of the theme in use. */
    val color: ColorTokens
        @Composable @ReadOnlyComposable
        get() = LocalColors.current

    val space = SpaceTokens

    val text = TextTokens
}

object SpaceTokens {
    object Phone {
        val margin = 20.dp
        val touch = 48.dp
        val rowHeight = 74.dp
        val rowStep = 100.dp
        val pictureWidth = 132.dp
        val pictureHeight = 74.dp
        val pictureCorner = 12.dp
        val messageGap = 22.dp
    }

    object Tv {
        val margin = 48.dp
        val contentStart = 112.dp
        val contentWidth = 800.dp
        val firstRow = 92.dp
        val rowTop = 92.dp
        val channelStep = 213.dp
        val cardStep = 272.dp
        val pictureWidth = 256.dp
        val pictureHeight = 144.dp
        val spotlightWidth = 256.dp
        val spotlightHeight = 144.dp
        val spotlightCardStep = 272.dp
        val spotlightTitle = 290.dp
        val spotlightRow = 331.dp
        val spotlightStep = 248.dp
        val messageRoom = 52.dp
        val categoryStep = 193.dp
        val pictureCorner = 12.dp
        val messageGap = 26.dp
    }
}

object TextTokens {
    object Phone {
        /** Page title. */
        val page = geist(28, FontWeight.Bold, line = 1.3, tracking = -0.02)

        /** Title of a full-page message. */
        val message = geist(22, FontWeight.SemiBold)

        /** Title of a sheet, and of a message over the video. */
        val sheet = geist(18, FontWeight.SemiBold)

        /** Channel name and the chosen page tab. */
        val name = geist(17, FontWeight.SemiBold, line = 1.3)

        /** A page tab that isn't chosen, and choices in a sheet. */
        val tab = geist(17, FontWeight.Medium, line = 1.3)

        /** The filter button. */
        val filter = geist(16, FontWeight.Medium)

        /** Text of a full-page message. */
        val body = geist(15, FontWeight.Normal)

        /** Buttons. */
        val button = geist(15, FontWeight.SemiBold)

        /** Stream title and category. */
        val detail = geist(14, FontWeight.Normal, line = 1.3)

        /** Viewers, and notices. */
        val number = geist(14, FontWeight.Medium, line = 1.3)

        /** Running time. */
        val time = geist(13, FontWeight.Medium, line = 1.3)

        /** Bottom bar. */
        val bar = geist(12, FontWeight.Medium, line = 1.3)

        /** Bottom bar, the current place. */
        val barChosen = geist(12, FontWeight.SemiBold, line = 1.3)
    }

    object Tv {
        /** Channel name in Spotlight. */
        val hero = geist(44, FontWeight.Bold)

        /** Page title. */
        val page = geist(30, FontWeight.Bold, line = 1.3, tracking = -0.02)

        /** Title of a message over the video. */
        val videoMessage = geist(30, FontWeight.SemiBold)

        /** Title of a full-page message. */
        val message = geist(28, FontWeight.SemiBold)

        /** Channel name while watching. */
        val watching = geist(21, FontWeight.SemiBold)

        /** Stream title in Spotlight. */
        val heroTitle = geist(19, FontWeight.Normal)

        /** Title of a row. */
        val section = geist(18, FontWeight.SemiBold)

        /** The menu on the left. */
        val menu = geist(18, FontWeight.Medium)

        /** Text of a full-page message. */
        val body = geist(18, FontWeight.Normal)

        /** Running time while watching. */
        val time = geist(17, FontWeight.Medium)

        /** Buttons. */
        val button = geist(16, FontWeight.SemiBold)

        /** Category and viewers in Spotlight. */
        val heroDetail = geist(16, FontWeight.Normal)

        /** Channel name on a card. */
        val name = geist(15, FontWeight.SemiBold, line = 1.3)

        /** Filters, page tabs and notices. */
        val chip = geist(15, FontWeight.Medium, line = 1.3)

        /** Stream title while watching. */
        val watchingTitle = geist(15, FontWeight.Normal)

        /** Category on a card. */
        val detail = geist(13, FontWeight.Normal, line = 1.3)

        /** Viewers and running time on a picture. */
        val number = geist(13, FontWeight.Medium, line = 1.3)
    }
}
