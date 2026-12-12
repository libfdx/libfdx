import org.gradle.api.tasks.testing.Test

plugins {
    id("maven-publish")
    id("java-library")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

val moduleName = "backend_desktop"
val lwjglVersion = libs.versions.lwjgl.get()
val lwjglNativeClassifiers = arrayOf(
    "natives-windows",
    "natives-linux",
    "natives-macos",
    "natives-macos-arm64"
)

base {
    archivesName.set(moduleName)
}

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    implementation(project(":libfdx:framework:math"))
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:input"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:extensions:graphics:gl:core"))
    api(project(":libfdx:extensions:graphics:vulkan:core"))

    runtimeOnly(project(":libfdx:framework:fdx:platform:desktop"))

    api(libs.lwjgl)
    api(libs.lwjgl.freetype)
    api(libs.lwjgl.glfw)
    compileOnly(libs.lwjgl.opengl)
    compileOnly(libs.lwjgl.vulkan)

    testImplementation(libs.junit.jupiter)
    testImplementation(project(":libfdx:extensions:graphics:d3d12:core"))
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.lwjgl.opengl)
    testImplementation(libs.lwjgl.vulkan)

    lwjglNativeClassifiers.forEach { classifier ->
        api("org.lwjgl:lwjgl:$lwjglVersion:$classifier")
        api("org.lwjgl:lwjgl-freetype:$lwjglVersion:$classifier")
        api("org.lwjgl:lwjgl-glfw:$lwjglVersion:$classifier")
        testRuntimeOnly("org.lwjgl:lwjgl-opengl:$lwjglVersion:$classifier")
    }
}

val nativeLifecycleProperty = "libfdx.test.nativePreparationLifecycle"
val nativeLifecycleTag = "native-preparation"

fun Test.enableNativeLifecycle() {
    systemProperty(nativeLifecycleProperty, "true")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    doNotTrackState("Driver and device state can change between runs.")
}

tasks.test {
    val includeNative = providers.systemProperty(nativeLifecycleProperty).orNull == "true"
    useJUnitPlatform {
        if (!includeNative) excludeTags(nativeLifecycleTag)
    }
    if (includeNative) enableNativeLifecycle()
}

tasks.register<Test>("test_desktop_native_lifecycle") {
    group = "verification"
    description = "Runs the Windows OpenGL, Vulkan and D3D12 driver lifecycle and shader preparation tests."
    val tests = sourceSets.test.get()
    testClassesDirs = tests.output.classesDirs
    classpath = tests.runtimeClasspath
    useJUnitPlatform { includeTags(nativeLifecycleTag) }
    enableNativeLifecycle()

    if (System.getProperty("os.name").startsWith("Windows")) {
        dependsOn(":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_windows_native_prebuilt")
    } else {
        doFirst { throw GradleException("Desktop native lifecycle tests require Windows and working graphics drivers.") }
    }
}

java {
    withSourcesJar()
    withJavadocJar()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = moduleName
            from(components["java"])
        }
    }
}
