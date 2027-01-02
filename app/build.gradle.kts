import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.reader(Charsets.UTF_8).use(::load)
    }
}

fun requiredSigningProperty(name: String): String =
    keystoreProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: error("Missing '$name' in keystore.properties")

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.flowers.app"
    compileSdk = 36

    // CR-006: нова навігація типова (рішення Власника 2026-12-31); стара лише з -PnewNav=false.
    // Образ Лії (№16) входить у збірки з новою навігацією; права на нього ще треба перевірити.
    if (providers.gradleProperty("newNav").orNull != "false") {
        sourceSets.getByName("main").assets.srcDir("src/newNav/assets")
    }

    defaultConfig {
        // TASK-062: чат Лії через наш сервер. Увімкнути лише після розгортання функції й політики приватності.
        buildConfigField("boolean", "LIA_SERVER", "false")
        // CR-006: нова навігація. Типово увімкнена; -PnewNav=false повертає стару.
        buildConfigField("boolean", "NEW_NAV", (providers.gradleProperty("newNav").orNull != "false").toString())
        applicationId = "com.savoj.flowers"
        minSdk = 26
        targetSdk = 36
        versionCode = 101
        versionName = "1.0.97"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // Libraries ship ~80 languages. Keeping only ours makes Android and Lia pick the same one.
        localeFilters += listOf("en", "uk", "de", "es", "ru")
    }

    bundle {
        // The in-app language picker needs every language on the device, not only the system ones.
        language {
            enableSplit = false
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(requiredSigningProperty("storeFile"))
                storePassword = requiredSigningProperty("storePassword")
                keyAlias = requiredSigningProperty("keyAlias")
                keyPassword = requiredSigningProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions {
        jvmTarget = "21"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.play.app.update.ktx)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // Coil & Gson
    implementation(libs.coil.compose)
    implementation(libs.androidx.exifinterface)
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Firebase (TASK-019)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    // Новіша версія з BoM зібрана Kotlin 2.4, який наш компілятор не читає.
    implementation(libs.firebase.auth) { version { strictly("24.0.1") } }
    implementation(libs.firebase.functions)
    implementation(libs.firebase.firestore) // TASK-027: скарги на відповіді ШІ (лише create)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    testImplementation(libs.junit)
    // Тест міграції Room на JVM (TASK-025): реальна SQLite без пристрою; лише test scope.
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
