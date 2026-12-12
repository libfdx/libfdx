plugins {
    id("libfdx.java-library")
}

libfdxArtifact("gl_desktop")

val lwjglVersion = libs.versions.lwjgl.get()
val lwjglNativeClassifiers = arrayOf(
    "natives-windows",
    "natives-linux",
    "natives-macos",
    "natives-macos-arm64"
)

dependencies {
    api(libs.lwjgl.opengl)
    lwjglNativeClassifiers.forEach { classifier ->
        api("org.lwjgl:lwjgl-opengl:$lwjglVersion:$classifier")
    }
}
