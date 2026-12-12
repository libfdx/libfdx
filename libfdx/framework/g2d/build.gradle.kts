plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("g2d")

dependencies {
    api(project(":libfdx:framework:maps"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:framework:assets:loaders"))
    api(project(":libfdx:framework:collections"))
    implementation(project(":libfdx:framework:fdx:core"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
