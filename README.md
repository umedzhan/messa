<h1 align="center">Messa</h1>

<p align="center">
  An unofficial Telegram client for Android, built with Material 3 Expressive.<br>
  <b>English</b> · <a href="README.tg.md">Тоҷикӣ</a>
</p>

<p align="center">
  <a href="https://github.com/umedzhan/messa/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/umedzhan/messa"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/github/license/umedzhan/messa"></a>
</p>

<p align="center">
  <img src="docs/screenshots/en/chats.webp" width="19%" alt="Chat list with stories, folders and a floating bar">
  <img src="docs/screenshots/en/chat.webp" width="19%" alt="Private chat with replies and a code block">
  <img src="docs/screenshots/en/group.webp" width="19%" alt="Group chat in the dark theme">
  <img src="docs/screenshots/en/player.webp" width="19%" alt="Music player">
  <img src="docs/screenshots/en/look.webp" width="19%" alt="Appearance settings">
</p>

<p align="center"><sub>People and messages in the screenshots are made up.</sub></p>

Messa is written from scratch in Kotlin and Jetpack Compose on top of [TDLib](https://core.telegram.org/tdlib), Telegram's own library. It is not a fork of the official app.

## Download

Get the APK from the [latest release](https://github.com/umedzhan/messa/releases/latest) and sign in with your Telegram account. You need an ARM device with Android 8.0 or newer.

## Features

- **Chats:** secret chats, groups, channels, forum topics, folders, archive, polls, message translation
- **Motion:** a chat grows out of its row and closes back into it, and the back gesture follows your finger
- **Calls:** one-to-one voice and video calls, group voice calls
- **Stories:** watch, post and see who viewed them
- **News feed:** posts from your channels and recommended ones in one place
- **Media:** music player, video player with picture-in-picture, animated stickers and emoji
- **Your look:** wallpaper colours, palettes, light and dark themes, chat wallpapers, compact mode, floating bottom bar
- **Privacy:** passcode, two-step verification, privacy exceptions, proxy
- **Accounts:** up to five at once
- **Languages:** English, Tajik and Uzbek

## Known limits

- Calls work only on 64-bit ARM phones (`arm64-v8a`), which covers almost every recent phone.
- There is no Firebase push. To deliver messages on time, Messa keeps a background connection, which you can turn off in the settings.
- Messa is young and changes quickly. If something breaks, please [open an issue](https://github.com/umedzhan/messa/issues).

## Build it yourself

1. Get your own API key at [my.telegram.org/apps](https://my.telegram.org/apps). Every Telegram app needs its own.
2. Add it to `local.properties`, which git ignores. If you skip this, the app asks for the key on first launch.

   ```properties
   telegram.apiId=123456
   telegram.apiHash=0123456789abcdef0123456789abcdef
   ```
3. Build and install:

   ```sh
   ./gradlew :app:assembleRelease
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

Your build is signed with the debug key. To use your own, set `release.enabled=true`, `release.storeFile`, `release.storePassword`, `release.keyAlias` and `release.keyPassword` in `local.properties`.

### Tests

```sh
./gradlew :app:testDebugUnitTest           # unit tests
./gradlew :app:testDebugUnitTest -Pshots   # also draws the screens without a phone
```

### Where things are

| Path | What is inside |
|---|---|
| `app/src/main/java/uz/messa/app/ui` | Screens |
| `app/src/main/java/uz/messa/app/td` | TDLib client and app state |
| `app/src/main/java/uz/messa/app/calls` | Calls |
| `app/src/shots` | Screen tests and their made-up data |
| `tdlib` | Prebuilt TDLib |
| `tools/tgcalls` | How to rebuild the calls library |

## Licence

Messa is released under [GPL-3.0](LICENSE). It includes:

- TDLib: Boost Software License 1.0
- tgcalls: LGPL-3.0
- WebRTC: BSD
- Parts of Telegram for Android: GPL-2.0 or later
- Google Sans Flex font: SIL Open Font License 1.1

Messa is not an official Telegram app and is not affiliated with Telegram.
