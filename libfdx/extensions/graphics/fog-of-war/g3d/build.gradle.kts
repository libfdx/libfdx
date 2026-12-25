plugins {
    id("libfdx.java-library")
}

libfdxArtifact("fog_of_war_g3d")

dependencies {
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:camera"))
}
