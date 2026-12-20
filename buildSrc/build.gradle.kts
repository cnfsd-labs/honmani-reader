// Build logic shared by the modules: the ttu web build (BuildTtuTask) and copying its output.
plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
    mavenCentral()
}

dependencies {
    // groovy.json.JsonSlurper reads ttu's package.json files and source maps.
    implementation(localGroovy())
}
