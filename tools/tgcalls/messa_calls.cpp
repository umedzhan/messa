// Messa: tgcalls (WebRTC) ga JNI ko'prik - 1:1 qo'ng'iroqlar.
// Java tomoni: uz.messa.app.calls.TgCalls (callback'lar) va org.telegram.messenger.voip.VideoCapturerDevice.
#include <jni.h>
#include <android/log.h>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include <array>
#include <cstring>

#include "Instance.h"
#include "InstanceImpl.h"
#include "v2/InstanceV2Impl.h"
#include "v2/InstanceV2ReferenceImpl.h"
#include "platform/android/AndroidContext.h"
#include "VideoCaptureInterface.h"
#include "sdk/android/native_api/base/init.h"
#include "sdk/android/native_api/jni/jvm.h"
#include "sdk/android/native_api/video/wrapper.h"
#include "modules/utility/include/jvm_android.h"
#include "rtc_base/ssl_adapter.h"
#include "media/base/media_constants.h"

using namespace tgcalls;

namespace {
const auto reg1 = Register<InstanceImpl>();
const auto reg2 = Register<InstanceV2Impl>();
const auto reg3 = Register<InstanceV2ReferenceImpl>();

JavaVM* gVm = nullptr;
jclass gCallsClass = nullptr;
jmethodID mState, mBars, mSignaling, mRemoteMedia, mStopped;
bool webrtcReady = false;

struct Holder {
    std::unique_ptr<Instance> instance;
    std::shared_ptr<PlatformContext> context;
    std::shared_ptr<VideoCaptureInterface> capture;
    std::shared_ptr<rtc::VideoSinkInterface<webrtc::VideoFrame>> sink;
    jobject peer = nullptr;
};

template <typename F> void withEnv(F f) {
    JNIEnv* env = webrtc::AttachCurrentThreadIfNeeded();
    f(env);
}

jbyteArray toJava(JNIEnv* env, const std::vector<uint8_t>& v) {
    jbyteArray a = env->NewByteArray((jsize) v.size());
    env->SetByteArrayRegion(a, 0, (jsize) v.size(), (const jbyte*) v.data());
    return a;
}

std::string str(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string r(c);
    env->ReleaseStringUTFChars(s, c);
    return r;
}

void initWebRtc(JNIEnv* env) {
    if (webrtcReady) return;
    webrtc::InitAndroid(gVm);
    webrtc::JVM::Initialize(gVm);
    rtc::InitializeSSL();
    webrtcReady = true;
}
}

extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    gVm = vm;
    JNIEnv* env; vm->GetEnv((void**) &env, JNI_VERSION_1_6);
    jclass c = env->FindClass("uz/messa/app/calls/TgCalls");
    gCallsClass = (jclass) env->NewGlobalRef(c);
    mState = env->GetMethodID(c, "onState", "(I)V");
    mBars = env->GetMethodID(c, "onSignalBars", "(I)V");
    mSignaling = env->GetMethodID(c, "onSignalingData", "([B)V");
    mRemoteMedia = env->GetMethodID(c, "onRemoteMedia", "(II)V");
    mStopped = env->GetMethodID(c, "onStopped", "(Ljava/lang/String;)V");
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT jobjectArray JNICALL Java_uz_messa_app_calls_TgCalls_nativeVersions(JNIEnv* env, jclass) {
    auto v = Meta::Versions();
    jobjectArray a = env->NewObjectArray((jsize) v.size(), env->FindClass("java/lang/String"), nullptr);
    for (size_t i = 0; i < v.size(); i++) env->SetObjectArrayElement(a, (jsize) i, env->NewStringUTF(v[i].c_str()));
    return a;
}

extern "C" JNIEXPORT jint JNICALL Java_uz_messa_app_calls_TgCalls_nativeMaxLayer(JNIEnv*, jclass) { return Meta::MaxLayer(); }

/**
 * servers: har biri uchun id, ipv4, ipv6, port, login, parol, peerTag (16 bayt yoki bo'sh), turi:
 * 0 - Telegram reflector (UDP), 1 - reflector (TCP), 2 - WebRTC STUN/TURN (turn=flags&1, stun=flags&2).
 */
