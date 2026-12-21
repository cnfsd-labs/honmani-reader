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
}

compose.desktop {
    application {
        mainClass = "app.honmani.reader.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Honmani"
            packageVersion = "1.0.0"
            vendor = "CNFSD Labs"
            modules("java.sql", "java.logging", "java.naming", "jdk.unsupported", "java.desktop")

            windows {
                menu = true
                shortcut = true
                upgradeUuid = "7e4c9a12-3b68-4f52-9d01-8b2a5c3f6e40"
                iconFile.set(project.file("src/main/resources/honmani.ico"))
            }
        }
    }
}
