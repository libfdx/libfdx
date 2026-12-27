plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tiled_g2d")

dependencies {
    api(project(":libfdx:extensions:tiled:core"))
    api(project(":libfdx:framework:g2d"))
    testImplementation(project(":libfdx:framework:assets:manager"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}

sourceSets.named("test") {
    resources.srcDir(rootProject.layout.projectDirectory.dir("tests/assets"))
    resources.include("tiled/**")
}
