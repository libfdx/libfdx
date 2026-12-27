import org.gradle.api.tasks.testing.Test
import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    id("libfdx.java-library")
}

libfdxArtifact("backend_desktop")

val lwjglVersion = libs.versions.lwjgl.get()
val lwjglNativeClassifiers = arrayOf(
    "natives-windows",
    "natives-linux",
    "natives-macos",
    "natives-macos-arm64"
)

// Each native test JVM must load exactly one WebGPU bridge and one native library.
fun nativeTestRuntime(name: String) = configurations.create(name) {
    isCanBeConsumed = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}

val wgpuFfm = nativeTestRuntime("wgpuFfm")
val wgpuJni = nativeTestRuntime("wgpuJni")
val dawnFfm = nativeTestRuntime("dawnFfm")
val dawnJni = nativeTestRuntime("dawnJni")
val localWebGpu = gradle.includedBuilds.find { it.name == "jWebGPU" }?.projectDir

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    implementation(project(":libfdx:framework:math"))
    api(project(":libfdx:framework:assets:loaders"))
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:input"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:providers:graphics:gl:core"))
    api(project(":libfdx:framework:providers:graphics:vulkan:core"))

    runtimeOnly(project(":libfdx:framework:fdx:platform:desktop"))

    api(libs.lwjgl)
    api(libs.lwjgl.freetype)
    api(libs.lwjgl.glfw)
    compileOnly(libs.lwjgl.opengl)
    compileOnly(libs.lwjgl.vulkan)

    testImplementation(project(":libfdx:framework:assets:manager"))
    testImplementation(libs.junit)
    testImplementation(project(":libfdx:framework:providers:graphics:d3d12:core"))
    testImplementation(project(":libfdx:framework:providers:graphics:wgpu:core"))
    testRuntimeOnly(libs.junit.launcher)
    testImplementation(libs.lwjgl.opengl)
    testImplementation(libs.lwjgl.vulkan)

    wgpuFfm(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_ffm"))
    wgpuJni(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_jni"))

    // The normal desktop runtime brings wgpu-native. Dawn uses the same bridge classes.
    dawnFfm(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_ffm")) { isTransitive = false }
    dawnFfm(libs.jwebgpu.ffm)
    dawnFfm(variantOf(libs.jwebgpu.ffm) { classifier("windows-x86_64-dawn") })
    dawnJni(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_jni")) { isTransitive = false }
    dawnJni(libs.jwebgpu.jni)
    dawnJni(variantOf(libs.jwebgpu.jni) { classifier("windows-x86_64-dawn") })
    if (localWebGpu != null) {
        dawnFfm(fileTree(localWebGpu.resolve("webgpu/bindings/ffm/build/classifiers")) { include("*windows-x86_64-dawn.jar") })
        dawnJni(fileTree(localWebGpu.resolve("webgpu/bindings/jni/build/classifiers")) { include("*windows-x86_64-dawn.jar") })
    }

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
    exclude("io/github/libfdx/graphics/wgpu/**")
    val includeNative = providers.systemProperty(nativeLifecycleProperty).orNull == "true"
    useJUnitPlatform {
        if (!includeNative) excludeTags(nativeLifecycleTag)
    }
    if (includeNative) enableNativeLifecycle()
}

fun Test.webGpuNativeTests(runtime: Configuration, bridge: String, loader: String) {
    group = "verification"
    description = "Runs Windows WebGPU driver tests with $loader over $bridge."
    val tests = sourceSets.test.get()
    testClassesDirs = tests.output.classesDirs
    classpath = tests.runtimeClasspath + runtime
    useJUnitPlatform()
    include("io/github/libfdx/graphics/wgpu/*Test.class")
    systemProperty("libfdx.test.wgpuBridge", bridge)
    systemProperty("libfdx.test.wgpuLoader", loader)
    val output = layout.buildDirectory.dir("reports/$name").get().asFile
    systemProperty("libfdx.test.wgpuAsyncOutput", output)
    systemProperty("libfdx.test.wgpuFailureOutput", output)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    if (bridge == "jni") jvmArgs("-Xcheck:jni")
    doNotTrackState("Driver and device state can change between runs.")
}

tasks.register<Test>("test_desktop_wgpu_ffm") {
    webGpuNativeTests(wgpuFfm, "ffm", "WGPU")
}

tasks.register<Test>("test_desktop_wgpu_jni") {
    webGpuNativeTests(wgpuJni, "jni", "WGPU")
}

tasks.register<Test>("test_desktop_dawn_ffm") {
    webGpuNativeTests(dawnFfm, "ffm", "DAWN")
}

tasks.register<Test>("test_desktop_dawn_jni") {
    webGpuNativeTests(dawnJni, "jni", "DAWN")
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
