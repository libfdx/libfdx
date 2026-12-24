plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("backend_cpp_shared")

dependencies {
    api(libs.jnative.core)
    api(libs.jnative.interop)
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
