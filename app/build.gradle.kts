plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.tech.peba"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.tech.peba"
        // Android 10+: salvar em Downloads pelo MediaStore sem pedir permissão de armazenamento
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // Otimização (R8) desligada: com packageScope ela quebrava o app ao abrir
            // (IllegalAccessError em kotlin.text ao criar o banco Room). O tamanho do APK vem
            // quase todo do Python/FFmpeg embutidos, então o ganho do R8 aqui seria pequeno.
            optimization {
                enable = false
            }
            // Assinado com a chave de debug para poder instalar direto (APK de teste/distribuição manual).
            // Para publicar numa loja, crie uma chave própria (Build › Generate Signed App Bundle/APK)
            // e NÃO a coloque no repositório.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // Um APK por arquitetura de processador: o Python e o FFmpeg embutidos são grandes,
    // e um APK com todas as arquiteturas passa de 200 MB.
    // arm64-v8a = celulares atuais; armeabi-v7a = celulares antigos de 32 bits; x86_64 = emulador.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
    }
    packaging {
        jniLibs {
            // Obrigatório para o youtubedl-android: o Python/ffmpeg são extraídos das libs nativas
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.android)

    // Carregar a miniatura do vídeo
    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)

    // Tela de configurações
    implementation(libs.androidx.preference.ktx)

    // Histórico de downloads (banco de dados local)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Motor de download (youtube-dl / yt-dlp) e ffmpeg para juntar áudio + vídeo
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}