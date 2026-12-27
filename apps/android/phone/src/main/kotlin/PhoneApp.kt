package io.github.kemurixd.lurk.android.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens

/** Everything the app shows on a phone or tablet. */
@Composable
fun PhoneApp(modifier: Modifier = Modifier) {
    LurkTheme { Box(modifier.fillMaxSize().background(Tokens.color.background).testTag("phone")) }
}
