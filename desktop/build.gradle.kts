import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared-ui"))
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.jb.compose.material3)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jna)
    implementation(libs.jna.platform)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.jb.lifecycle.runtime.compose)
    testImplementation(libs.jb.lifecycle.viewmodel.compose)
}

compose.desktop {
    application {
        mainClass = "app.honmani.reader.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Honmani"
            // Rises with every build of CI: Windows Installer replaces an installed version only by a higher one.
            packageVersion = System.getenv("HONMANI_DESKTOP_VERSION") ?: "0.1.0"
            vendor = "CNFSD Labs"
            modules("java.sql", "java.logging", "java.naming", "jdk.unsupported", "java.desktop")

            windows {
                menu = true
                // Without a name the start menu puts Honmani into a folder called "Unknown".
                menuGroup = "Honmani"
                shortcut = true
                upgradeUuid = "7e4c9a12-3b68-4f52-9d01-8b2a5c3f6e40"
                iconFile.set(project.file("src/main/resources/honmani.ico"))
            }
        }
    }
}

// Drives the built Windows app: see WindowsSmokeTest. Needs :desktop:createDistributable's output.
tasks.register<JavaExec>("smokeTest") {
    group = "verification"
    description = "Opens a book, looks a word up and restarts the built app on a Windows desktop (CI)."
    val test = sourceSets["test"]
    classpath = test.runtimeClasspath
    mainClass.set("app.honmani.reader.desktop.smoke.WindowsSmokeTestKt")
    args(
        layout.buildDirectory.file("compose/binaries/main/app/Honmani/Honmani.exe").get().asFile.path,
        layout.buildDirectory.dir("smoke").get().asFile.path,
    )
}

// The interface sounds are the Android app's (scripts/sounds).
tasks.processResources {
    from("../app/src/main/res/raw") {
        include("ui_*.wav")
        into("sounds")
    }
}

// The class path of the picture tool (scripts/look), which runs without Gradle once compiled.
tasks.register("lookClasspath") {
    dependsOn("testClasses")
    val classpath = sourceSets["test"].runtimeClasspath
    val file = layout.buildDirectory.file("look-classpath.txt")
    inputs.files(classpath)
    outputs.file(file)
    doLast { file.get().asFile.writeText(classpath.asPath) }
}
