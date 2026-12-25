
plugins {
    id("io.github.libfdx")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}


base {
    archivesName.set("sample_multiplayer_2d_webrtc_web")
}

val sampleProjectPath = project.path.substringBefore(":platform:")
dependencies {
    implementation(project("$sampleProjectPath:core"))
    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
    implementation(project(":libfdx:backends:web"))
    implementation(project(":libfdx:framework:providers:graphics:gl:platform:web"))
    implementation(project(":libfdx:framework:providers:graphics:wgpu:platform:web"))
    implementation(project(":libfdx:extensions:net:webrtc:platform:web"))
}

libfdx {
    web {
        mainClass.set("io.github.libfdx.samples.multiplayer.webrtc.web.MultiplayerWebRtcWebLauncher")
        htmlTitle.set("libfdx WebRTC Multiplayer 2D")
        canvasId.set("libfdx-canvas")
        htmlWidth.set(0)
        htmlHeight.set(0)

        target("webgl") {
            defaultPath.set("/?graphics=webgl")
            buildDescription.set("Builds the WebRTC multiplayer sample with WebGL.")
            runDescription.set("Builds and serves the WebRTC multiplayer sample with WebGL.")
        }
        target("webgpu") {
            defaultPath.set("/?graphics=webgpu")
            buildDescription.set("Builds the WebRTC multiplayer sample with WebGPU.")
            runDescription.set("Builds and serves the WebRTC multiplayer sample with WebGPU.")
        }
    }
}
