plugins {
    id("libfdx.java-library")
}

libfdxArtifact("fog_of_war_g2d")

dependencies {
    api(project(":libfdx:framework:graphics"))
}
