plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.dualcity.btcwidget"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dualcity.btcwidget"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx-android:2.8.7")

    implementation("androidx.compose.ui:ui-android:1.7.5")
    implementation("androidx.compose.ui:ui-graphics-android:1.7.5")
    implementation("androidx.compose.ui:ui-tooling-preview-android:1.7.5")
    implementation("androidx.compose.foundation:foundation-android:1.7.5")
    implementation("androidx.compose.material3:material3-android:1.3.1")
    implementation("androidx.compose.material:material-icons-core-android:1.7.5")

    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    testImplementation("junit:junit:4.13.2")
}

configurations.all {
    resolutionStrategy.dependencySubstitution {
        substitute(module("androidx.compose.material:material-icons-core"))
            .using(module("androidx.compose.material:material-icons-core-android:1.7.5"))
        substitute(module("androidx.compose.material:material-ripple"))
            .using(module("androidx.compose.material:material-ripple-android:1.7.5"))
        substitute(module("androidx.compose.animation:animation"))
            .using(module("androidx.compose.animation:animation-android:1.7.5"))
        substitute(module("androidx.compose.animation:animation-core"))
            .using(module("androidx.compose.animation:animation-core-android:1.7.5"))
        substitute(module("androidx.compose.foundation:foundation"))
            .using(module("androidx.compose.foundation:foundation-android:1.7.5"))
        substitute(module("androidx.compose.foundation:foundation-layout"))
            .using(module("androidx.compose.foundation:foundation-layout-android:1.7.5"))
        substitute(module("androidx.compose.runtime:runtime"))
            .using(module("androidx.compose.runtime:runtime-android:1.7.5"))
        substitute(module("androidx.compose.runtime:runtime-saveable"))
            .using(module("androidx.compose.runtime:runtime-saveable-android:1.7.5"))
        substitute(module("androidx.compose.ui:ui"))
            .using(module("androidx.compose.ui:ui-android:1.7.5"))
        substitute(module("androidx.compose.ui:ui-graphics"))
            .using(module("androidx.compose.ui:ui-graphics-android:1.7.5"))
        substitute(module("androidx.compose.ui:ui-text"))
            .using(module("androidx.compose.ui:ui-text-android:1.7.5"))
        substitute(module("androidx.compose.ui:ui-unit"))
            .using(module("androidx.compose.ui:ui-unit-android:1.7.5"))
        substitute(module("androidx.compose.ui:ui-util"))
            .using(module("androidx.compose.ui:ui-util-android:1.7.5"))
        substitute(module("androidx.compose.ui:ui-geometry"))
            .using(module("androidx.compose.ui:ui-geometry-android:1.7.5"))
        substitute(module("androidx.collection:collection-jvm"))
            .using(module("androidx.collection:collection-jvm:1.4.4"))
    }
}

// Workaround for Kotlin 2.0.21 K2 bug where -Xfriend-paths splits paths containing commas
if (project.projectDir.absolutePath.contains(',')) {
    afterEvaluate {
        tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
            if (name.contains("Test")) {
                friendPaths.setFrom(emptyList<Any>())
            }
        }
    }
}
