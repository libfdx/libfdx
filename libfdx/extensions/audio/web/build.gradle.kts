plugins {
    id("libfdx.java-library")
}

libfdxArtifact("audio_web")

dependencies {
    api(project(":libfdx:framework:audio"))
    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
}
