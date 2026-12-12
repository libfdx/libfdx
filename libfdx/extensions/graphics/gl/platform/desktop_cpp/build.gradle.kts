plugins {
    id("libfdx.java-library")
}

libfdxArtifact("gl_desktop_cpp")

dependencies {
    api(project(":libfdx:extensions:graphics:gl:core"))
    runtimeOnly(project(":libfdx:backends:cpp_shared"))
}
