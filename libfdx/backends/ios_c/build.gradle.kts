plugins {
    id("libfdx.java-library")
}

libfdxArtifact("backend_ios_c")

dependencies {
    implementation(project(":libfdx:backends:c_shared"))

    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:input"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:extensions:graphics:gl:core"))
    api(libs.teavm.interop)

    runtimeOnly(project(":libfdx:framework:fdx:platform:shared"))
}
