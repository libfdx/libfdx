plugins {
    id("io.github.libfdx")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("tests_desktop_native")
}

tasks.processResources {
    from("src/main/c/libfdx_test_process.h") {
        into("libfdx-native/desktop/desktop_cpp")
    }
}

dependencies {
    implementation(project(":tests:core"))
    implementation(project(":libfdx:backends:desktop_cpp"))
    runtimeOnly(project(":libfdx:framework:providers:graphics:gl:platform:desktop_cpp"))
    runtimeOnly(project(":libfdx:framework:providers:graphics:vulkan:platform:desktop_cpp"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

val nativeFrames = providers.gradleProperty("nativeFrames").orElse("0")
val nativeTest = providers.gradleProperty("nativeTest").orElse("selector")
val nativeBuildJobs = providers.gradleProperty("nativeBuildJobs")
    .map(String::toInt)
    .orElse(minOf(8, Runtime.getRuntime().availableProcessors()))

libfdx {
    assets(rootProject.layout.projectDirectory.dir("tests/assets"))
    desktopCPP {
        // Keep test builds optimized per file without the full-program optimization link.
        cmakeArguments.add("-DJNATIVE_IPO=OFF")
        cmakeArguments.add("-DJNATIVE_MSVC_AGGRESSIVE_INLINING=OFF")
        cmakeArguments.add(nativeBuildJobs.map { jobs ->
            require(jobs > 0) { "nativeBuildJobs must be positive" }
            "-DJNATIVE_MSVC_COMPILE_JOBS=$jobs"
        })
        cmakeBuildArguments.addAll(nativeBuildJobs.map { jobs -> listOf("--parallel", jobs.toString()) })
        // Keep generated C++ object paths within jNative's portable path budget.
        outputDir.set(rootProject.layout.buildDirectory.dir("tests-cpp"))
        val testProperties = System.getProperties().stringPropertyNames()
            .filter { it.startsWith("libfdx.test.") }
            .sorted()
            .map { "-D$it=${System.getProperty(it)}" }
        target("opengl") {
            displayName.set("desktop C++ OpenGL graphics tests")
            mainClass.set("io.github.libfdx.tests.utils.desktopcpp.DesktopCPPOpenGLTestLauncher")
            targetFileName.set("libfdx-tests-opengl-desktop-cpp")
            runArgs.set(listOf(nativeTest.get(), nativeFrames.get()) + testProperties)
        }
        target("vulkan") {
            displayName.set("desktop C++ Vulkan graphics tests")
            mainClass.set("io.github.libfdx.tests.utils.desktopcpp.DesktopCPPVulkanTestLauncher")
            targetFileName.set("libfdx-tests-vulkan-desktop-cpp")
            runArgs.set(listOf(nativeTest.get(), nativeFrames.get()) + testProperties)
        }
    }
}
