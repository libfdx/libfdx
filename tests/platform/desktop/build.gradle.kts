import io.github.libfdx.gradle.LibfdxDesktopJvmTargetExtension
import java.time.Duration
import org.gradle.api.artifacts.component.ModuleComponentSelector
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

val runtimeFdxClasspath = configurations.create("runtimeFdxClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}

val wgpuJniRuntimeClasspath = configurations.create("wgpuJniRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}

// jParser requires a single native provider for each platform on the test classpath.
if (System.getProperty("libfdx.test.nativeWgpuAsync") == "true" &&
        System.getProperty("libfdx.test.wgpuLoader", "DAWN") == "DAWN") {
    fun Configuration.useDawn(binding: ModuleIdentifier) {
        resolutionStrategy.dependencySubstitution.all {
            if ((requested as? ModuleComponentSelector)?.moduleIdentifier == binding) {
                artifactSelection {
                    if (requestedSelectors.singleOrNull()?.classifier == "windows-x86_64-wgpu") {
                        withoutArtifactSelectors()
                        selectArtifact("jar", "jar", "windows-x86_64-dawn")
                    }
                }
            }
        }
    }
    wgpuRuntimeClasspath.useDawn(libs.jwebgpu.ffm.get().module)
    wgpuJniRuntimeClasspath.useDawn(libs.jwebgpu.jni.get().module)
}

val interactiveGraphicsRuntimeClasspath = files(
    glRuntimeClasspath,
    vulkanRuntimeClasspath,
    wgpuRuntimeClasspath,
)

//base {
//    archivesName.set("tests_desktop")
//}

dependencies {
    implementation(project(":tests:runner"))
    testImplementation(project(":libfdx:extensions:graphics:fog-of-war:g2d"))
    testImplementation(project(":libfdx:extensions:graphics:fog-of-war:g3d"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
    implementation(project(":tests:core"))
    implementation(project(":libfdx:backends:desktop"))
    implementation(project(":libfdx:extensions:audio:openal"))
    implementation(project(":libfdx:framework:providers:graphics:d3d12:core"))
    implementation(project(":libfdx:framework:providers:graphics:wgpu:core"))

    glRuntimeClasspath(project(":libfdx:framework:providers:graphics:gl:platform:desktop"))
    vulkanRuntimeClasspath(project(":libfdx:framework:providers:graphics:vulkan:platform:desktop"))
    wgpuRuntimeClasspath(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_ffm"))
    wgpuJniRuntimeClasspath(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_jni"))
    runtimeFdxClasspath(project(":libfdx:framework:fdx:platform:desktop"))
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    // Discover nested tests through their enclosing class, not callback/helper class files.
    // Optional native callback parents must not be loaded by ordinary JVM test discovery.
    exclude("**/*${'$'}*.class")
    val temporaryDirectory = layout.buildDirectory.dir("tmp/tests")
    systemProperty("java.io.tmpdir", temporaryDirectory.get().asFile.absolutePath)
    doFirst { temporaryDirectory.get().asFile.mkdirs() }
    if (System.getProperty("libfdx.test.nativeWgpuShaderFailure") == "true"
            || System.getProperty("libfdx.test.nativeWgpuPreparation") == "true"
            || System.getProperty("libfdx.test.nativeWgpuAsync") == "true") {
        val bridge = System.getProperty("libfdx.test.wgpuBridge", "ffm")
        classpath += when (bridge) {
            "ffm" -> wgpuRuntimeClasspath
            "jni" -> wgpuJniRuntimeClasspath
            else -> throw GradleException("libfdx.test.wgpuBridge must be ffm or jni")
        } + runtimeFdxClasspath
        systemProperty("libfdx.test.wgpuBridge", bridge)
        systemProperty("libfdx.test.nativeWgpuAsync", System.getProperty("libfdx.test.nativeWgpuAsync", "false"))
        systemProperty("libfdx.test.wgpuLoader", System.getProperty("libfdx.test.wgpuLoader", "DAWN"))
        val dawnPreparation = System.getProperty("libfdx.test.nativeDawnPreparation") == "true"
        systemProperty("libfdx.test.wgpuAsyncOutput", rootProject.layout.buildDirectory.dir(
            if (dawnPreparation) "native-dawn-preparation" else "dawn-snapshot-validation").get().asFile)
        if (dawnPreparation) workingDir(rootProject.projectDir)
        if (bridge == "jni") jvmArgs("-Xcheck:jni")
        systemProperty("libfdx.test.nativeWgpuShaderFailure", System.getProperty("libfdx.test.nativeWgpuShaderFailure", "false"))
        systemProperty("libfdx.test.nativeWgpuPreparation", System.getProperty("libfdx.test.nativeWgpuPreparation", "false"))
        systemProperty("libfdx.test.nativeDawnPreparation", System.getProperty("libfdx.test.nativeDawnPreparation", "false"))
        systemProperty("libfdx.test.wgpuFailureOutput", layout.buildDirectory.dir("wgpu-shader-failure").get().asFile)
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        timeout.set(Duration.ofSeconds(60))
        testLogging.showStandardStreams = true
    }
}

fun LibfdxDesktopJvmTargetExtension.graphics(name: String, label: String) {
    systemProperty("libfdx.test.graphics", name)
    systemProperty("libfdx.test.graphicsLabel", label)
    launchProperty("graphics", name)
    launchProperty("graphicsLabel", label)
}

libfdx {
    assets(rootProject.layout.projectDirectory.dir("tests/assets"))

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
    classpath(sourceSets["test"].runtimeClasspath, glRuntimeClasspath)
    mainClass.set("io.github.libfdx.tests.FogOfWarOverlayTest")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("libfdx.test.capture", layout.buildDirectory.file("reports/fog-of-war/overlays.ppm").get().asFile.absolutePath)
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
