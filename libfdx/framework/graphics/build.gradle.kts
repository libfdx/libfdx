plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:math"))
    api(project(":libfdx:framework:display"))
    implementation(project(":libfdx:framework:json"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
