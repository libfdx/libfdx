plugins {
    id("libfdx.java-library")
}

libfdxArtifact("wgpu_web")

// The pinned external release predates the explicit classifier names.
val legacyBinding = gradle.includedBuilds.none { it.name == "jWebGPU" } &&
    libs.versions.jwebgpu.get() == "9b63d29-SNAPSHOT"
val standalone = dependencies.variantOf(libs.jwebgpu.web) {
    classifier(if (legacyBinding) "wasm" else "wasm-standalone")
}

sourceSets.main { java.srcDir(if (legacyBinding) "src/legacy/java" else "src/direct/java") }

dependencies {
    api(project(":libfdx:extensions:graphics:wgpu:core"))
    implementation(project(":libfdx:extensions:graphics:gl:platform:web"))
    implementation(libs.jwebgpu.web)
    runtimeOnly(standalone)
    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
}
