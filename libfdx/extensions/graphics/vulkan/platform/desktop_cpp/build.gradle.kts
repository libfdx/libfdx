import org.gradle.jvm.tasks.Jar

plugins {
    id("libfdx.java-library")
}

libfdxArtifact("vulkan_desktop_cpp")

dependencies {
    api(project(":libfdx:extensions:graphics:vulkan:core"))
    runtimeOnly(project(":libfdx:backends:cpp_shared"))
}

val desktopVulkanSources = project(":libfdx:extensions:graphics:vulkan:platform:desktop_c")
    .layout.projectDirectory.dir("src/main/resources/libfdx-native/desktop/desktop_vulkan")

tasks.processResources {
    from(desktopVulkanSources) {
        into("libfdx-native/desktop/vulkan_cpp")
    }
}

tasks.named<Jar>("sourcesJar") {
    from(desktopVulkanSources) {
        into("libfdx-native/desktop/vulkan_cpp")
    }
}
