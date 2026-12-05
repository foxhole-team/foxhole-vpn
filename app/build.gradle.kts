import com.android.build.api.artifact.SingleArtifact
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.Sync
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.io.File
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}

abstract class PreparePageAlignedNativeTask : Exec() {
    @get:OutputDirectory
    abstract val nativeDirectory: DirectoryProperty
}

abstract class PrepareVpnBaseAssetsTask : Sync() {
    @get:OutputDirectory
    abstract val assetDirectory: DirectoryProperty
}

// Large launcher images stay APK resources; RemoteViews sends their IDs to the host.
@CacheableTask
abstract class GenerateNightWidgetResources : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val artwork: ConfigurableFileCollection
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val animation: RegularFileProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun generate() {
        val res = output.get().asFile
        val drawables = res.resolve("drawable-nodpi").apply { mkdirs() }
        for (file in artwork.files.sortedBy { it.name }) {
            val original = requireNotNull(ImageIO.read(file))
            val gray = BufferedImage(original.width, original.height, BufferedImage.TYPE_INT_ARGB)
            val row = IntArray(original.width)
            for (y in 0 until original.height) {
                original.getRGB(0, y, row.size, 1, row, 0, row.size)
                for (i in row.indices) {
                    val argb = row[i]
                    val luminance = (54 * (argb ushr 16 and 255) + 183 * (argb ushr 8 and 255) + 19 * (argb and 255) + 128) ushr 8
                    row[i] = (argb and -0x1000000) or (luminance * 0x010101)
                }
                gray.setRGB(0, y, row.size, 1, row, 0, row.size)
            }
            check(ImageIO.write(gray, "png", drawables.resolve("widget_night_${file.name}")))
        }
        val layouts = res.resolve("layout").apply { mkdirs() }
        layouts.resolve("widget_fox_connected_night.xml").writeText(animation.get().asFile.readText()
            .replace("@drawable/fhg_status_frame_", "@drawable/widget_night_fhg_status_frame_"))
    }
}

val releaseSigningFile = providers.gradleProperty("foxhole.releaseSigningProperties").orNull?.let(rootProject::file)
val releaseSigning = releaseSigningFile?.let { file ->
    require(file.isFile) { "Release signing properties file is missing" }
    Properties().apply { file.inputStream().use(::load) }
}
val releaseKeystore = releaseSigning?.let { properties ->
    val configured = File(requireNotNull(properties.getProperty("storeFile")))
    val parent = requireNotNull(releaseSigningFile).parentFile
    val candidates = if (configured.isAbsolute) listOf(configured, parent.resolve(configured.name))
        else listOf(parent.resolve(configured.path), rootProject.file(configured.path))
    requireNotNull(candidates.firstOrNull { it.isFile }) { "Release signing keystore is missing" }
}
val selectedAbis = providers.gradleProperty("foxhole.abis").orElse("arm64-v8a,armeabi-v7a,x86,x86_64").get()
    .split(' ', ',').filter(String::isNotBlank).distinct()
