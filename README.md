# Messa — norasmiy Telegram mijozi
Kotlin · Jetpack Compose · Material 3 Expressive 1.5.0 · TDLib.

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

Release APK hozircha debug kalit bilan imzolanadi: tarqatishdan oldin o'z kalitingizni qo'ying.
