
plugins {
    id("java-library")
}

base {
    archivesName.set("benchmark_core")
}

dependencies {
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:g2d"))
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
