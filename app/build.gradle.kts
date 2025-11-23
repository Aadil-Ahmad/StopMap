plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.stopmap"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.stopmap"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    packaging {
        resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }
}

dependencies {

    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)

    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)

    // --- NETWORK ---
    implementation(libs.retrofit)
    implementation(libs.converter.gson)

    // THIS DEPENDENCY CAUSES META-INF CONFLICT → FIXED BY PACKAGING BLOCK
    implementation(libs.logging.interceptor)

    // --- MAPS + LOCATION ---
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)

    // --- MVVM ---
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
}
