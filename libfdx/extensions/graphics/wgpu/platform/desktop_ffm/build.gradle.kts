plugins {
    id("libfdx.java-library")
}

libfdxArtifact("wgpu_desktop_ffm")

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

dependencies {
    api(project(":libfdx:extensions:graphics:wgpu:core"))
    compileOnly(libs.jwebgpu.core)
    runtimeOnly(libs.bundles.jwebgpu.desktop.ffm)
}
