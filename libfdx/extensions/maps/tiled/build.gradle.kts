plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tiled")

dependencies {
    api(project(":libfdx:framework:maps"))
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:framework:json"))
    testImplementation(libs.junit.jupiter)
    testImplementation(project(":libfdx:framework:g2d"))
    testRuntimeOnly(libs.junit.platform.launcher)
}
sourceSets.named("test") {
    resources.srcDir(rootProject.layout.projectDirectory.dir("tests/assets"))
    resources.include("tiled/**")
}
