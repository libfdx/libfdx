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
    // A combined bake and launch must see the new resources. Ordinary builds use
    // the bundled files and do not depend on Blender or the offline tools.
    val art = "${project.path.substringBeforeLast(':')}:art"
    mustRunAfter("$art:exportModels", "$art:exportDriftwood", "$art:exportWarehouse",
        "$art:bakeShoreStones", "$art:bakeBasinCover", "$art:bakeMeadowGrass", "$art:bakeFirImpostors",
        "$art:bakeSurfaceWear", "$art:bakeWindowGlass", "$art:bakeWarehouse", "$art:bakeHeadwall",
        "$art:bakeSurfaceHeights", "$art:bakeShoreDeposits", "$art:bakeWindRipples", "$art:bakeCloudVolume")
    from(layout.projectDirectory.dir("../assets"))
}

tasks.test {
    useJUnitPlatform()
}
