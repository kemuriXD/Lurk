package io.github.kemurixd.lurk.android.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Starts the made-up chat, changes it and stops it:
 *
 *     adb shell am broadcast -n io.github.kemurixd.lurk/.android.app.BusyChatReceiver --ei rate 11
 *
 * `rate` is how many messages a second, `burst` how many more at once. `--ez off true` brings the real chat back.
 */
class BusyChatReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.getBooleanExtra("off", false)) return BusyChat.stop()
        BusyChat.run(intent.getIntExtra("rate", BusyChat.rate))
        BusyChat.burst(intent.getIntExtra("burst", 0))
    }
}
