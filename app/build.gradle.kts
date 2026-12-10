import java.util.Properties

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    // alias(libs.plugins.google.gms.google.services)
}

android {
    namespace = "com.yoshi0311.sharedledger"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.yoshi0311.sharedledger"
        minSdk = 24
        targetSdk = 36
        // 판 번호는 gradle.properties 에 둔다 — tools/release.py 가 올리고 커밋한다
        versionCode = providers.gradleProperty("appVersionCode").get().toInt()
        versionName = providers.gradleProperty("appVersionName").get()
        // 앱 안 업데이트가 받은 APK 를 맞춰 보는 릴리스 인증서 지문과, 새 판을 찾는 저장소(둘 다 공개 값)
        buildConfigField("String", "RELEASE_CERT", "\"" + providers.gradleProperty("appReleaseCert").getOrElse("") + "\"")
        buildConfigField("String", "RELEASE_REPO", "\"" + providers.gradleProperty("appReleaseRepo").get() + "\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "NAVER_CLIENT_ID",     "\"${localProps["naver.client.id"] ?: ""}\"")
        buildConfigField("String", "NAVER_CLIENT_SECRET", "\"${localProps["naver.client.secret"] ?: ""}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID","\"${localProps["google.web.client.id"] ?: ""}\"")
    }

    sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")   // DB 이전 시험(MigrationTest)이 옛 판 모양을 읽는다

    buildTypes {
        release {
            // 서명은 Gradle 이 아니라 tools/release.py 가 apksigner 로 한다(키 회전 계보는 Gradle 이 못 다룬다).
            // 여기서는 서명하지 않은 APK 만 만든다
            signingConfig = null
            // ponytail: 줄이기(R8) 끔 — 폰에서 써 온 디버그 빌드와 똑같이 움직이게(Gson·Retrofit 모델이 잘려 동기화가 깨지는 일 막기).
            // 켜려면 proguard-rules.pro 를 채우고 릴리스 빌드로 동기화·로그인을 먼저 확인할 것
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // 디버그는 따로 깔린다. 옛 키(debug)만으로 서명한 빌드가 키를 회전한 진짜 앱과 부딪혀
            // "지우고 다시 깔기"를 권하는 일이 없게 — 지우면 가계부 자료가 사라진다.
            // 구글·네이버 로그인은 패키지 이름을 보므로 디버그 앱에서 로그인하려면 .debug 도 등록해야 한다
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Core & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Retrofit & OkHttp
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)

    // Hilt (Dependency Injection)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Coroutines
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Firebase
    // implementation(platform(libs.firebase.bom))
    // implementation(libs.firebase.messaging)

    // OAuth - Credential Manager (Google Sign-In)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services.auth)
    implementation(libs.googleid)

    // SplashScreen
    implementation(libs.androidx.core.splashscreen)

    // OAuth - Naver Login SDK
    implementation(libs.naver.oauth)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}