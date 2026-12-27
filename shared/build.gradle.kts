import org.gradle.api.tasks.Copy
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    android {
        namespace = "app.honmani.reader.shared"
        // Compose 1.13 (BOM 2026.12) needs compileSdk 37.1 or later.
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        withHostTestBuilder {}
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.androidx.room.runtime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
            implementation(libs.onnxruntime.android)
            implementation(libs.androidx.sqlite.framework)
            // As an AAR: the plain JAR holds the libraries of computers.
            implementation("${libs.zstd.jni.get()}@aar")
        }
        jvmMain.dependencies {
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.zstd.jni)
            implementation(libs.onnxruntime)
            implementation(libs.pdfbox)
            implementation(libs.jna)
            implementation(libs.jna.platform)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

room {
    schemaDirectory(rootProject.file("app/schemas").absolutePath)
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspJvm", libs.androidx.room.compiler)
}

val ttu = rootProject.layout.projectDirectory.dir("third_party/ttu-ebook-reader")
val buildTtu = tasks.register<BuildTtuTask>("buildTtu") {
    ttuDir.set(ttu)
    sources.from(fileTree(ttu) { exclude("**/node_modules/**", "**/build/**", "**/.svelte-kit/**", "**/.git") })
    patches.from(fileTree(rootProject.layout.projectDirectory.dir("third_party/patches/ttu-ebook-reader")) { include("*.patch") })
    basePath.set("https://appassets.androidplatform.net")
    workDir.set(layout.buildDirectory.dir("ttu-work"))
    outputDir.set(layout.buildDirectory.dir("generated/ttu"))
}

// Bundle shared assets and the generated ttu web build onto the JVM classpath under assets/
// so the desktop app can serve them alongside Android's APK assets.
tasks.named<Copy>("jvmProcessResources") {
    from(layout.projectDirectory.dir("assets")) {
        into("assets")
    }
    from(buildTtu.flatMap { it.outputDir }) {
        into("assets")
    }
}
