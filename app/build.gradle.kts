import com.android.build.api.artifact.SingleArtifact
import java.time.LocalDate
import java.util.Properties
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction
import org.w3c.dom.Element

// Local settings, untracked: -P properties win, then local.properties. Empty is fine and means offline only.
val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
val gatewayUrl: String = providers.gradleProperty("gatewayUrl").orNull ?: local.getProperty("gatewayUrl", "")
// The client name sent to the assistant service; local.properties may set the one a service requires.
val assistUserAgent: String = local.getProperty("assistUserAgent", "SignSetu")
// Screenshots and screen recording for debug builds only: the release build type forces it true below.
val secureScreen: Boolean = (providers.gradleProperty("secureScreen").orNull ?: local.getProperty("secureScreen", "false")).toBoolean()
// Debug builds only, for driving the app over adb: no app pinning and no officer fingerprint. Release ignores it.
val testUnlocked: Boolean = (providers.gradleProperty("testUnlocked").orNull ?: local.getProperty("testUnlocked", "false")).toBoolean()

// Read on every build, so a configuration cached on an earlier day does not carry that day's build date.
abstract class EpochDay : ValueSource<Long, ValueSourceParameters.None> {
    override fun obtain(): Long = LocalDate.now().toEpochDay()
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    // Code namespace differs from the application ID because `in` is a Kotlin keyword.
    namespace = "app.signsetu"
    compileSdk = 37
    // Compose 1.13 refuses aar metadata below API 37.1; android-37.2 is the installed platform.
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "in.signsetu"
        minSdk = 29
        targetSdk = 37
        versionCode = 24
        versionName = "0.8.52"
        buildConfigField("long", "BUILD_EPOCH_DAY", "${providers.of(EpochDay::class.java) {}.get()}L")
        buildConfigField("boolean", "SECURE_SCREEN", "$secureScreen")
        buildConfigField("boolean", "TEST_UNLOCKED", "false")
        // The department's gateway: -PgatewayUrl=https://... or gatewayUrl in local.properties.
        buildConfigField("String", "GATEWAY_URL", "\"$gatewayUrl\"")
        buildConfigField("String", "ASSIST_URL", "\"https://api.groq.com/openai/v1/chat/completions\"")
        buildConfigField("String", "ASSIST_MODEL", "\"openai/gpt-oss-20b\"")
        buildConfigField("String", "ASSIST_UA", "\"$assistUserAgent\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The on-device assistant runs only on 64-bit phones; the x86_64 build serves the emulator.
        externalNativeBuild { cmake { abiFilters += listOf("arm64-v8a", "x86_64"); arguments += "-DCMAKE_BUILD_TYPE=Release" } }
    }

