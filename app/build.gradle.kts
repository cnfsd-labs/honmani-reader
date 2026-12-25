import java.time.Duration
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.honmani.reader"
    // Compose 1.13 (BOM 2026.12) needs compileSdk 37.1 or later.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.honmani.reader"
        minSdk = 26
        targetSdk = 36
        // Play needs a higher version code for every upload: the release workflow's run number
        // times 10 plus its attempt (.github/workflows/release.yml); 1 for every other build.
        versionCode = System.getenv("HONMANI_VERSION_CODE")?.toInt() ?: 1
        // From a tag `release/<version>`: <version> when it starts like one ("0.2.0"), else the
        // default with the tag's name appended ("release/test-1" -> "0.1.0-test-1").
        val defaultVersionName = "0.1.0"
        val releaseTag = System.getenv("GITHUB_REF_NAME")?.takeIf { it.startsWith("release/") }?.removePrefix("release/")
        versionName = when {
            releaseTag.isNullOrBlank() -> defaultVersionName
            Regex("\\d+\\.\\d+.*").matches(releaseTag) -> releaseTag
            else -> "$defaultVersionName-$releaseTag"
        }
    }

    signingConfigs {
        // The Play upload key, only in the release workflow (from repository secrets). Every
        // other release build stays unsigned; Play re-signs uploads with the app signing key.
        System.getenv("HONMANI_UPLOAD_KEYSTORE")?.let { keystore ->
            create("upload") {
                storeFile = file(keystore)
                storePassword = System.getenv("HONMANI_UPLOAD_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("HONMANI_UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("HONMANI_UPLOAD_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("upload")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            manifestPlaceholders["appLabel"] = "@string/app_name"
        }
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "Honmani debug"
        }
        // Release code (R8, not debuggable) signed with the debug key, so test builds from CI
        // install directly and show real-world performance.
        create("internal") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".internal"
            manifestPlaceholders["appLabel"] = "Honmani internal"
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // Group startup-prof.txt classes into classes.dex so cold start touches fewer dex pages.
    experimentalProperties["android.experimental.r8.dex-startup-optimization"] = true

    androidResources {
        // The default pattern also drops directories starting with "_", which removes ttu's
        // _app/ (all of its JavaScript and CSS). Same list without that entry.
        @Suppress("DEPRECATION")
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    // The exported database schemas, for the migration tests: MigrationTestHelper reads them as
    // assets, and Robolectric only sees the app's merged assets (not the test source set's). Debug
    // builds only, which the unit tests run against; release and internal don't carry them.
    sourceSets.getByName("debug").assets.directories += "$projectDir/schemas"

    // The assets the desktop app shares (injected reader scripts, sample books, radicals,
    // licences) live in shared/assets; they keep their paths in the APK (assets/honmani/...).
    sourceSets.getByName("main").assets.directories += "${rootProject.projectDir}/shared/assets"

    lint {
        abortOnError = true
        // lintDebug (CI's lint gate) checks the same sources; the lintVital run that assemble and
        // bundle tasks add for release and internal re-analysed them for about 3.5 minutes.
        checkReleaseBuilds = false
        // Dependency freshness is handled by Dependabot, not by failing lint.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// ッツ Ebook Reader's web build (BuildTtuTask in buildSrc) runs in :shared, which also feeds the
// desktop app; this copy keeps its output at build/generated/ttu, where the browser tests
// (web-tests, TTU_DIR) and CI's `:app:buildTtu` step expect it.
val buildTtu = tasks.register<SyncDirectoryTask>("buildTtu") {
    from.from(rootProject.layout.projectDirectory.dir("shared/build/generated/ttu"))
    dependsOn(":shared:buildTtu")
    outputDir.set(layout.buildDirectory.dir("generated/ttu"))
}

// A unit test that hangs (a socket or a flow waiting forever) fails the build after a while and
// is the last one named in the log, instead of holding CI until it is cancelled. The whole
// suite takes about three minutes.
tasks.withType<Test>().configureEach {
    timeout.set(Duration.ofMinutes(6))
    testLogging { events("started", "failed") }
    // Robolectric's Android 16 (SDK 36) sets up shared memory through a JDK-internal class.
    jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
    // The one-off Aozora grading run (AozoraIndexGrader, scripts/aozora-index/README.md): hours
    // long, so no timeout, more heap, visible output, and never taken as up to date.
    if (System.getenv("HONMANI_GRADER_OUT") != null) {
        timeout.set(Duration.ofHours(12))
        maxHeapSize = "3g"
        testLogging.showStandardStreams = true
        outputs.upToDateWhen { false }
        outputs.cacheIf { false }
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(buildTtu, SyncDirectoryTask::outputDir)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":shared-ui"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
}
