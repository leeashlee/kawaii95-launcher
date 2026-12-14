import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Key for the art the public build ships encrypted (PublicArt below): made once at random and
// kept in art-key.properties at the repo root (gitignored, never commit it). The app decrypts the
// icons in memory (components/ArtAssets.kt), so they can't simply be unzipped from the APK.
val artKey: String = rootProject.file("art-key.properties").let { f ->
    if (!f.exists()) {
        val k = ByteArray(16).also { SecureRandom().nextBytes(it) }
        f.writeText("# Encrypts Retro Girly's full icon set in the public APK. Never commit.\nartKey=" +
            Base64.getEncoder().encodeToString(k) + "\n")
    }
    Properties().apply { f.inputStream().use { load(it) } }.getProperty("artKey")
}

android {
    namespace = "app.kawaii95.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.kawaii95.launcher"
        minSdk = 21 // Android 5.0: older flip phones and keitai (see README › Other phones)
        targetSdk = 34
        versionCode = 10
        versionName = "0.6.1"
    }

    // Release key for the public build, read from keystore.properties at the repo root (gitignored,
    // never commit it). See docs/BUILDING.md › Signing. Without that file the public build uses the debug key.
    val keystoreProps = rootProject.file("keystore.properties")
    val releaseKey = if (keystoreProps.exists()) {
        val p = Properties().apply { keystoreProps.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = file(p.getProperty("storeFile").replaceFirst("~", System.getProperty("user.home")))
            storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias")
            keyPassword = p.getProperty("keyPassword") ?: p.getProperty("storePassword")
        }
    } else null

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signing is set per flavor below.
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
    // Two builds that differ only in the art packed in (see ASSET-LICENSES.md):
    //  - full:   everything in the repo-root assets/ folder. Personal installs only, never publish.
    //  - public: only art whose license allows shipping it in an app, plus art-public/ (CC0
    //            Lucid tiles and gingham wallpapers for Cozy Camp, made by scripts/MakePublicArt.java).
    flavorDimensions += "art"
    productFlavors {
        create("full") {
            dimension = "art"
            // Personal installs only (the APK holds paid art), so the debug key is fine and
            // `adb install -r` can switch between debug and release builds.
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "ART_KEY", "\"\"")
        }
        create("public") {
            dimension = "art"
            signingConfig = releaseKey ?: signingConfigs.getByName("debug")
            buildConfigField("String", "ART_KEY", "\"$artKey\"")
        }
    }
    sourceSets {
        getByName("full") {
            assets.srcDir(rootProject.file("assets"))
        }
        getByName("main") {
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
// The public build's art: assets/ minus what may not be shipped, plus art-public/.
abstract class PublicArt : DefaultTask() {
    @get:InputDirectory abstract val privateArt: DirectoryProperty
    @get:InputDirectory abstract val publicArt: DirectoryProperty
    @get:Input abstract val excluded: ListProperty<String>
    /** Folders shipped encrypted (AES-GCM, `name.png` -> `name.png.k95`), see artKey above. */
    @get:Input abstract val encrypted: ListProperty<String>
    @get:Input abstract val key: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty
    @get:Inject abstract val fs: FileSystemOperations
    @TaskAction fun copy() {
        fs.sync {
            from(privateArt) { exclude(excluded.get()) }
            from(publicArt)
            into(outputDir)
        }
        val k = SecretKeySpec(Base64.getDecoder().decode(key.get()), "AES")
        val random = SecureRandom()
        for (dir in encrypted.get()) {
            outputDir.get().dir(dir).asFile.listFiles { f -> f.name.endsWith(".png") }?.forEach { f ->
                val iv = ByteArray(12).also { random.nextBytes(it) }
                val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)) }
                File(f.path + ".k95").writeBytes(iv + c.doFinal(f.readBytes()))
                f.delete()
            }
        }
    }
}
val publicArt = tasks.register<PublicArt>("publicArt") {
    privateArt.set(rootProject.layout.projectDirectory.dir("assets"))
    publicArt.set(rootProject.layout.projectDirectory.dir("art-public"))
    excluded.set(listOf(
        // Cozy Bakery (MelouraStudio): personal use only. Replaced by art-public/.
        "icons/cozy/**", "icons/cozy-all/**", "wallpapers/wall-cozy.jpg", "wallpapers/cozy/**",
        "photos-sample/cozy/**", "widgets/**",
        // PIXEL ICONS set (stickers): personal use only.
        "deco/**",
    ))
    // Retro Girly: finished projects may ship its art, but not "the standalone asset library". The
    // icon picker's folder is the whole pack, so it is shipped encrypted, usable only in the app.
    encrypted.set(listOf("icons/retro-all"))
    key.set(artKey)
}
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyIconMap, CopyIconMap::outputDir)
        if (variant.flavorName == "public") {
            variant.sources.assets?.addGeneratedSourceDirectory(publicArt, PublicArt::outputDir)
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.exifinterface) // photo rotation on Android 5–8 (no ImageDecoder)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