    ndkVersion = "30.0.16248370"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }

    // The officer picks the app language in Settings, so every language must ship in every install.
    bundle { language { enableSplit = false } }

    buildTypes {
        debug {
            buildConfigField("boolean", "TEST_UNLOCKED", "$testUnlocked")
            // JaCoCo per-package floors (verifyCoverage below) need the unit tests measured.
            enableUnitTestCoverage = true
            // The assistant and every supported phone are 64-bit; the libraries' 32-bit copies only slow installs.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            // A shipped release always blocks screenshots and screen recording; the property only affects debug.
            buildConfigField("boolean", "SECURE_SCREEN", "true")
            // Universal 64-bit build by default (ARM phones, x86_64 emulators and tablets); -Pabi=arm64-v8a for phones only.
            ndk { abiFilters += (providers.gradleProperty("abi").orNull?.split(",") ?: listOf("arm64-v8a", "x86_64")) }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // the second screen links over bonded Bluetooth by default; "nearby" swaps in Google Nearby Connections for
    // departments whose phones have Play services. Only "standard" is the reference build that keeps every rule.
    flavorDimensions += "transport"
    productFlavors {
        create("standard") {
            dimension = "transport"
            isDefault = true
        }
        create("nearby") {
            dimension = "transport"
            applicationIdSuffix = ".nearby"
            versionNameSuffix = "-nearby"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Security checks fail the release lint gate, and any error at all stops a build: the tolerated set of warnings lives in
    // tools/ci/lint-known.json, where it may only shrink (tools/ci/check_lint.py).
    lint {
        abortOnError = true
        error += listOf("HardcodedDebugMode", "SetJavaScriptEnabled", "ExportedService", "AllowBackup")
    }

    // Android calls made in plain JVM tests return defaults instead of throwing (timing marks, log lines).
    testOptions {
        unitTests.isReturnDefaultValues = true
        // SignCaptureTest compares the app's segmentation numbers with the Python evaluator's.
        unitTests.all { it.inputs.file("../tools/ml/eval_video.py") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Native libraries and models ship uncompressed, so they load straight from the APK at full precision.
    packaging {
        jniLibs { useLegacyPackaging = false }
        // The iroh JVM jar also carries desktop builds of its native library; Android loads the AAR's.
        resources { excludes += listOf("darwin-*/**", "win32-*/**", "linux-*/**") }
    }

    androidResources {
        // The detection pipeline is never compressed, so every file it reads can be memory-mapped like the models.
        noCompress += listOf(
            "webp", "ogg", "mp4", "task", "bin", "vrm",
            "_reader.json", "_spell.json", "_ctc.json", "sign_words.json", "asl_words.json", "sign_confusion.json", "intents.json", "names.txt",
        )
    }
}

// INTERNET is allowed only for the department gateway (OnlineAssistant). the build fails if any library brings a forbidden permission into the merged manifest.
// The nearby flavor needs scanning and, below Android 13, location for Nearby Connections; it keeps the rest.
androidComponents {
    onVariants { variant ->
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val standard = variant.flavorName != "nearby"
        val check = tasks.register("check${name}Permissions") {
            inputs.file(manifest)
            doLast {
                // RECORD_AUDIO is allowed for push-to-talk to the station brain only (VoiceSheet); audio never leaves memory or the LAN.
                val always = listOf(
                    "android.permission.ACCESS_BACKGROUND_LOCATION",
                )
                val discovery = listOf(
                    "android.permission.ACCESS_FINE_LOCATION",
                    "android.permission.ACCESS_COARSE_LOCATION",
                    "android.permission.BLUETOOTH_ADMIN",
                    "android.permission.BLUETOOTH_ADVERTISE",
                    "android.permission.NEARBY_WIFI_DEVICES",
                )
                val forbidden = if (standard) always + discovery else always
                val text = manifest.get().asFile.readText()
                val found = forbidden.filter { text.contains("\"$it\"") }
                if (found.isNotEmpty()) throw GradleException("Forbidden permissions in the merged manifest: $found")
                // Standard may scan only to find a phone to bond with, never to derive location.
                val scan = Regex("<uses-permission[^>]*android.permission.BLUETOOTH_SCAN[^>]*>").find(text)?.value
                if (standard && scan != null && "neverForLocation" !in scan) throw GradleException("BLUETOOTH_SCAN without neverForLocation in $name")
            }
        }
        // Every task that packages the merged manifest, so neither an APK nor an AAB nor an install can skip the check.
        val packaging = setOf("assemble$name", "bundle$name", "install$name", "package$name", "package${name}Bundle")
        tasks.matching { it.name in packaging }.configureEach { dependsOn(check) }
    }
}

// every resolved version is pinned in gradle.lockfile; update with --write-locks.
dependencyLocking {
    lockAllConfigurations()
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite.ktx)

    implementation(libs.datastore.preferences)
    implementation(libs.media3.exoplayer)
    implementation(libs.pdfbox.android)
    implementation(libs.zxing.core)
    implementation(libs.rive.android)
    // iroh for the station brain off the LAN: Kotlin API and libiroh_ffi.so; JNA's Android build, 16 KB-aligned from 5.19.
    implementation(libs.iroh.android)
    implementation(libs.jna) { artifact { type = "aar" } }
    constraints {
        // PdfBox-Android brings BouncyCastle 1.72, which has known critical vulnerabilities (OSV scan); 1.86 fixes them.
        implementation(libs.bouncycastle.prov)
        implementation(libs.bouncycastle.pkix)
        implementation(libs.bouncycastle.util)
        // CameraX brings Guava 33.3.1, whose deserialization can allocate without bound (GHSA-xxph-c9ww-hj94).
        implementation(libs.guava)
    }
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.compose)
    // The format 3 sign reader; MediaPipe bundles its own runtime privately.
    implementation(libs.litert)
    implementation(libs.mediapipe.tasks.vision) {
        // This backend uploads MediaPipe usage statistics and brings INTERNET; a stub destination replaces it.
        exclude(group = "com.google.android.datatransport", module = "transport-backend-cct")
        // Only ImageEmbedder uses this 20 MB on-device LLM runtime; the holistic landmarker never loads it.
        exclude(group = "com.google.ai.edge.litertlm", module = "litertlm-android")
    }
    // MediaPipe 1.1.1 is built on the lite runtime; its own 4.26.1 pin has CVE-2024-7254.
    implementation(libs.protobuf.javalite)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    // Play services only in the nearby flavor; the standard build has none.
    "nearbyImplementation"(libs.play.services.nearby)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.compose.ui.test.junit4.accessibility)
}

// The per-package lines each package must keep covered, from tools/ci/coverage-floors.txt.
// A floor is a floor: missing one fails the build and names every package that did.
abstract class VerifyCoverage : DefaultTask() {
    @get:InputFile
    abstract val floors: RegularFileProperty

    @get:InputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val floorFile = floors.get().asFile
        val floorsByPackage = linkedMapOf<String, Double>()
        floorFile.readLines().forEachIndexed { index, raw ->
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) return@forEachIndexed
            val separator = line.indexOf('=')
            if (separator <= 0) throw GradleException("${floorFile.name}:${index + 1}: expected package=percent, got \"$line\"")
            val name = line.substring(0, separator).trim()
            val percent = line.substring(separator + 1).trim().toDoubleOrNull()
                ?: throw GradleException("${floorFile.name}:${index + 1}: $name has no percentage")
            if (percent < 0.0 || percent > 100.0) throw GradleException("${floorFile.name}:${index + 1}: $name floor $percent is outside 0..100")
            if (floorsByPackage.put(name, percent) != null) throw GradleException("${floorFile.name}:${index + 1}: $name appears twice")
        }
        if (floorsByPackage.isEmpty()) throw GradleException("${floorFile.name}: no floors")

        val reportFile = report.get().asFile
        if (!reportFile.isFile) throw GradleException("no coverage report at $reportFile; run :app:createStandardDebugUnitTestCoverageReport")
        // report.xml names report.dtd on jacoco.org; never fetch it, and never fail because it is absent.
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.isValidating = false
        val document = factory.newDocumentBuilder().parse(reportFile)
        val measured = linkedMapOf<String, Double>()
        val packages = document.getElementsByTagName("package")
        for (i in 0 until packages.length) {
            val element = packages.item(i) as Element
            var missed = 0L
            var covered = 0L
            val children = element.childNodes
            for (j in 0 until children.length) {
                val counter = children.item(j)
                if (counter !is Element || counter.tagName != "counter" || counter.getAttribute("type") != "LINE") continue
                missed += counter.getAttribute("missed").toLong()
                covered += counter.getAttribute("covered").toLong()
            }
            val total = missed + covered
            if (total > 0) measured[element.getAttribute("name").replace('/', '.')] = 100.0 * covered / total
        }

        val below = mutableListOf<String>()
        floorsByPackage.forEach { (name, floor) ->
            val value = measured[name]
            if (value == null) {
                below += "$name is not in the report"
            } else {
                logger.lifecycle("coverage ${String.format(Locale.ROOT, "%.2f", value)}% $name (floor ${String.format(Locale.ROOT, "%.2f", floor)}%)")
                if (value + 1e-9 < floor) below += "$name ${String.format(Locale.ROOT, "%.2f", value)}% is below its floor ${String.format(Locale.ROOT, "%.2f", floor)}%"
            }
        }
        if (below.isNotEmpty()) throw GradleException("coverage floors missed:\n" + below.joinToString("\n") { "  $it" })
    }
}

// The report AGP writes for the standard debug unit tests; CI uploads app/build/reports/coverage.
tasks.register<VerifyCoverage>("verifyCoverage") {
    group = "verification"
    description = "Fails when a package's unit-test line coverage is below its floor."
    floors.set(rootProject.layout.projectDirectory.file("tools/ci/coverage-floors.txt"))
    report.set(layout.buildDirectory.file("reports/coverage/test/standard/debug/report.xml"))
    dependsOn("createStandardDebugUnitTestCoverageReport")
}
