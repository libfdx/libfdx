plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("scenario_validator")

dependencies {
    api(project(":libfdx:framework:collections"))
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:input"))

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
