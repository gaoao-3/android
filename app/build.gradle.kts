import com.android.build.api.variant.BuildConfigField

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
}

// Apply Google Services only when local Firebase config is present so OSS/CI builds work without secrets.
// Also supports auto-loading from KETTU_GOOGLE_SERVICES_JSON or ~/.config/kettu/google-services.json.
val localGoogleServicesFile = file("google-services.json")
if (!localGoogleServicesFile.isFile) {
    val externalCandidates = listOfNotNull(
        System.getenv("KETTU_GOOGLE_SERVICES_JSON")?.takeIf { it.isNotBlank() }?.let(::File),
        File(System.getProperty("user.home"), ".config/kettu/google-services.json"),
    )
    externalCandidates.firstOrNull { it.isFile }?.let { src ->
        src.copyTo(localGoogleServicesFile, overwrite = true)
    }
}
val hasGoogleServicesJson = localGoogleServicesFile.isFile
if (hasGoogleServicesJson) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "sh.kettu.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "sh.kettu.android"
        minSdk = 26
        targetSdk = 37
        versionCode = 59
        versionName = "0.0.21-fluid1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        // True only in the build types the benches and the Baseline Profile generator install.
        buildConfigField("boolean", "BENCH", "false")
        // True only when app/google-services.json was present at build time.
        buildConfigField("boolean", "FCM_CONFIGURED", hasGoogleServicesJson.toString())
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            isMinifyEnabled = false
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

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

baselineProfile {
    // The profiles are generated on a device by hand and committed, so a release build needs none.
    automaticGenerationDuringBuild = false
    mergeIntoMain = true
    dexLayoutOptimization = true
}

androidComponents {
    onVariants(selector().withBuildType("benchmarkRelease")) { variant ->
        variant.buildConfigFields?.put("BENCH", BuildConfigField("boolean", "true", null))
    }
    onVariants(selector().withBuildType("nonMinifiedRelease")) { variant ->
        variant.buildConfigFields?.put("BENCH", BuildConfigField("boolean", "true", null))
    }
}

dependencies {
    implementation(project(":kettu-kit"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.coil.compose)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    baselineProfile(project(":macrobenchmark"))

    testImplementation(libs.junit5.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit5.platform.launcher)
}

tasks.withType<Test> {
    useJUnitPlatform()
}
