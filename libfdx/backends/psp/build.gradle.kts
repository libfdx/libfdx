plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("backend_psp")

dependencies {
    implementation(project(":libfdx:backends:c_shared"))
    implementation(project(":libfdx:tools:font"))
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:graphics"))

    api(libs.teavm.interop)
    compileOnly("org.teavm:teavm-core:${libs.versions.teavm.get()}")

    runtimeOnly(project(":libfdx:framework:fdx:platform:shared"))

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