extern "C" JNIEXPORT jlong JNICALL Java_uz_messa_app_calls_TgCalls_nativeStart(JNIEnv* env, jobject thiz,
        jstring version, jbyteArray key, jboolean outgoing, jlongArray ids, jobjectArray ipv4, jobjectArray ipv6, jintArray ports,
        jobjectArray logins, jobjectArray passwords, jobjectArray tags, jintArray kinds, jboolean p2p, jint maxLayer, jint netType,
        jstring customParameters, jstring logPath, jlong videoCapture, jobject remoteSink) {
    initWebRtc(env);
    auto holder = new Holder();
    holder->peer = env->NewGlobalRef(thiz);
    jobject peer = holder->peer;

    auto keyValue = std::make_shared<std::array<uint8_t, 256>>();
    env->GetByteArrayRegion(key, 0, 256, (jbyte*) keyValue->data());

    if (videoCapture) holder->capture = *reinterpret_cast<std::shared_ptr<VideoCaptureInterface>*>(videoCapture);
    holder->context = std::make_shared<AndroidContext>(env, thiz, nullptr, false);

    Descriptor d = {
        .config = Config{
            .initializationTimeout = 30.0, .receiveTimeout = 20.0, .dataSaving = DataSaving::Never,
            .enableP2P = p2p == JNI_TRUE, .enableStunMarking = false,
            .enableAEC = true, .enableNS = true, .enableAGC = true, .enableVolumeControl = true,
            .logPath = {str(env, logPath)}, .maxApiLayer = maxLayer,
            .enableHighBitrateVideo = true, .preferredVideoCodecs = {cricket::kVp9CodecName},
            .customParameters = str(env, customParameters),
        },
        .encryptionKey = EncryptionKey(std::move(keyValue), outgoing == JNI_TRUE),
        .videoCapture = holder->capture,
        .stateUpdated = [peer](State s) { withEnv([&](JNIEnv* e) { e->CallVoidMethod(peer, mState, (jint) s); }); },
        .signalBarsUpdated = [peer](int n) { withEnv([&](JNIEnv* e) { e->CallVoidMethod(peer, mBars, (jint) n); }); },
        .remoteMediaStateUpdated = [peer](AudioState a, VideoState v) { withEnv([&](JNIEnv* e) { e->CallVoidMethod(peer, mRemoteMedia, (jint) a, (jint) v); }); },
        .signalingDataEmitted = [peer](const std::vector<uint8_t>& data) {
            withEnv([&](JNIEnv* e) { jbyteArray a = toJava(e, data); e->CallVoidMethod(peer, mSignaling, a); e->DeleteLocalRef(a); });
        },
    };
    d.version = str(env, version);

    jsize n = env->GetArrayLength(ids);
    std::vector<jlong> idv(n); env->GetLongArrayRegion(ids, 0, n, idv.data());
    std::vector<jint> pv(n); env->GetIntArrayRegion(ports, 0, n, pv.data());
    std::vector<jint> kv(n); env->GetIntArrayRegion(kinds, 0, n, kv.data());
    for (jsize i = 0; i < n; i++) {
        std::string v4 = str(env, (jstring) env->GetObjectArrayElement(ipv4, i));
        std::string v6 = str(env, (jstring) env->GetObjectArrayElement(ipv6, i));
        std::string login = str(env, (jstring) env->GetObjectArrayElement(logins, i));
        std::string pass = str(env, (jstring) env->GetObjectArrayElement(passwords, i));
        int kind = kv[i] & 0xff, flags = kv[i] >> 8;
        auto push = [&](RtcServer s) {
            d.rtcServers.push_back(s);
            if (!v6.empty()) { s.host = v6; d.rtcServers.push_back(s); }
        };
        if (kind == 2) {
            // WebRTC: STUN va/yoki TURN
            RtcServer s; s.id = (uint8_t) idv[i]; s.host = v4; s.port = (uint16_t) pv[i]; s.login = login; s.password = pass;
            if (flags & 2) { s.isTurn = false; push(s); }
            if (flags & 1) { s.isTurn = true; push(s); }
        } else {
            RtcServer s; s.id = (uint8_t) idv[i]; s.host = v4; s.port = (uint16_t) pv[i]; s.isTurn = true; s.isTcp = kind == 1;
            push(s);
            Endpoint ep;
            ep.endpointId = idv[i];
            ep.host = EndpointHost{v4, v6};
            ep.port = (uint16_t) pv[i];
            ep.type = kind == 1 ? EndpointType::TcpRelay : EndpointType::UdpRelay;
            auto tag = (jbyteArray) env->GetObjectArrayElement(tags, i);
            if (tag && env->GetArrayLength(tag) >= 16) env->GetByteArrayRegion(tag, 0, 16, (jbyte*) ep.peerTag);
            d.endpoints.push_back(ep);
        }
    }
    holder->instance = Meta::Create(d.version, std::move(d));
    if (!holder->instance) { env->DeleteGlobalRef(holder->peer); delete holder; return 0; }
    if (remoteSink) {
        holder->sink = webrtc::JavaToNativeVideoSink(env, remoteSink);
        holder->instance->setIncomingVideoOutput(holder->sink);
    }
    holder->instance->setNetworkType((NetworkType) netType);
    return (jlong) holder;
}

