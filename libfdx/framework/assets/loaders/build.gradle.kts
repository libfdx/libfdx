import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("asset_loaders")

dependencies {
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:framework:json"))
    compileOnly(libs.teavm.interop)
    compileOnly(libs.teavm.jso)
    compileOnly(libs.teavm.jso.apis)
    compileOnly("org.teavm:teavm-core:${libs.versions.teavm.get()}")
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

configurations.compileClasspath {
    attributes {
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}
