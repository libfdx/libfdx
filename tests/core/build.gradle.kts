plugins {
    id("java-library")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("tests_core")
}

dependencies {
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:extensions:audio:loaders"))
    api(project(":libfdx:framework:input"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:camera"))
    api(project(":libfdx:framework:g2d"))
    api(project(":libfdx:extensions:tiled:g2d"))
    api(project(":libfdx:extensions:graphics:effects"))
    api(project(":libfdx:framework:g3d"))
    api(project(":libfdx:extensions:graphics:meshoptimizer:core"))
    api(project(":libfdx:extensions:graphics:outlines:g2d"))
    api(project(":libfdx:extensions:graphics:outlines:g3d"))
    api(project(":libfdx:extensions:graphics:particles:g2d"))
    api(project(":libfdx:extensions:graphics:particles:g3d"))
    api(project(":libfdx:extensions:graphics:shader-graph:g2d"))
    api(project(":libfdx:extensions:graphics:shader-graph:g3d"))
    api(project(":libfdx:framework:ui-kit"))
    api(project(":libfdx:extensions:scenario_validator:core"))
    api(project(":libfdx:extensions:scenario_validator:ui-kit"))
}
