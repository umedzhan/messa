# tdlib moduli
- `TdApi.java`, `Client.java`, `libtdjni.so`, `libcryptox.so`, `libsslx.so`:
  https://github.com/TGX-Android/tdlib, commit `4396573b3c12173c258a13cd5509be7746773748`
  (tdlib/td `1b9efe84d6e9a2e2f6eadeeea32b0726d2b8c25d`, NDK 30.0.16248370, android-24). SHA-256 LFS bilan tekshirilgan.
- `libc++_shared.so`: rasmiy android-ndk-r30-linux.zip (30.0.16248370). NDK r28 nusxasi yaramaydi:
  unda `std::__ndk1::__hash_memory` yo'q va ilova ochilishda qulaydi.

Yangilashda uchala qismni birga almashtiring.
