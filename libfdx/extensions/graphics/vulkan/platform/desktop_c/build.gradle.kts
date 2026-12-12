plugins {
    id("libfdx.java-library")
}

libfdxArtifact("vulkan_desktop_c")

dependencies {
    api(project(":libfdx:extensions:graphics:vulkan:core"))
    runtimeOnly(project(":libfdx:backends:c_shared"))
}
