plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tools_ui_preview")

dependencies {
    api(project(":libfdx:framework:ui-kit"))
    api(project(":libfdx:framework:assets:manager"))
    implementation(project(":libfdx:backends:desktop"))
    runtimeOnly(project(":libfdx:extensions:graphics:gl:platform:desktop"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.named<Test>("test") {
    val temporary = layout.buildDirectory.dir("tmp/test-runtime").get().asFile
    doFirst { temporary.mkdirs() }
    systemProperty("java.io.tmpdir", temporary.absolutePath)
    systemProperty("preview.testClasses", sourceSets.test.get().output.classesDirs.asPath)
}
