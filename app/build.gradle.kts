import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cysarnujon.crafting"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.cysarnujon.crafting"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    // Assinatura fixa para instalar por cima nas proximas versoes.
    signingConfigs {
        create("crafting") {
            val arquivoChave = layout.buildDirectory.file("crafting-assinatura.jks").get().asFile
            if (!arquivoChave.exists()) {
                arquivoChave.parentFile.mkdirs()
                val base64 =
        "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" +
        "vyvutRlIDgOvdAICJxA="
                arquivoChave.writeBytes(Base64.getDecoder().decode(base64))
            }
            storeFile = arquivoChave
            storePassword = "craftingpro"
            keyAlias = "crafting"
            keyPassword = "craftingpro"
        }
    }
    buildTypes {
        debug { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("crafting") }
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("crafting") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
