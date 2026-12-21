plugins {
    id("libfdx.java-library")
}

libfdxArtifact("vulkan_desktop_cpp")

dependencies {
    api(project(":libfdx:extensions:graphics:vulkan:core"))
    runtimeOnly(project(":libfdx:backends:cpp_shared"))
}
