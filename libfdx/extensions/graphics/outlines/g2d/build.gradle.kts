plugins {
    id("libfdx.java-library")
}

libfdxArtifact("outlines_g2d")

dependencies {
    api(project(":libfdx:framework:g2d"))
}
