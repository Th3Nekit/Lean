plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val abiVersionDigits = mapOf(
    "armeabi-v7a" to 1,
    "arm64-v8a" to 2,
    "x86" to 3,
    "x86_64" to 4,
)
val singleAbi = (project.findProperty("abiFilter") as String?)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.th3web.lean"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.th3web.lean"
        val proxyIps = (project.findProperty("proxyIpAddresses") as String?).orEmpty()
        require(proxyIps.all { it in "0123456789abcdefABCDEF.:, " })
        buildConfigField("String", "DEFAULT_PROXY_IP_ADDRESSES", "\"$proxyIps\"")
        minSdk = 24
        targetSdk = 35
        versionCode = 46
        (project.findProperty("privateVersionCode") as String?)?.toInt()?.let { versionCode = it }
        versionName = "1.3.1"
        (project.findProperty("privateVersionName") as String?)?.let { versionName = it }

        if (singleAbi != null) {
            ndk { abiFilters.add(singleAbi) }
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("full") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("boolean", "SHOWS_PROMO", "true")
            buildConfigField("boolean", "UPDATE_CHECK_DEFAULT", "true")
        }
        create("foss") {
            dimension = "distribution"
            buildConfigField("boolean", "SHOWS_PROMO", "false")
            buildConfigField("boolean", "UPDATE_CHECK_DEFAULT", "false")
        }
    }

    sourceSets {
        getByName("full") {
            jniLibs.srcDir("src/full/jniLibs")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    splits {
        abi {
            isEnable = singleAbi == null && !project.hasProperty("singleApk")
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        getByName("debug") {
            val sharedDebugKey = file("debug.keystore")
            if (sharedDebugKey.exists()) {
                storeFile = sharedDebugKey
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            val ksFile = System.getenv("ANDROID_KEYSTORE_FILE")
            if (ksFile != null && file(ksFile).exists()) {
                storeFile = file(ksFile)
                storeType = "PKCS12"
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: "lean"
                keyPassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isDebuggable = false
            signingConfig = signingConfigs.findByName("release")?.takeIf { it.storeFile != null }
                ?: signingConfigs.findByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.testLogging {
                    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                    events("failed")
                    showStackTraces = true
                }
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/versions/**"
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

androidComponents {
    onVariants { variant ->
        val digit = singleAbi?.let { abiVersionDigits.getValue(it) } ?: return@onVariants
        variant.outputs.forEach { output ->
            val privateCode = (project.findProperty("privateVersionCode") as String?)?.toInt()
            if (privateCode != null) output.versionCode.set(privateCode * 10 + digit)
            else output.versionCode.set(46 * 10 + digit)
        }
    }
}

dependencies {
    implementation(files("libs/libcore.aar"))
    implementation(project(":amneziawg-core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.haze)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockwebserver)
}
