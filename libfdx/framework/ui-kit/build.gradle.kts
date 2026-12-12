plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("ui_kit")

dependencies {
    api(project(":libfdx:framework:collections"))
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:input"))
    api(project(":libfdx:framework:assets:loaders"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:g2d"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
