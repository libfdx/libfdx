plugins {
    id("libfdx.java-library")
}

libfdxArtifact("vulkan_desktop_cpp")

dependencies {
    api(project(":libfdx:framework:providers:graphics:vulkan:core"))
    runtimeOnly(project(":libfdx:backends:cpp_shared"))
}
