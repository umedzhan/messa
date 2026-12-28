import java.util.Properties
import java.security.SecureRandom

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// API kalitni niqoblash uchun tasodifiy baytlar (har yig'ishda yangi)
val keyMask: ByteArray = SecureRandom().let { r -> ByteArray(32).also { r.nextBytes(it) } }
val keyIdMask: Int = SecureRandom().nextInt()

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "uz.messa.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "uz.messa.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "0.5.6"
        // https://my.telegram.org/apps dan olinadi; bo'sh bo'lsa ilova birinchi ochilishda so'raydi
        // APK ichida ochiq satr bo'lib turmasligi uchun XOR niqob bilan saqlanadi (ApiKeys.kt ochadi).
        // Bu faqat oddiy "strings" qidiruvidan himoya; jiddiy teskari muhandislikka qarshi emas.
        val mask = keyMask
        val hashBytes = local.getProperty("telegram.apiHash")?.trim().orEmpty().toByteArray()
        val hex = { b: ByteArray -> b.joinToString("") { "%02x".format(it) } }
        val idMask = keyIdMask
        buildConfigField("int", "TG_API_ID_X", ((local.getProperty("telegram.apiId")?.trim()?.toIntOrNull()?.takeUnless { project.hasProperty("shots") } ?: 0) xor idMask).toString())
        buildConfigField("int", "TG_API_ID_M", idMask.toString())
        buildConfigField("String", "TG_API_HASH_X", "\"${hex(ByteArray(hashBytes.size) { (hashBytes[it].toInt() xor mask[it % mask.size].toInt()).toByte() })}\"")
        buildConfigField("String", "TG_API_HASH_M", "\"${hex(mask)}\"")
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    // Qo'ng'iroqlar: libtgcalls_messa.so (tgcalls + WebRTC) oldindan yig'ilgan - tools/tgcalls/README.md
    signingConfigs {
        create("release") {
            local.getProperty("release.storeFile")?.let { storeFile = file(it) }
            storePassword = local.getProperty("release.storePassword")
            keyAlias = local.getProperty("release.keyAlias")
            keyPassword = local.getProperty("release.keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // release.enabled=true bo'lsa - local.properties dagi kalit (repodan tashqarida) bilan imzolanadi
            signingConfig = if (local.getProperty("release.enabled") == "true" && local.getProperty("release.storeFile") != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "androidx.compose.ui.text.ExperimentalTextApi",
            "androidx.compose.animation.ExperimentalSharedTransitionApi",
            "androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
}

dependencies {
    implementation(project(":tdlib"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.nav3)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.service)
    implementation(libs.nav3.runtime)
    implementation(libs.nav3.ui)
    implementation(libs.adaptive)
    implementation(libs.adaptive.nav3)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    implementation(libs.media3.session)
    implementation(libs.datastore)
    implementation(libs.coil.compose)
    implementation(libs.lottie.compose)
    implementation(libs.jlatexmath)
    implementation(libs.jlatexmath.cyrillic)
    implementation(libs.jlatexmath.greek)
    implementation(libs.coroutines.android)
    implementation(libs.exifinterface)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.video)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.material.color.utilities)
    testImplementation(libs.junit)
}

// Ekran rasmlari (telefonsiz, soxta ma'lumot bilan): ./gradlew :app:testDebugUnitTest -Pshots --tests '*Shots*'
// Natija: app/build/shots/*.png. Oddiy yig'ish va testlarga ta'sir qilmaydi.
if (project.hasProperty("shots")) {
    android.testOptions.unitTests.isIncludeAndroidResources = true
    android.sourceSets.getByName("test").kotlin.directories.add("src/shots/java")
    android.testOptions.unitTests.all { it.maxHeapSize = "2g"; it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
    dependencies {
        testImplementation("org.robolectric:robolectric:4.18.1")
        testImplementation(platform(libs.compose.bom))
        testImplementation("androidx.compose.ui:ui-test-junit4")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
    }
}
