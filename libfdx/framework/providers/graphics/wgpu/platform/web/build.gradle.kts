plugins {
    id("libfdx.java-library")
}

libfdxArtifact("wgpu_web")

val standalone = dependencies.variantOf(libs.jwebgpu.web) {
    classifier("wasm-standalone")
}

dependencies {
    api(project(":libfdx:framework:providers:graphics:wgpu:core"))
    implementation(project(":libfdx:framework:providers:graphics:gl:platform:web"))
    implementation(libs.jwebgpu.web)
    runtimeOnly(standalone)
    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
}
