plugins {
    id("libfdx.java-library")
}

libfdxArtifact("gl_desktop_cpp")

dependencies {
    api(project(":libfdx:framework:providers:graphics:gl:core"))
    runtimeOnly(project(":libfdx:backends:cpp_shared"))
}
