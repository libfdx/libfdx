plugins {
    id("libfdx.java-library")
}

libfdxArtifact("display")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
}
