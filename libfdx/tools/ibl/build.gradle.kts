plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
    application
}

libfdxArtifact("tools_ibl")

dependencies {
    api(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
application { mainClass.set("io.github.libfdx.tools.ibl.IblMain") }
tasks.named<JavaExec>("run") { workingDir(rootProject.projectDir) }
