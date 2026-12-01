plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "kr.co.comicstore.anyak"
    compileSdk = 35

    defaultConfig {
        applicationId = "kr.co.comicstore.anyak"
        minSdk = 26          // 안드로이드 8.0 이상
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
    }

    // 클라우드에서 빌드할 때마다 같은 키로 서명해야 폰에 덮어 깔 수 있다.
    // 키는 GitHub 비밀값으로 들어오고, 없으면(PC 빌드 등) 기본 디버그 키를 쓴다.
    val ks = System.getenv("SIGN_KEYSTORE")
    val ksPw = System.getenv("SIGN_PASSWORD")
    if (ks != null && ksPw != null && file(ks).exists()) {
        signingConfigs {
            getByName("debug") {
                storeFile = file(ks)
                storePassword = ksPw
                keyAlias = "anyak"
                keyPassword = ksPw
                storeType = "pkcs12"
            }
            // 플레이스토어에 올리는 출시용(AAB)도 같은 키로 서명한다 (구글이 말하는 "업로드 키")
            create("release") {
                storeFile = file(ks)
                storePassword = ksPw
                keyAlias = "anyak"
                keyPassword = ksPw
                storeType = "pkcs12"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (ks != null && ksPw != null && file(ks).exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
}
