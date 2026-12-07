plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.kawaii95.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.kawaii95.launcher"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "0.0.1-m0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Personal installs only (the APK holds paid art, see ASSET-LICENSES.md), so the
            // debug key is fine and `adb install -r` can switch between debug and release builds.
            signingConfig = signingConfigs.getByName("debug")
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
    // Art lives in the repo-root assets/ folder (paid packs, never pushed; see ASSET-LICENSES.md).
    // It is packed into the APK for personal installs only: don't publish this APK.
    sourceSets {
        getByName("main") {
            assets.srcDir(rootProject.file("assets"))
            // App icon: built from a purchased pack by scripts/MakeAppIcon.java into assets/app-icon
            // (gitignored). A clean checkout without it uses the plain pixel-heart icon instead.
            val privateIcon = rootProject.file("assets/app-icon/res")
            res.srcDir(if (privateIcon.exists()) privateIcon else file("src/main/res-icon-public"))
        }
    }
    // No dependency-info block in the APK (it is only useful to Google Play).
    androidResources {
        // Keep the icon sources (already compiled as resources) out of the APK's assets.
        ignoreAssetsPattern = "!app-icon:!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~"
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// design/icon-map.json is the one place the icon map is edited; copy it into the APK's assets.
abstract class CopyIconMap : DefaultTask() {
    @get:InputFile abstract val source: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty
    @TaskAction fun copy() {
        source.get().asFile.copyTo(outputDir.get().file("icon-map.json").asFile, overwrite = true)
    }
}
val copyIconMap = tasks.register<CopyIconMap>("copyIconMap") {
    source.set(rootProject.layout.projectDirectory.file("design/icon-map.json"))
}
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyIconMap, CopyIconMap::outputDir)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
