# Lurk

Twitch and Kick in one app.

Lurk is a free, open source app for watching Twitch and Kick on Android phones, Android TV, iPhone and Apple TV. It is in early development and there is nothing to install yet.

## Progress

The four apps are built together from one shared core, each with its own native screens. The first alpha comes out when all seven steps are finished.

| Step | What it adds | Status |
|---|---|---|
| 1. Watch | See who is live on Twitch and Kick, and watch without signing in | In progress |
| 2. Read chat | Twitch and Kick chat with 7TV, BTTV and FFZ emotes | Planned |
| 3. Sign in | Your accounts, one Following list, and signing in on a TV from your phone | Planned |
| 4. Full player | Quality, mini-player, picture-in-picture, background audio, audio-only mode, and your own proxies for Twitch | Planned |
| 5. Discover | Categories, search and channel pages | Planned |
| 6. Send chat | Messages, replies and an emote picker, on phones | Planned |
| 7. Alpha | Settings, themes, updates and the first release | Planned |

The shared core for step 1 is done, and so are the live channel lists on Android phones and iPhone. The watching screens on phones are being built now. The TV screens come next.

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

The apps are being built on the [`feat/slice-1`](https://github.com/kemuriXD/Lurk/tree/feat/slice-1) branch. Build instructions will be added here once that work is in `main`.

## Disclaimer

Lurk is an independent project. It is not affiliated with, endorsed by or connected to Twitch Interactive, Inc. or Kick Streaming Pty Ltd. It relies on unofficial APIs that can change or break without notice. Use it at your own risk.

## Licence

Lurk is free software, released under the [GNU General Public License v3.0](LICENSE). The licence includes an additional permission that allows linking with certain proprietary libraries; it is at the end of the LICENSE file.
