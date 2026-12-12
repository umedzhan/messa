# libtgcalls_messa.so

Telegram qo'ng'iroqlari (tgcalls + WebRTC) uchun oldindan yig'ilgan kutubxona:
`app/src/main/jniLibs/arm64-v8a/libtgcalls_messa.so`.

Manba: DrKLO/Telegram `21f7d109da6ab3506c9e9577f98c6a38771ab335` (GPLv2; tgcalls - LGPLv3, WebRTC - BSD).

Qayta yig'ish:

1. Telegram repo'sini sparse rejimda oling: `TMessagesProj/jni/{voip,third_party,prebuild}`,
   submodullar: `tgcalls`, `third_party/{absl,libyuv,boringssl,dav1d,ffmpeg,libvpx,openh264,wamr,xiph/opus}`
   (ffmpeg/libvpx/openh264/wamr dan faqat sarlavha fayllari kerak).
2. `jni/CMakeLists.txt` ni shu papkadagi bilan almashtiring, `messa_calls.cpp` va `exports.map` ni
   `jni/messa/` ga, `FileLog.h` ni `jni/tgnet/FileLog.h` ga qo'ying, `jitter_estimator.patch` ni qo'llang.
3. NDK 27.1 yoki 28.2 (SDK cmake 3.22.1 + ninja), faqat arm64:

```
cmake -G Ninja -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=arm64-v8a \
      -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release path/to/jni
ninja tgcalls_messa && llvm-strip --strip-unneeded libtgcalls_messa.so
```

`-ffast-math`: Telegram uni `tgcalls`, `tgcalls_tp`, `voipandroid` ga PUBLIC qo'yadi. Yangi clang bu bayroq bilan
`isnan/isinf` tekshiruvlarini olib tashlaydi - WebRTC kadr vaqti/jitter hisoblari NaN bo'lib, video ~1 soniyadan keyin
qotib qoladi. Bizning CMakeLists oxirida bu bayroq barcha targetlardan olib tashlanadi (`-fno-fast-math`).

Java tomoni: `org.webrtc.*` va `org.telegram.messenger.voip.VideoCapturerDevice` Telegram'dan olingan,
`org.telegram.messenger.*` dagi qolgan klasslar - Messa'ning kichik o'rinbosarlari.
