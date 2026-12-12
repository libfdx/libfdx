plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("audio_openal")

dependencies {
    api(project(":libfdx:framework:audio"))
    implementation(libs.lwjgl)
    implementation(libs.lwjgl.openal)
    for (platform in listOf("windows", "linux", "macos", "macos-arm64")) {
        runtimeOnly("org.lwjgl:lwjgl:${libs.versions.lwjgl.get()}:natives-$platform")
        runtimeOnly("org.lwjgl:lwjgl-openal:${libs.versions.lwjgl.get()}:natives-$platform")
    }
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
