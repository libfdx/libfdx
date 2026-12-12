plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("application")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:audio"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:input"))
    api(project(":libfdx:framework:net"))
    api(project(":libfdx:framework:storage"))
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
