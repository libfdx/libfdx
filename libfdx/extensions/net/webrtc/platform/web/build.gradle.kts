plugins {
    id("libfdx.java-library")
}

libfdxArtifact("webrtc_web")

dependencies {
    api(project(":libfdx:extensions:net:webrtc:core"))
    compileOnly(libs.teavm.jso)
    compileOnly(libs.teavm.jso.apis)
}
