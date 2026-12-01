plugins {
    id("java-library")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("sample_cedarinlet_core")
}

dependencies {
    api(project(":libfdx:framework:application"))
    implementation(project(":libfdx:framework:g3d"))
    implementation(project(":libfdx:framework:ui-kit"))
    implementation(project(":libfdx:extensions:graphics:effects"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    from(layout.projectDirectory.dir("../assets"))
}

tasks.test {
    useJUnitPlatform()
}
