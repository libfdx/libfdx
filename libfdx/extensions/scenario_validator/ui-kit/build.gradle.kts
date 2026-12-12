plugins {
    id("libfdx.java-library")
}

libfdxArtifact("scenario_validator_ui_kit")

dependencies {
    api(project(":libfdx:extensions:scenario_validator:core"))
    api(project(":libfdx:framework:ui-kit"))
}
