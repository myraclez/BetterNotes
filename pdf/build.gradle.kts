import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.library)
}

// PDFium from bblanchon/pdfium-binaries (decision 0012). Pinned by release and SHA-256; downloaded into the build
// folder, never committed. To update: pick a release at least two weeks old and copy the digests from its assets.
val pdfiumRelease = "chromium/8138"
val pdfiumArchives = mapOf(
    "arm64-v8a" to ("pdfium-android-arm64.tgz" to "fc73c8020d7204e52f7a9d8153489b3cac2e9c5dc5d70d3a37a976a7398c1a86"),
    "x86_64" to ("pdfium-android-x64.tgz" to "cf71ceb527d72a64b3e8bf36e9b15b326984f56d33bb8b74350a92ab8706ba87"),
)
val pdfiumDir = layout.buildDirectory.dir("pdfium")

/** Downloads one file and fails unless its SHA-256 matches. Skipped when the file is already there and matches. */
abstract class DownloadVerified : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputFile abstract val output: RegularFileProperty

    @TaskAction
    fun download() {
        val target = output.get().asFile
        if (target.isFile && digest(target.readBytes()) == sha256.get()) return
        target.parentFile.mkdirs()
        val bytes = URI(url.get()).toURL().openStream().use { it.readBytes() }
        val actual = digest(bytes)
        if (actual != sha256.get()) throw GradleException("SHA-256 mismatch for ${url.get()}: got $actual")
        target.writeBytes(bytes)
    }

    private fun digest(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

val extractPdfium = tasks.register("extractPdfium")
pdfiumArchives.forEach { (abi, archive) ->
    val (fileName, sha) = archive
    val taskSuffix = abi.replace("-", "").replace("_", "")
    val download = tasks.register<DownloadVerified>("downloadPdfium_$taskSuffix") {
        url.set("https://github.com/bblanchon/pdfium-binaries/releases/download/$pdfiumRelease/$fileName")
        sha256.set(sha)
        output.set(layout.buildDirectory.file("pdfium-download/$fileName"))
    }
    val extract = tasks.register<Sync>("extractPdfium_$taskSuffix") {
        from(download.map { tarTree(resources.gzip(it.output.get().asFile)) })
        into(pdfiumDir.map { it.dir(abi) })
    }
    extractPdfium.configure { dependsOn(extract) }
}

android {
    namespace = "me.myraclez.betternotes.pdf"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    ndkVersion = libs.versions.ndk.get()
    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        externalNativeBuild {
            cmake {
                arguments += "-DPDFIUM_ROOT=${pdfiumDir.get().asFile.invariantSeparatorsPath}"
                arguments += "-DANDROID_STL=c++_static"
            }
        }
    }
    buildTypes {
        // arm64 only in release (decision 0012); debug adds x86_64 for the emulator.
        release { ndk { abiFilters += "arm64-v8a" } }
        debug { ndk { abiFilters += listOf("arm64-v8a", "x86_64") } }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// CMake links against the extracted library, so it must exist before CMake configures.
tasks.configureEach {
    if (name.startsWith("configureCMake") || name.startsWith("buildCMake") || name.startsWith("generateJsonModel")) {
        dependsOn(extractPdfium)
    }
}

dependencies {
    implementation(project(":core-model"))
    implementation(project(":core-storage"))
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
