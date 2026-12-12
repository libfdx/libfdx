plugins {
    id("libfdx.java-library")
}

libfdxArtifact("wgpu_web")

dependencies {
    api(project(":libfdx:extensions:graphics:wgpu:core"))
    implementation(project(":libfdx:extensions:graphics:gl:platform:web"))

    implementation(libs.jwebgpu.web)
    implementation(libs.jwebgpu.web.wasm)
    implementation(libs.jmultiplatform)
    implementation(libs.teavm.extension.spi)
    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
}
