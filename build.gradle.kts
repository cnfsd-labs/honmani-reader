plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

// What the tests write goes into one folder a task, emptied before and after: left in the system's
// folder it once filled the memory it lives in.
subprojects {
    tasks.withType<Test>().configureEach {
        val files = File(System.getProperty("java.io.tmpdir"), "honmani-tests/${Integer.toHexString(rootDir.path.hashCode())}/${this@subprojects.name}-$name")
        systemProperty("java.io.tmpdir", files.path)
        doFirst {
            this@subprojects.delete(files)
            files.mkdirs()
        }
        doLast { runCatching { this@subprojects.delete(files) } }
    }
}
