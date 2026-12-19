import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 릴리스 서명 정보는 GitHub Secrets(환경변수) 또는 루트의 keystore.properties에서 읽습니다.
// 없으면 디버그 키로 빌드합니다(로컬 테스트용. Play 업로드에는 업로드 키 필요).
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { stream -> keystoreProperties.load(stream) }
}

fun secret(key: String): String? =
    (System.getenv(key) ?: keystoreProperties.getProperty(key))?.takeIf { it.isNotBlank() }

val releaseKeystoreFile: java.io.File? = secret("KEYSTORE_FILE")?.let { path ->
    file(path).takeIf { it.exists() }
}
val hasReleaseKeystore: Boolean = releaseKeystoreFile != null

android {
    namespace = "com.openhandworld.koreaphrasebook"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.openhandworld.koreaphrasebook"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKeystore) {
                storeFile = releaseKeystoreFile
                storePassword = secret("KEYSTORE_PASSWORD")
                keyAlias = secret("KEY_ALIAS")
                keyPassword = secret("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // WebView 앱이라 코드 축소는 꺼 둡니다. 켜려면 proguard-rules.pro를 확인하세요.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig =
                if (hasReleaseKeystore) signingConfigs.getByName("release")
                else signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
    }

    androidResources {
        noCompress += "html"
    }

    packaging {
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Google Mobile Ads SDK (2026-12-14 기준 최신 안정판)
    implementation("com.google.android.gms:play-services-ads:25.6.0")
}
