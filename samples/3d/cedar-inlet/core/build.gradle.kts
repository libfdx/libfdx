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
    implementation(project(":libfdx:extensions:graphics:water"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    from(layout.projectDirectory.dir("../assets"))
    // Only a checkout can combine a bake and a launch in one invocation.
    val art = "${project.path.substringBeforeLast(':')}:art"
    if (project.findProject(art) != null) {
        mustRunAfter("$art:exportModels", "$art:exportDriftwood", "$art:exportWarehouse",
            "$art:bakeShoreStones", "$art:bakeBasinCover", "$art:bakeMeadowGrass", "$art:bakeFirImpostors",
            "$art:bakeSurfaceWear", "$art:bakePrintedFittings", "$art:bakeWindowGlass", "$art:bakeWindowViews",
            "$art:bakeWarehouse", "$art:bakePorchLight", "$art:bakeHeadwall",
            "$art:bakeSurfaceHeights", "$art:bakeShoreDeposits", "$art:bakeWindRipples", "$art:bakeCloudVolume",
            "$art:bakeShoreShaders")
    }
}

tasks.test {
    useJUnitPlatform()
}
