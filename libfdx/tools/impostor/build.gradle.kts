plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tools_impostor")

dependencies {
    api(project(":libfdx:extensions:graphics:impostors"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
