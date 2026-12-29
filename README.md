# Lurk

Twitch and Kick in one app.

Lurk is a free, open source app for watching Twitch and Kick on Android phones, Android TV, iPhone and Apple TV. It is in early development and there is nothing to install yet.

## Progress

The four apps are built together from one shared core, each with its own native screens. The first alpha comes out when all seven steps are finished.

| Step | What it adds | Status |
|---|---|---|
| 1. Watch | See who is live on Twitch and Kick, and watch without signing in | Done |
| 2. Read chat | Twitch and Kick chat with 7TV, BTTV and FFZ emotes | Planned |
| 3. Sign in | Your accounts, one Following list, and signing in on a TV from your phone | Planned |
| 4. Full player | Quality, mini-player, picture-in-picture, background audio, audio-only mode, and your own proxies for Twitch | Planned |
| 5. Discover | Categories, search and channel pages | Planned |
| 6. Send chat | Messages, replies and an emote picker, on phones | Planned |
| 7. Alpha | Settings, themes, updates and the first release | Planned |

All four apps can list the live channels on Twitch and Kick and play them full screen, without signing in. The TV apps also have Spotlight, a page with the biggest live channels and categories. Next is a round of design work so that each app feels at home on its system, and then chat.

Mini-player, picture-in-picture and background audio are for phones only. Notifications, clips and designed tablet layouts come after the alpha.

## Platforms

| | Oldest version |
|---|---|
| Android phone and Android TV | Android 8 |
| iPhone | iOS 18 |
| Apple TV | tvOS 18 |

Android phones and TVs use the same app, which shows the right layout for the screen.

## Install

Builds will be published on [GitHub Releases](https://github.com/kemuriXD/Lurk/releases), starting with the alpha. No app store listing is planned. The iPhone and Apple TV builds will be unsigned, so you will have to sign them yourself with a sideloading tool.

## Community

Join the [Lurk Discord](https://discord.gg/xGkSXG92sQ) for project updates, questions and feedback.

## Building

You need JDK 17. Gradle downloads the newer Java it runs on by itself.

For Android phones and TVs, install the Android SDK and run:

```
./gradlew :apps:android:app:assembleDebug
```

The app is then in `apps/android/app/build/outputs/apk/debug`.

For iPhone and Apple TV, you need a Mac with Apple silicon and Xcode 27. Open `apps/apple/Lurk.xcodeproj` and run the `Lurk` scheme for iPhone or `LurkTV` for Apple TV. Xcode builds the shared core first, so the first build takes a while. Simulators need no signing. For a real device, create `apps/apple/Signing.local.xcconfig` with your team ID:

```
DEVELOPMENT_TEAM = YOUR_TEAM_ID
```

## Disclaimer

Lurk is an independent project. It is not affiliated with, endorsed by or connected to Twitch Interactive, Inc. or Kick Streaming Pty Ltd. It relies on unofficial APIs that can change or break without notice. Use it at your own risk.

## Licence

Lurk is free software, released under the [GNU General Public License v3.0](LICENSE). The licence includes an additional permission that allows linking with certain proprietary libraries; it is at the end of the LICENSE file.
