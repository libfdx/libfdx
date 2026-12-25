plugins {
    id("libfdx.java-library")
}

libfdxArtifact("gl_web")

dependencies {
    api(project(":libfdx:framework:providers:graphics:gl:core"))

    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
}
