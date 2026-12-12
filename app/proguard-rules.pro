-dontwarn org.slf4j.**

# tgcalls/WebRTC JNI klass va metodlarni nomlar bo'yicha qidiradi
-keep class uz.messa.app.calls.TgCalls { *; }
-keep class uz.messa.app.calls.GroupCalls { *; }
-keep class org.webrtc.** { *; }
-keep class org.telegram.messenger.voip.** { *; }
-dontwarn org.webrtc.**
