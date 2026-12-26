package io.github.kemurixd.lurk.designsystem.component

import java.text.NumberFormat
import java.util.Locale

/** The full viewer count with the locale's thousands separators: `20,052` in English, `20.052` in German. */
fun formatViewerCount(
    count: Long,
    locale: Locale,
): String = NumberFormat.getIntegerInstance(locale).format(count)
