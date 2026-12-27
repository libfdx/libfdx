import io.github.libfdx.gradle.LibfdxDesktopJvmTargetExtension
import org.gradle.api.attributes.java.TargetJvmVersion
import org.gradle.api.tasks.Delete

plugins {
    id("io.github.libfdx")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

val glRuntimeClasspath = configurations.create("glRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val vulkanRuntimeClasspath = configurations.create("vulkanRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val wgpuRuntimeClasspath = configurations.create("wgpuRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}

val interactiveGraphicsRuntimeClasspath = files(
    glRuntimeClasspath,
    vulkanRuntimeClasspath,
    wgpuRuntimeClasspath,
)

dependencies {
    implementation(project(":tests:runner"))
    implementation(project(":libfdx:extensions:graphics:fog-of-war:g2d"))
    implementation(project(":libfdx:extensions:graphics:fog-of-war:g3d"))
    implementation(project(":tests:core"))
    implementation(project(":libfdx:backends:desktop"))
    implementation(project(":libfdx:extensions:audio:openal"))
    implementation(project(":libfdx:framework:providers:graphics:d3d12:core"))
    implementation(project(":libfdx:framework:providers:graphics:wgpu:core"))

    glRuntimeClasspath(project(":libfdx:framework:providers:graphics:gl:platform:desktop"))
    vulkanRuntimeClasspath(project(":libfdx:framework:providers:graphics:vulkan:platform:desktop"))
    wgpuRuntimeClasspath(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_ffm"))
}

val appAssets = layout.projectDirectory.dir("../../assets")

sourceSets.main {
    resources.srcDir(appAssets)
}

fun LibfdxDesktopJvmTargetExtension.graphics(name: String, label: String) {
    systemProperty("libfdx.test.graphics", name)
    systemProperty("libfdx.test.graphicsLabel", label)
    launchProperty("graphics", name)
    launchProperty("graphicsLabel", label)
}

libfdx {
    assets(appAssets)

    uiPreview {
        runtimeClasspath.from(interactiveGraphicsRuntimeClasspath)
    }

    desktopJvm {
        mainClass.set("io.github.libfdx.tests.utils.desktoptestlauncher.DesktopTestLauncher")
        workingDir.set(rootProject.layout.projectDirectory)
        minHeapSize.set("64m")
        maxHeapSize.set("1g")
        forwardSystemPropertyPrefix("libfdx.test.")
        forwardSystemPropertyPrefix("libfdx.validation.")
        forwardSystemProperty("libfdx.profileFrames")

        target("tests_d3d12") {
            displayName.set("Direct3D 12 graphics tests")
            runtimeClasspath(interactiveGraphicsRuntimeClasspath)
            graphics("d3d12", "Direct3D 12")
            runDescription.set("Runs graphics tests with Direct3D 12 through Java 25 FFM on Windows.")
        }
        target("tests_auto") {
            displayName.set("All desktop graphics tests")
            runtimeClasspath(interactiveGraphicsRuntimeClasspath)
            systemProperty("libfdx.test.name", "auto")
            runDescription.set("Runs every chooser test across all desktop graphics providers with isolated processes and a checklist.")
        }
        target("tests_gl") {
            displayName.set("GL graphics tests")
            runtimeClasspath(interactiveGraphicsRuntimeClasspath)
            graphics("gl", "GL")
            runDescription.set("Runs graphics tests with desktop GL.")
        }
        target("tests_wgpu") {
            displayName.set("WGPU graphics tests")
            runtimeClasspath(interactiveGraphicsRuntimeClasspath)
            graphics("wgpu", "WGPU")
            runDescription.set("Runs graphics tests with WGPU.")
        }
        target("tests_vulkan") {
            displayName.set("Vulkan graphics tests")
            runtimeClasspath(interactiveGraphicsRuntimeClasspath)
            graphics("vulkan", "Vulkan")
            runDescription.set("Runs graphics tests with desktop Vulkan.")
        }
    }
}

val captureGalleryWidgets = mapOf(
    "tiled" to "TiledMapTest",
    "scene" to "SceneShowcaseTest",
    "audio" to "AudioPlaybackTest"
).map { (name, test) ->
    tasks.register<JavaExec>("verify_gallery_hud_$name") {
        group = "verification"
        description = "Renders $test on OpenGL and captures its UI Kit widgets."
        classpath(tasks.named("libfdx_desktop_jvm_tests_gl_build"))
        mainClass.set("io.github.libfdx.tests.utils.desktoptestlauncher.DesktopTestLauncher")
        workingDir = rootProject.projectDir
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        systemProperty("libfdx.test.name", test)
        systemProperty("libfdx.test.graphics", "gl")
        systemProperty("libfdx.test.frames", "240")
        systemProperty("libfdx.test.maximized", "false")
        systemProperty("libfdx.test.visible", "false")
        systemProperty("libfdx.test.capture", layout.buildDirectory.file("reports/gallery-hud/$name.ppm").get().asFile.absolutePath)
    }
}

tasks.register("verify_gallery_hud") {
    group = "verification"
    description = "Renders the gallery map, scene and audio controls."
    dependsOn(captureGalleryWidgets)
}

fun JavaExec.desktopGraphicsCheck(test: String) {
    group = "verification"
    classpath(tasks.named("libfdx_desktop_jvm_tests_auto_build"))
    mainClass.set("io.github.libfdx.tests.utils.desktoptestlauncher.DesktopTestLauncher")
    workingDir = rootProject.projectDir
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperties(gradle.startParameter.systemPropertiesArgs.filterKeys { it.startsWith("libfdx.test.") })
    systemProperty("libfdx.test.name", "auto")
    systemProperty("libfdx.test.autoTests", test)
    val os = System.getProperty("os.name").lowercase()
    if ("libfdx.test.autoGraphics" !in systemProperties && !os.startsWith("windows")) {
        systemProperty("libfdx.test.autoGraphics", if (os.startsWith("mac")) "gl,wgpu" else "gl,vulkan,wgpu")
    }
}

tasks.register<JavaExec>("verify_fog_of_war") {
    group = "verification"
    description = "Checks covered and revealed pixels from both fog-of-war extensions on OpenGL."
    classpath(sourceSets["main"].runtimeClasspath, glRuntimeClasspath)
    mainClass.set("io.github.libfdx.tests.FogOfWarOverlayTest")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("libfdx.test.capture", layout.buildDirectory.file("reports/fog-of-war/overlays.ppm").get().asFile.absolutePath)
}

tasks.register<JavaExec>("validate_desktop_assets") {
    description = "Checks direct loading, independent batches, shared scopes and custom assets on desktop graphics providers."
    dependsOn(":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_host_native")
    desktopGraphicsCheck("AssetLoadingTest,AssetBatchTest,AssetScopeTest,AssetDependencyTest")
    systemProperty("libfdx.test.maximized", "false")
    systemProperty("libfdx.test.visible", "false")
    systemProperty("libfdx.test.autoCaptureFrames", "true")
}

tasks.register<JavaExec>("validate_desktop_instancing") {
    description = "Checks rendered pixels for packed and instanced draws on desktop graphics providers."
    desktopGraphicsCheck("InstancingBasicTest")
}

tasks.register<JavaExec>("validate_desktop_visuals") {
    description = "Compares desktop provider framebuffers with a deterministic reference."
    dependsOn(":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_host_native")
    desktopGraphicsCheck("GraphicsRegressionTest")
    systemProperty("libfdx.test.maximized", "false")
    systemProperty("libfdx.test.autoReportDirectory", rootProject.layout.buildDirectory.dir("visual-regression/desktop").get().asFile)
}

tasks.register("validate_desktop_graphics") {
    group = "verification"
    description = "Runs the desktop test/API matrix and writes an incremental checklist."
    dependsOn("libfdx_desktop_jvm_tests_auto_run")
}

val cleanTestRuntimeStorage = tasks.register<Delete>("clean_test_runtime_storage") {
    group = "verification"
    description = "Removes the default persistent store created by StorageTest."
    onlyIf {
        gradle.startParameter.systemPropertiesArgs["libfdx.test.storageName"].isNullOrBlank()
    }
    delete(rootProject.layout.projectDirectory.file("storage/runtime-storage-test.json"))
    doLast {
        val storageDirectory = rootProject.layout.projectDirectory.dir("storage").asFile
        if (storageDirectory.isDirectory && storageDirectory.list().isNullOrEmpty()) {
            storageDirectory.delete()
        }
    }
}

tasks.configureEach {
    if (name.startsWith("libfdx_desktop_jvm_") && name.endsWith("_run")) {
        finalizedBy(cleanTestRuntimeStorage)
    }
}
