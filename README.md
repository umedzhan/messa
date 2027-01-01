# Messa — norasmiy Telegram mijozi
Kotlin · Jetpack Compose · Material 3 Expressive 1.5.0 · TDLib.

Tayyor APK: [Releases](https://github.com/umedzhan/messa/releases/latest). Android 8.0 va undan yangi.

## Sozlash
`local.properties` ichiga https://my.telegram.org/apps dan olingan kalitni yozing (yoki ilova birinchi ochilganda kiriting):

    telegram.apiId=123456
    telegram.apiHash=0123456789abcdef0123456789abcdef

## Buyruqlar
    ./gradlew --no-daemon :app:testDebugUnitTest
    ./gradlew --no-daemon :app:assembleRelease
    adb install -r app/build/outputs/apk/release/app-release.apk

## Tuzilishi
- `tdlib/` – TDLib yig'masi (manbasi va yangilash qoidasi: `tdlib/README.md`)
- `app/.../td` – TDLib klienti, holat ombori, formatlash
- `app/.../ui` – ekranlar; `notify` – bildirishnomalar va fon ulanishi; `data` – sozlamalar

- `app/src/shots` – ekranlarni telefonsiz chizib ko'rish: `./gradlew :app:testDebugUnitTest -Pshots --tests '*ShotsTest*'`
- `tools/tgcalls` – qo'ng'iroqlar kutubxonasini qayta yig'ish

O'zingiz yig'sangiz, release APK debug kalit bilan imzolanadi. O'z kalitingiz uchun `local.properties` ga `release.enabled=true`, `release.storeFile`, `release.storePassword`, `release.keyAlias`, `release.keyPassword` yozing.
Har kim o'z API kalitini ishlatishi kerak; `local.properties` git'ga qo'shilmaydi.

## Litsenziya
GPL-3.0 (`LICENSE`). Ichidagi boshqa loyihalar:
- TDLib – Boost Software License 1.0 (`tdlib/LICENCE-TGX`)
- tgcalls – LGPL-3.0, WebRTC – BSD, Telegram for Android qismlari – GPL-2.0 yoki undan keyingi (`tools/tgcalls/README.md`)
- Google Sans Flex shrifti – SIL Open Font License 1.1

Messa Telegram'ning rasmiy ilovasi emas va Telegram bilan bog'liq emas.
