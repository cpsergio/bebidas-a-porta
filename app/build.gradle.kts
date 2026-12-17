plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val urlEncomendas = (project.findProperty("URL_ENCOMENDAS") as String?)?.trim() ?: ""
val ntfyTopico = (project.findProperty("NTFY_TOPICO") as String?)?.trim() ?: ""

android {
    namespace = "pt.bebidasaporta"
    compileSdk = 36

    defaultConfig {
        applicationId = "pt.bebidasaporta"
        minSdk = 26
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
        buildConfigField("String", "URL_ENCOMENDAS", "\"$urlEncomendas\"")
        buildConfigField("String", "NTFY_TOPICO", "\"$ntfyTopico\"")
    }

    signingConfigs {
        create("release") {
            storeFile = file("release.jks")
            storePassword = "bebidas123"
            keyAlias = "bebidas"
            keyPassword = "bebidas123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    flavorDimensions += "app"
    productFlavors {
        create("cliente") {
            dimension = "app"
            applicationIdSuffix = ".cliente"
            targetSdk = 36
            resValue("string", "app_name", "Já Aí")
        }
        create("loja") {
            dimension = "app"
            applicationIdSuffix = ".loja"
            targetSdk = 34
            resValue("string", "app_name", "Já Aí · Loja")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
}