require(selectedAbis.isNotEmpty() && selectedAbis.all { it in setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64") })
val appUpdateChannel = providers.gradleProperty("foxhole.updateChannel").orElse("github").get()
require(appUpdateChannel in setOf("github", "fdroid"))
val sourceNativeManifest = providers.gradleProperty("foxhole.sourceNativeManifest").orNull?.let(rootProject::file)
require(sourceNativeManifest == null || appUpdateChannel == "fdroid") {
    "Explicit source-built native provenance is reserved for the F-Droid channel"
}
require(selectedAbis.toSet() != setOf("arm64-v8a", "armeabi-v7a", "x86_64") || appUpdateChannel == "fdroid") {
    "The android3 ABI profile is reserved for the F-Droid channel"
}
val apkDeliveryAbis = providers.gradleProperty("foxhole.deliveryAbis").orNull
    ?.split(' ', ',')?.map(String::trim)?.filter(String::isNotEmpty) ?: selectedAbis
require(apkDeliveryAbis.isNotEmpty() && apkDeliveryAbis.distinct().size == apkDeliveryAbis.size &&
    apkDeliveryAbis.all { it in selectedAbis }) {
    "foxhole.deliveryAbis must be a nonempty unique subset of foxhole.abis"
}

val instrumentationBuild = providers.gradleProperty("foxhole.androidTestBuildType").orElse("debug").get()
require(instrumentationBuild in setOf("debug", "routerLab", "routerReview"))

android {
    namespace = "com.foxhole.vpn"
    packaging { jniLibs.pickFirsts += "**/libandroidx.graphics.path.so" }
    compileSdk = 37
    sourceSets.getByName("main").assets.setSrcDirs(emptyList<String>())
    testBuildType = instrumentationBuild
    if (instrumentationBuild == "routerReview") {
        lint.lintConfig = file("src/routerReview/lint.xml")
    }

    defaultConfig {
        applicationId = "com.foxhole.vpn"
        minSdk = 24
        targetSdk = 37
        versionCode = 51
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        if (!providers.gradleProperty("foxhole.splitApks").map(String::toBoolean).orElse(false).get()) {
            ndk { abiFilters += apkDeliveryAbis }
        }
        buildConfigField("String", "APP_UPDATE_CHANNEL", "\"$appUpdateChannel\"")
        buildConfigField("String", "UPDATE_MANIFEST_ASSET", "\"${if (selectedAbis == listOf("armeabi-v7a")) "update-manifest-armeabi-v7a.json" else "update-manifest.json"}\"")
    }

    if (providers.gradleProperty("foxhole.splitApks").map(String::toBoolean).orElse(false).get()) {
        splits {
            abi {
                isEnable = true
                reset()
                include(*apkDeliveryAbis.toTypedArray())
                isUniversalApk = apkDeliveryAbis.toSet() == selectedAbis.toSet()
            }
        }
    }

    bundle {
        language { enableSplit = false }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = requireNotNull(releaseSigning.getProperty("storePassword"))
                keyAlias = requireNotNull(releaseSigning.getProperty("keyAlias"))
                keyPassword = requireNotNull(releaseSigning.getProperty("keyPassword"))
                storeType = releaseSigning.getProperty("storeType", "PKCS12")
            }
        }
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        create("routerLab") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".routerlab"
            matchingFallbacks += "debug"
        }
        create("routerReview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".routerreview"
            versionNameSuffix = "-RouterReview"
            matchingFallbacks += "debug"
        }
        release {
            if (releaseSigning != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    if (instrumentationBuild == "routerLab") {
        sourceSets.getByName("androidTest").java.srcDir("src/routerLabAndroidTest/kotlin")
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    constraints {
        implementation("androidx.room:room-runtime:2.8.4") {
            because("Align WorkManager's database with the verified Guard runtime")
        }
    }
    implementation(project(":vpn-profile"))
    implementation(project(":vpn-engine"))
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    implementation("com.github.mwiede:jsch:2.28.8")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:core-ktx:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.06.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

val pageAlignedNdk = providers.environmentVariable("ANDROID_NDK_HOME")
    .orElse(providers.environmentVariable("ANDROID_NDK_ROOT"))
    .orElse(
        providers.environmentVariable("ANDROID_SDK_ROOT")
            .orElse(providers.environmentVariable("ANDROID_HOME"))
            .map { "$it/ndk/29.0.14206865" },
    )
val pageAlignedNdkTools = pageAlignedNdk.map { ndk ->
    val hostTags = when {
        System.getProperty("os.name").lowercase().contains("linux") -> listOf("linux-x86_64")
        System.getProperty("os.name").lowercase().contains("mac") -> listOf("darwin-arm64", "darwin-x86_64")
        else -> emptyList()
    }
    val host = hostTags.firstOrNull {
        rootProject.file("$ndk/toolchains/llvm/prebuilt/$it/bin/llvm-strip").isFile
    } ?: throw GradleException("Pinned NDK host tools are missing")
    listOf("clang", "clang++", "ld.lld", "llvm-strip", "llvm-ar", "llvm-ranlib", "llvm-nm", "llvm-readelf")
        .map { rootProject.file("$ndk/toolchains/llvm/prebuilt/$host/bin/$it") }
}

val preparePageAlignedNative = tasks.register<PreparePageAlignedNativeTask>("preparePageAlignedNative") {
    nativeDirectory.set(layout.buildDirectory.dir("generated/pageAlignedNative"))
    inputs.file(rootProject.file("config/native/page-aligned-native.json"))
    inputs.files(
        listOf(
            "build-page-aligned-native.sh", "prepare-page-aligned-native-inputs.py",
            "build-graphics-page-aligned.py", "page_aligned_native_common.py",
            "verify-native-pages.py", "verify-native-host-paths.sh",
        ).map { rootProject.file("scripts/$it") },
    )
    inputs.file(pageAlignedNdk.map { rootProject.file("$it/source.properties") })
    inputs.files(pageAlignedNdkTools)
    doFirst {
        environment("FOXHOLE_NATIVE_OFFLINE", providers.gradleProperty("foxhole.nativeOffline").orElse("false").get().let {
            if (it.toBoolean()) "1" else "0"
        })
        commandLine(
            "bash", rootProject.file("scripts/build-page-aligned-native.sh").absolutePath,
            nativeDirectory.get().asFile.absolutePath,
            layout.buildDirectory.dir("pageAlignedNativeWork").get().asFile.absolutePath,
            pageAlignedNdk.get(),
        )
    }
}

val prepareVpnBaseAssets = tasks.register<PrepareVpnBaseAssetsTask>("prepareVpnBaseAssets") {
    assetDirectory.set(layout.buildDirectory.dir("generated/baseAssets"))
    from("src/main/assets") { exclude("licenses/**") }
    into(assetDirectory)
}

val prepareDerivedNativeLicenseAssets = tasks.register<PreparePageAlignedNativeTask>("prepareDerivedNativeLicenseAssets") {
    dependsOn(preparePageAlignedNative)
    nativeDirectory.set(layout.buildDirectory.dir("generated/derivedLicenseAssets"))
    inputs.dir(rootProject.file("app/src/main/assets/licenses"))
    inputs.dir(rootProject.file("third_party/desugaring-nio"))
    inputs.files(configurations.getByName("coreLibraryDesugaring"))
    inputs.dir(preparePageAlignedNative.flatMap { it.nativeDirectory })
    inputs.property("androidAbis", selectedAbis)
    inputs.property("licenseNativeMode", if (sourceNativeManifest == null) "retained-normal" else "fdroid-source")
    sourceNativeManifest?.let { inputs.file(it) }
    inputs.files(
        rootProject.file("scripts/prepare-derived-native-license-assets.py"),
        rootProject.file("scripts/current-vpn-license-delivery.py"),
        rootProject.file("config/current-vpn-license-bindings.json"),
        rootProject.file("scripts/normal-core-native.py"),
        rootProject.file("scripts/core-source-binding.py"),
        rootProject.file("scripts/sqlite-fork-origin.py"),
        rootProject.file("scripts/fdroid-source-build.py"),
        rootProject.file("scripts/copy-derived-native-licenses.py"),
        rootProject.file("scripts/copy-desugaring-notices.py"),
        rootProject.file("config/desugaring-notices.json"),
        rootProject.file("scripts/verify-page-aligned-native.py"),
        rootProject.file("scripts/rustls-fork-origin.py"),
        rootProject.file("config/foxcore-android-delivery.json"),
        rootProject.file("config/foxcore-source-manifest.json"),
        rootProject.file("config/foxcore-revision.txt"),
    )
    doFirst {
        val desugaringInputs = configurations.getByName("coreLibraryDesugaring")
            .resolvedConfiguration.resolvedArtifacts.sortedBy { it.moduleVersion.id.toString() }
            .joinToString(",") { artifact ->
                val hash = MessageDigest.getInstance("SHA-256")
                    .digest(artifact.file.readBytes()).joinToString("") { "%02x".format(it) }
                "${artifact.moduleVersion.id}=$hash"
            }
        val coreDeliveryProfile = when (selectedAbis.toSet()) {
            setOf("arm64-v8a") -> "android-arm64"
            setOf("arm64-v8a", "x86_64") -> "android64"
            setOf("armeabi-v7a") -> "android-armv7"
            setOf("arm64-v8a", "armeabi-v7a", "x86_64") -> "android3"
            setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64") -> "android4"
            else -> error("Core legal delivery requires exactly android64, android-armv7, android3 or android4 ABIs")
        }
        commandLine(
            listOf(
                "python3", rootProject.file("scripts/prepare-derived-native-license-assets.py").absolutePath,
                "--repo", rootProject.projectDir.absolutePath,
                "--native", preparePageAlignedNative.get().nativeDirectory.get().asFile.absolutePath,
                "--output", nativeDirectory.get().dir("licenses").asFile.absolutePath,
                "--desugaring-inputs", desugaringInputs,
                "--abis",
            ) + selectedAbis + listOf("--android-delivery-profile", coreDeliveryProfile) +
                (sourceNativeManifest?.let { manifest ->
                    val core = providers.gradleProperty("foxhole.foxCoreSourceRoot")
                        .orElse(providers.environmentVariable("FOXCORE_SOURCE_ROOT")).orNull
                        ?: error("Source legal verification requires the pinned Core source root")
                    listOf("--source-native-manifest", manifest.absolutePath, "--core-root", rootProject.file(core).absolutePath)
                } ?: emptyList<String>()),
        )
    }
}

androidComponents {
    onVariants { variant ->
        val review = variant.name == "routerReview"
        val nativeDirectory = if (review) layout.buildDirectory.dir("generated/pageAlignedNative")
            else preparePageAlignedNative.flatMap { it.nativeDirectory }
        if (review) {
            variant.sources.jniLibs?.addStaticSourceDirectory(nativeDirectory.get().asFile.absolutePath)
        } else {
            variant.sources.jniLibs?.addGeneratedSourceDirectory(preparePageAlignedNative) { it.nativeDirectory }
        }
        variant.sources.assets?.addGeneratedSourceDirectory(prepareVpnBaseAssets) { it.assetDirectory }
        if (variant.name == "routerReview") {
            val reviewAssets = providers.gradleProperty("foxhole.routerReviewAssets")
                .orElse(layout.buildDirectory.dir("generated/routerReviewAssets").map { it.asFile.absolutePath })
            variant.sources.assets?.addStaticSourceDirectory(reviewAssets.get())
        } else {
            variant.sources.assets?.addGeneratedSourceDirectory(prepareDerivedNativeLicenseAssets) { it.nativeDirectory }
        }
        val variantName = variant.name.replaceFirstChar(Char::uppercaseChar)
        val nightWidgetRes = tasks.register<GenerateNightWidgetResources>("generate${variantName}NightWidgetResources") {
            val originals = layout.projectDirectory.dir("src/main/res/drawable-nodpi")
            artwork.from(originals.file("ic_launcher_openwrt.png"), (1..6).map { originals.file("fhg_status_frame_$it.png") })
            animation.set(layout.projectDirectory.file("src/main/res/layout/widget_fox_connected.xml"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(nightWidgetRes) { it.output }
        val verifyMerged = tasks.register<Exec>("verify${variantName}PageAlignedNative") {
            if (!review) dependsOn(preparePageAlignedNative)
            val merged = variant.artifacts.get(SingleArtifact.MERGED_NATIVE_LIBS)
            inputs.dir(merged)
            inputs.dir(nativeDirectory)
            doFirst {
                commandLine(
                    listOf(
                        "python3", rootProject.file("scripts/verify-page-aligned-native.py").absolutePath,
                        "--repo", rootProject.projectDir.absolutePath,
                        "--native", nativeDirectory.get().asFile.absolutePath,
                        "--merged", merged.get().asFile.absolutePath,
                        "--abis",
                    ) + selectedAbis + listOf("--delivery-abis") + apkDeliveryAbis,
                )
            }
        }
        val verifyApk = tasks.register<Exec>("verify${variantName}PageAlignedNativeApk") {
            if (!review) dependsOn(preparePageAlignedNative)
            val apks = variant.artifacts.get(SingleArtifact.APK)
            val merged = variant.artifacts.get(SingleArtifact.MERGED_NATIVE_LIBS)
            inputs.dir(apks)
            inputs.dir(merged)
            inputs.dir(nativeDirectory)
            doFirst {
                commandLine(
                    listOf(
                        "python3", rootProject.file("scripts/verify-page-aligned-native.py").absolutePath,
                        "--repo", rootProject.projectDir.absolutePath,
                        "--native", nativeDirectory.get().asFile.absolutePath,
                        "--apk-directory", apks.get().asFile.absolutePath,
                        "--merged", merged.get().asFile.absolutePath,
                        "--abis",
                    ) + selectedAbis + listOf("--delivery-abis") + apkDeliveryAbis,
                )
            }
        }
        tasks.matching { it.name == "assemble$variantName" }.configureEach {
            dependsOn(verifyMerged, verifyApk)
        }
        tasks.matching { it.name == "bundle$variantName" }.configureEach {
            dependsOn(verifyMerged)
        }
        if (appUpdateChannel == "github" && variant.name != "routerReview") {
            variant.sources.manifests.addStaticManifestFile("src/githubUpdater/AndroidManifest.xml")
        }
    }
}

val verifyNativePayload = tasks.register<Exec>("verifyNativePayload") {
    val root = providers.environmentVariable("FOXCORE_VPN_JNI_ROOT")
        .orElse(rootProject.layout.projectDirectory.dir("native-libs").asFile.absolutePath)
    val arguments = mutableListOf("python3", rootProject.file("scripts/verify-native-payload.py").absolutePath, root.get())
    arguments.addAll(selectedAbis)
    sourceNativeManifest?.let { manifest ->
        val core = providers.gradleProperty("foxhole.foxCoreSourceRoot")
            .orElse(providers.environmentVariable("FOXCORE_SOURCE_ROOT")).orNull
            ?: error("Source native verification requires the pinned Core source root")
        arguments.addAll(listOf("--source-native-manifest", manifest.absolutePath, "--core-root", rootProject.file(core).absolutePath))
    }
    commandLine(arguments)
}

tasks.matching { it.name in setOf("assembleDebug", "assembleRelease", "bundleRelease", "assembleRouterLab", "assembleRouterReview") }.configureEach {
    dependsOn(verifyNativePayload)
}