static Holder* H(jlong h) { return reinterpret_cast<Holder*>(h); }

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeSignaling(JNIEnv* env, jobject, jlong h, jbyteArray data) {
    if (!h || !H(h)->instance) return;
    jsize n = env->GetArrayLength(data);
    std::vector<uint8_t> v(n);
    env->GetByteArrayRegion(data, 0, n, (jbyte*) v.data());
    H(h)->instance->receiveSignalingData(v);
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeMute(JNIEnv*, jobject, jlong h, jboolean m) { if (h && H(h)->instance) H(h)->instance->setMuteMicrophone(m); }
extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeNetwork(JNIEnv*, jobject, jlong h, jint t) { if (h && H(h)->instance) H(h)->instance->setNetworkType((NetworkType) t); }

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeSetVideo(JNIEnv*, jobject, jlong h, jlong capture) {
    if (!h || !H(h)->instance) return;
    auto* holder = H(h);
    holder->capture = capture ? *reinterpret_cast<std::shared_ptr<VideoCaptureInterface>*>(capture) : nullptr;
    holder->instance->setVideoCapture(holder->capture);
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeStop(JNIEnv*, jobject, jlong h) {
    if (!h) return;
    auto* holder = H(h);
    if (!holder->instance) return;
    holder->instance->stop([holder](const FinalState& fs) {
        withEnv([&](JNIEnv* e) {
            jstring log = e->NewStringUTF(fs.debugLog.c_str());
            e->CallVoidMethod(holder->peer, mStopped, log);
            e->DeleteLocalRef(log);
            e->DeleteGlobalRef(holder->peer);
        });
        delete holder;
    });
}

// ---- Kamera (video qo'ng'iroq) ----
extern "C" JNIEXPORT jlong JNICALL Java_uz_messa_app_calls_TgCalls_nativeCreateCapture(JNIEnv* env, jclass, jobject localSink, jboolean front) {
    initWebRtc(env);
    auto ctx = std::make_shared<AndroidContext>(env, nullptr, nullptr, false);
    auto cap = VideoCaptureInterface::Create(StaticThreads::getThreads(), front ? "front" : "back", false, ctx);
    if (localSink) cap->setOutput(webrtc::JavaToNativeVideoSink(env, localSink));
    return (jlong) new std::shared_ptr<VideoCaptureInterface>(std::move(cap));
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeSwitchCamera(JNIEnv*, jclass, jlong c, jboolean front) {
    if (c) (*reinterpret_cast<std::shared_ptr<VideoCaptureInterface>*>(c))->switchToDevice(front ? "front" : "back", false);
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeCaptureState(JNIEnv*, jclass, jlong c, jint state) {
    if (c) (*reinterpret_cast<std::shared_ptr<VideoCaptureInterface>*>(c))->setState((VideoState) state);
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_TgCalls_nativeDestroyCapture(JNIEnv*, jclass, jlong c) {
    delete reinterpret_cast<std::shared_ptr<VideoCaptureInterface>*>(c);
}

// ---------------------------------------------------------------- Guruh qo'ng'iroqlari (video chatlar, ovoz)
#include "group/GroupInstanceCustomImpl.h"
#include "StaticThreads.h"

namespace {
struct GroupHolder {
    std::unique_ptr<GroupInstanceCustomImpl> instance;
    std::shared_ptr<PlatformContext> context;
    jobject peer = nullptr;
};
jmethodID gNet = nullptr, gLevels = nullptr, gPayload = nullptr;

void groupMethods(JNIEnv* env) {
    if (gNet) return;
    jclass c = env->FindClass("uz/messa/app/calls/GroupCalls");
    gNet = env->GetMethodID(c, "onNetwork", "(Z)V");
    gLevels = env->GetMethodID(c, "onLevels", "([I[F[Z)V");
    gPayload = env->GetMethodID(c, "onJoinPayload", "(Ljava/lang/String;I)V");
}
GroupHolder* GH(jlong h) { return reinterpret_cast<GroupHolder*>(h); }
}

extern "C" JNIEXPORT jlong JNICALL Java_uz_messa_app_calls_GroupCalls_nativeGroupStart(JNIEnv* env, jobject thiz, jstring logPath) {
    initWebRtc(env);
    groupMethods(env);
    auto h = new GroupHolder();
    h->peer = env->NewGlobalRef(thiz);
    jobject peer = h->peer;
    h->context = std::make_shared<AndroidContext>(env, nullptr, thiz, false);
    GroupInstanceDescriptor d;
    d.threads = StaticThreads::getThreads();
    d.config = GroupConfig{.need_log = false, .logPath = {str(env, logPath)}};
    d.networkStateUpdated = [peer](GroupNetworkState s) { withEnv([&](JNIEnv* e) { e->CallVoidMethod(peer, gNet, (jboolean) s.isConnected); }); };
    d.audioLevelsUpdated = [peer](GroupLevelsUpdate const& u) {
        withEnv([&](JNIEnv* e) {
            jsize n = (jsize) u.updates.size();
            std::vector<jint> ss(n); std::vector<jfloat> lv(n); std::vector<jboolean> vc(n);
            for (jsize i = 0; i < n; i++) {
                ss[i] = (jint) u.updates[i].ssrc;
                lv[i] = u.updates[i].value.isMuted ? 0.f : u.updates[i].value.level;
                vc[i] = !u.updates[i].value.isMuted && u.updates[i].value.voice;
            }
            jintArray a = e->NewIntArray(n); jfloatArray b = e->NewFloatArray(n); jbooleanArray c = e->NewBooleanArray(n);
            e->SetIntArrayRegion(a, 0, n, ss.data()); e->SetFloatArrayRegion(b, 0, n, lv.data()); e->SetBooleanArrayRegion(c, 0, n, vc.data());
            e->CallVoidMethod(peer, gLevels, a, b, c);
            e->DeleteLocalRef(a); e->DeleteLocalRef(b); e->DeleteLocalRef(c);
        });
    };
    // requestMediaChannelDescriptions berilmaydi: shunda har bir kiruvchi ssrc ovoz kanali sifatida darhol qo'shiladi
    d.initialEnableNoiseSuppression = true;
    d.videoContentType = VideoContentType::None;
    h->instance = std::make_unique<GroupInstanceCustomImpl>(std::move(d));
    h->instance->setConnectionMode(GroupConnectionMode::GroupConnectionModeNone, false, true);
    h->instance->emitJoinPayload([peer](GroupJoinPayload const& p) {
        withEnv([&](JNIEnv* e) { jstring s = e->NewStringUTF(p.json.c_str()); e->CallVoidMethod(peer, gPayload, s, (jint) p.audioSsrc); e->DeleteLocalRef(s); });
    });
    return (jlong) h;
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_GroupCalls_nativeGroupJoined(JNIEnv* env, jobject, jlong h, jstring response) {
    if (!h) return;
    GH(h)->instance->setConnectionMode(GroupConnectionMode::GroupConnectionModeRtc, true, true);
    GH(h)->instance->setJoinResponsePayload(str(env, response));
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_GroupCalls_nativeGroupMute(JNIEnv*, jobject, jlong h, jboolean m) { if (h) GH(h)->instance->setIsMuted(m); }

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_GroupCalls_nativeGroupVolume(JNIEnv*, jobject, jlong h, jint ssrc, jdouble v) { if (h) GH(h)->instance->setVolume((uint32_t) ssrc, v); }

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_GroupCalls_nativeGroupRemoveSsrcs(JNIEnv* env, jobject, jlong h, jintArray ssrcs) {
    if (!h) return;
    jsize n = env->GetArrayLength(ssrcs);
    std::vector<jint> v(n); env->GetIntArrayRegion(ssrcs, 0, n, v.data());
    GH(h)->instance->removeSsrcs(std::vector<uint32_t>(v.begin(), v.end()));
}

extern "C" JNIEXPORT void JNICALL Java_uz_messa_app_calls_GroupCalls_nativeGroupStop(JNIEnv* env, jobject, jlong h) {
    if (!h) return;
    auto g = GH(h);
    g->instance->stop(nullptr);
    g->instance.reset();
    env->DeleteGlobalRef(g->peer);
    delete g;
}
