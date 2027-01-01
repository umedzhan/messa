<h1 align="center">Messa</h1>

<p align="center">
  Барномаи ғайрирасмии Telegram барои Android бо тарҳи Material 3 Expressive.<br>
  <a href="README.md">English</a> · <b>Тоҷикӣ</b>
</p>

<p align="center">
  <a href="https://github.com/umedzhan/messa/releases/latest"><img alt="Нашри охирин" src="https://img.shields.io/github/v/release/umedzhan/messa"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/github/license/umedzhan/messa"></a>
</p>

<p align="center">
  <img src="docs/screenshots/tg/chats.webp" width="19%" alt="Рӯйхати чатҳо бо ҳикояҳо, ҷузвдонҳо ва панели шинокунанда">
  <img src="docs/screenshots/tg/chat.webp" width="19%" alt="Чати шахсӣ бо ҷавобҳо ва порчаи код">
  <img src="docs/screenshots/tg/group.webp" width="19%" alt="Чати гурӯҳӣ дар мавзӯи торик">
  <img src="docs/screenshots/tg/player.webp" width="19%" alt="Плеери мусиқӣ">
  <img src="docs/screenshots/tg/look.webp" width="19%" alt="Танзимоти намуди зоҳирӣ">
</p>

<p align="center"><sub>Одамон ва паёмҳои дар расмҳо буда сохтаанд.</sub></p>

Messa аз сифр бо Kotlin ва Jetpack Compose дар асоси [TDLib](https://core.telegram.org/tdlib), китобхонаи худи Telegram, навишта шудааст. Он нусхаи тағйирёфтаи барномаи расмӣ нест.

## Боргирӣ

APK-ро аз [нашри охирин](https://github.com/umedzhan/messa/releases/latest) гиред ва бо ҳисоби Telegram-и худ ворид шавед. Дастгоҳи ARM бо Android 8.0 ё навтар лозим аст.

## Имкониятҳо

- **Чатҳо:** чатҳои махфӣ, гурӯҳҳо, каналҳо, мавзӯъҳои форум, ҷузвдонҳо, бойгонӣ, пурсишҳо, тарҷумаи паёмҳо
- **Ҳаракати табиӣ:** чат аз сатри худ калон шуда кушода мешавад ва боз ба ҳамон ҷо пӯшида мешавад, ҳаракати «ба қафо» бошад аз паси ангушт меравад
- **Зангҳо:** зангҳои шахсии овозӣ ва видеоӣ, зангҳои овозии гурӯҳӣ
- **Ҳикояҳо:** тамошо, нашр ва рӯйхати бинандагон
- **Навигариҳо:** паёмҳои каналҳои шумо ва каналҳои тавсияшуда дар як ҷо
- **Медиа:** плеери мусиқӣ, плеери видео бо тирезаи хурд, стикерҳо ва эмоҷиҳои ҷунбон
- **Намуди зоҳирӣ:** рангҳо аз тасвири замина, палитраҳо, мавзӯи равшан ва торик, заминаи чат, ҳолати фишурда, панели шинокунандаи поён
- **Махфият:** рамзи қулф, тасдиқи дуқадама, истисноҳои махфият, прокси
- **Ҳисобҳо:** то панҷ ҳисоб дар як вақт
- **Забонҳо:** англисӣ, тоҷикӣ ва ӯзбекӣ

## Маҳдудиятҳо

- Зангҳо танҳо дар телефонҳои ARM-и 64-бита (`arm64-v8a`) кор мекунанд, яъне қариб дар ҳамаи телефонҳои нав.
- Огоҳиномаҳои Firebase нестанд. Барои сари вақт расидани паёмҳо Messa дар замина пайваст мемонад, инро дар танзимот хомӯш кардан мумкин аст.
- Messa ҳанӯз ҷавон аст ва зуд тағйир меёбад. Агар ягон чиз кор накунад, [хабар диҳед](https://github.com/umedzhan/messa/issues).

## Худатон созед

1. Калиди API-и худро аз [my.telegram.org/apps](https://my.telegram.org/apps) гиред. Ҳар як барномаи Telegram бояд калиди худро дошта бошад.
2. Онро ба файли `local.properties` нависед, git ин файлро намегирад. Агар нанависед, барнома калидро ҳангоми кушодани аввал мепурсад.

   ```properties
   telegram.apiId=123456
   telegram.apiHash=0123456789abcdef0123456789abcdef
   ```
3. Созед ва насб кунед:

   ```sh
   ./gradlew :app:assembleRelease
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

Нусхаи сохтаи шумо бо калиди debug имзо мешавад. Барои калиди худ дар `local.properties` инҳоро нависед: `release.enabled=true`, `release.storeFile`, `release.storePassword`, `release.keyAlias` ва `release.keyPassword`.

### Санҷишҳо

```sh
./gradlew :app:testDebugUnitTest           # санҷишҳои оддӣ
./gradlew :app:testDebugUnitTest -Pshots   # экранҳоро бе телефон низ мекашад
```

### Чӣ дар куҷост

| Роҳ | Дарунаш |
|---|---|
| `app/src/main/java/uz/messa/app/ui` | Экранҳо |
| `app/src/main/java/uz/messa/app/td` | Муштарии TDLib ва ҳолати барнома |
| `app/src/main/java/uz/messa/app/calls` | Зангҳо |
| `app/src/shots` | Санҷиши экранҳо ва маълумоти сохтаи онҳо |
| `tdlib` | TDLib-и тайёр |
| `tools/tgcalls` | Тарзи аз нав сохтани китобхонаи зангҳо |

## Литсензия

Messa таҳти литсензияи [GPL-3.0](LICENSE) паҳн мешавад. Дар дохили он:

- TDLib: Boost Software License 1.0
- tgcalls: LGPL-3.0
- WebRTC: BSD
- Қисмҳои Telegram барои Android: GPL-2.0 ё навтар
- Ҳуруфи Google Sans Flex: SIL Open Font License 1.1

Messa барномаи расмии Telegram нест ва ба Telegram вобастагӣ надорад.
