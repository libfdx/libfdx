plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("webrtc_desktop_jni")

dependencies {
    api(project(":libfdx:extensions:net:webrtc:core"))
    api(libs.webrtc.java)
    implementation(libs.java.websocket)
    testImplementation(project(":libfdx:extensions:net:webrtc:signaling_server"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    runtimeOnly("dev.onvoid.webrtc:webrtc-java:${libs.versions.webrtcJava.get()}:windows-x86_64")
    runtimeOnly("dev.onvoid.webrtc:webrtc-java:${libs.versions.webrtcJava.get()}:linux-x86_64")
    runtimeOnly("dev.onvoid.webrtc:webrtc-java:${libs.versions.webrtcJava.get()}:macos-x86_64")
    runtimeOnly("dev.onvoid.webrtc:webrtc-java:${libs.versions.webrtcJava.get()}:macos-aarch64")
}

tasks.named<Test>("test") {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
