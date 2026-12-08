plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.evcarui"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.evcarui"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Export the Room schema so future database migrations can be verified
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    // Lets JVM unit tests use Android resources (needed by Robolectric)
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    // Exported Room schemas, readable by database migration tests.
    // Robolectric (JVM) tests only see the app's own assets, so the schemas are
    // added to debug builds; release builds do not contain them.
    sourceSets {
        getByName("debug").assets.srcDir("$projectDir/schemas")
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation(libs.androidx.recyclerview)

    // Room (SQLite) database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // OpenStreetMap map view (no API key needed)
    implementation(libs.osmdroid.android)

    // Coroutines and lifecycle-aware scopes
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
}