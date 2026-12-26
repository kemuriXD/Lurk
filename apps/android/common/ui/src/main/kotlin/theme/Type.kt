package io.github.kemurixd.lurk.android.common.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.R

/** Only the weights the drawings use. Letters it doesn't have, such as Arabic, come from the system's fonts. */
val Geist =
    FontFamily(
        Font(R.font.geist_regular, FontWeight.Normal),
        Font(R.font.geist_medium, FontWeight.Medium),
        Font(R.font.geist_semibold, FontWeight.SemiBold),
        Font(R.font.geist_bold, FontWeight.Bold),
    )

/** [line] and [tracking] are multiples of [size]. Without [line] the font's own line height counts. */
internal fun geist(
    size: Int,
    weight: FontWeight,
    line: Double? = null,
    tracking: Double = 0.0,
): TextStyle =
    TextStyle(
        fontFamily = Geist,
        fontSize = size.sp,
        fontWeight = weight,
        lineHeight = line?.em ?: TextUnit.Unspecified,
        letterSpacing = tracking.em,
    )
