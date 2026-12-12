plugins {
    id("libfdx.java-library")
}

libfdxArtifact("gl_desktop_c")

dependencies {
    api(project(":libfdx:extensions:graphics:gl:core"))
    runtimeOnly(project(":libfdx:backends:c_shared"))
}
