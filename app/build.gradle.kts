plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// امضای نسخه Release فقط از متغیرهای محیطی خوانده می‌شود (GitHub Secrets).
// هیچ کلید یا رمزی در مخزن ذخیره نمی‌شود.
val releaseStoreFile: String? = System.getenv("RASA_KEYSTORE_PATH")
val releaseStorePassword: String? = System.getenv("RASA_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = System.getenv("RASA_KEY_ALIAS")
val releaseKeyPassword: String? = System.getenv("RASA_KEY_PASSWORD")
val hasReleaseSigning = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
    .all { !it.isNullOrBlank() }

android {
    namespace = "com.rasa.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rasa.app"
        minSdk = 26
        targetSdk = 35
        // شماره نسخه باید هر بار بیشتر شود تا اندروید نسخه جدید را «به‌روزرسانی» بداند.
        // در GitHub Actions از شماره اجرای workflow استفاده می‌شود؛ محلی از RASA_VERSION_CODE یا ۱.
        versionCode = (System.getenv("RASA_VERSION_CODE") ?: System.getenv("GITHUB_RUN_NUMBER"))?.toIntOrNull() ?: 1
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
    }

    signingConfigs {
        // کلید ثابت نسخه Debug (عمومی و بدون ارزش امنیتی؛ فقط برای ثابت‌ماندن امضا).
        // بدون آن هر Build امضای تصادفی می‌گیرد و اندروید نصب روی نسخه قبلی را رد می‌کند.
        getByName("debug") {
            storeFile = file("rasa-debug.keystore")
            storePassword = "rasa-debug"
            keyAlias = "rasadebug"
            keyPassword = "rasa-debug"
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    testOptions { unitTests { isIncludeAndroidResources = true } }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.runtime)
}
