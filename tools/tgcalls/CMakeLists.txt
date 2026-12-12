# Messa: faqat tgcalls + WebRTC'ni bitta libtgcalls.so ga yig'ish (Telegram jni/CMakeLists asosida)
cmake_minimum_required(VERSION 3.16)
project(tgcalls_messa C CXX ASM)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(CMAKE_CXX_FLAGS "-DANDROID -g0 -Os -I${CMAKE_HOME_DIRECTORY}/messa_shim")
set(CMAKE_C_FLAGS "-w -std=c11 -DANDROID -D_LARGEFILE_SOURCE=1 -g0 -Os -Wno-error=implicit-function-declaration")
set(CMAKE_ASM_FLAGS "${CFLAGS} -x assembler-with-cpp")
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -ffunction-sections -fdata-sections -fvisibility=hidden")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -ffunction-sections -fdata-sections -fvisibility=hidden -fvisibility-inlines-hidden -w")
set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,--gc-sections -Wl,--icf=safe -Wl,-Bsymbolic")

set(CAN_COMPILE_SME FALSE CACHE INTERNAL "Disable libyuv SME" FORCE)
add_subdirectory(third_party/libyuv ${CMAKE_CURRENT_BINARY_DIR}/libyuv EXCLUDE_FROM_ALL)

set(ABSL_PROPAGATE_CXX_STD ON)
set(ABSL_BUILD_TESTING OFF)
set(ABSL_ENABLE_INSTALL OFF)
add_subdirectory(third_party/absl ${CMAKE_CURRENT_BINARY_DIR}/absl EXCLUDE_FROM_ALL)
add_library(webrtc_absl INTERFACE)
target_link_libraries(webrtc_absl INTERFACE absl::base absl::strings absl::str_format absl::cord absl::synchronization absl::time absl::status absl::statusor
        absl::hash absl::flat_hash_map absl::flat_hash_set absl::flags absl::flags_parse absl::random_random absl::random_distributions absl::crc32c absl::log absl::check)

foreach(L avutil avformat avcodec swresample swscale crypto ssl opus vpx dav1d)
    add_library(${L}_pre STATIC IMPORTED)
    if(L STREQUAL "opus" OR L STREQUAL "vpx" OR L STREQUAL "dav1d")
        set_target_properties(${L}_pre PROPERTIES IMPORTED_LOCATION ${CMAKE_HOME_DIRECTORY}/prebuild/lib/${ANDROID_ABI}/lib${L}.a)
    else()
        set_target_properties(${L}_pre PROPERTIES IMPORTED_LOCATION ${CMAKE_HOME_DIRECTORY}/prebuild/lib/${ANDROID_ABI}/lib${L}.a)
    endif()
endforeach()

include(${CMAKE_HOME_DIRECTORY}/voip/CMakeLists.txt)

# Telegram'ning o'z JNI fayli (Telegram Java klasslariga bog'langan) o'rniga - messa/messa_calls.cpp
get_target_property(VA_SRC voipandroid SOURCES)
list(REMOVE_ITEM VA_SRC voip/org_telegram_messenger_voip_Instance.cpp)
set_target_properties(voipandroid PROPERTIES SOURCES "${VA_SRC}")

add_library(tgcalls_messa SHARED messa/messa_calls.cpp)
target_link_libraries(tgcalls_messa
        -Wl,--whole-archive rnnoise openh264 voipandroid -Wl,--no-whole-archive
        webrtc_absl tgcalls wasm tgcalls_tp
        swscale_pre avformat_pre avcodec_pre swresample_pre vpx_pre dav1d_pre opus_pre yuv avutil_pre ssl_pre crypto_pre
        log z GLESv2 EGL android OpenSLES)
target_link_options(tgcalls_messa PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--version-script=${CMAKE_HOME_DIRECTORY}/messa/exports.map")

# Messa: -ffast-math yangi clang'da isnan/isinf tekshiruvlarini olib tashlaydi (WebRTC vaqt/kadr hisoblari NaN bo'lib, video qotadi).
# Telegram bayroqlari PUBLIC (bog'liq targetlarga ham o'tadi), shuning uchun ham o'z, ham interfeys ro'yxatidan olib tashlanadi.
foreach(T tgcalls tgcalls_tp voipandroid rnnoise tgcalls_messa)
    if(TARGET ${T})
        foreach(P COMPILE_OPTIONS INTERFACE_COMPILE_OPTIONS)
            get_target_property(O ${T} ${P})
            if(O)
                list(REMOVE_ITEM O -ffast-math)
                set_target_properties(${T} PROPERTIES ${P} "${O}")
            endif()
        endforeach()
        target_compile_options(${T} PRIVATE -fno-fast-math)
    endif()
endforeach()
