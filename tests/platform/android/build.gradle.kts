import org.gradle.api.artifacts.component.ModuleComponentSelector

plugins {
    alias(libs.plugins.android.application)
    id("io.github.libfdx")
}

// Android packages one libjWebGPU.so; select its implementation at build time.
val wgpuLoader = System.getProperty("libfdx.test.wgpuLoader", "WGPU").uppercase()
require(wgpuLoader == "WGPU" || wgpuLoader == "DAWN") { "libfdx.test.wgpuLoader must be WGPU or DAWN" }
if (wgpuLoader == "DAWN") {
    val jni = libs.jwebgpu.jni.get().module
    configurations.configureEach {
        resolutionStrategy.dependencySubstitution.all {
            if ((requested as? ModuleComponentSelector)?.moduleIdentifier == jni) {
                artifactSelection {
                    val classifier = requestedSelectors.singleOrNull()?.classifier ?: return@artifactSelection
                    if (classifier.startsWith("android-") && classifier.endsWith("-wgpu")) {
                        withoutArtifactSelectors()
                        selectArtifact("jar", "jar", classifier.removeSuffix("-wgpu") + "-dawn")
                    }
                }
            }
        }
    }
}

val graphicsMatrixRunner = configurations.create("graphicsMatrixRunner") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(org.gradle.api.attributes.Usage.USAGE_ATTRIBUTE, objects.named(org.gradle.api.attributes.Usage.JAVA_RUNTIME))
        attribute(org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}
dependencies { add(graphicsMatrixRunner.name, project(":tests:runner")) }

fun JavaExec.androidGraphicsCheck() {
    group = "verification"
    dependsOn("installDebug")
    classpath = graphicsMatrixRunner
    mainClass.set("io.github.libfdx.tests.utils.runner.PlatformMatrixLauncher")
    workingDir(rootProject.projectDir)
    systemProperties(gradle.startParameter.systemPropertiesArgs.filterKeys { it.startsWith("libfdx.test.") })
    systemProperty("libfdx.test.autoPlatform", "android")
    doFirst { systemProperty("libfdx.test.autoAdb", androidComponents.sdkComponents.adb.get().asFile.absolutePath) }
}

tasks.register<JavaExec>("validate_android_graphics") {
    description = "Installs once, then validates all tests on GLES, Vulkan and WGPU JNI with ADB recovery and a checklist."
    androidGraphicsCheck()
}

tasks.register<JavaExec>("validate_android_assets") {
    description = "Checks direct loading, independent batches, shared scopes and custom assets on Android GLES."
    androidGraphicsCheck()
    systemProperty("libfdx.test.autoTests", "AssetLoadingTest,AssetBatchTest,AssetScopeTest,AssetDependencyTest")
    systemProperty("libfdx.test.autoGraphics", "gles")
}

fun JavaExec.androidVisuals() {
    androidGraphicsCheck()
    systemProperty("libfdx.test.autoTests", "GraphicsRegressionTest")
    systemProperty("libfdx.test.autoReportDirectory", rootProject.layout.buildDirectory.dir("visual-regression/android").get().asFile)
}

tasks.register<JavaExec>("validate_android_visuals") {
    description = "Compares GLES, Vulkan and WGPU JNI frames from the connected Android device."
    androidVisuals()
}

tasks.register<JavaExec>("validate_android_visuals_emulator") {
    description = "Compares a GLES frame on an Android emulator."
    androidVisuals()
    systemProperty("libfdx.test.autoGraphics", "gles")
}

val androidCompileSdkVersion = providers.gradleProperty("androidCompileSdk").get().toInt()
val androidMinSdkVersion = providers.gradleProperty("androidMinSdk").get().toInt()
val androidTargetSdkVersion = providers.gradleProperty("androidTargetSdk").get().toInt()


android {
    namespace = "io.github.libfdx.tests.android"
    compileSdk = androidCompileSdkVersion

    defaultConfig {
        applicationId = "io.github.libfdx.tests.android"
        minSdk = androidMinSdkVersion
        targetSdk = androidTargetSdkVersion
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            assets.directories.add(rootProject.file("tests/assets").absolutePath)
        }
    }
}

dependencies {
    implementation(project(":tests:core"))
    implementation(project(":libfdx:backends:android"))
    implementation(project(":libfdx:framework:providers:graphics:wgpu:platform:android_jni"))
    implementation(project(":libfdx:framework:providers:graphics:vulkan:platform:android_jni"))
}

base {
    archivesName.set("tests_android")
}

libfdx {
    android {
        applicationId.set("io.github.libfdx.tests.android")
        adbExecutable.set(androidComponents.sdkComponents.adb)
        forwardStringSystemPropertyPrefix("libfdx.test.")
        forwardStringSystemPropertyPrefix("libfdx.validation.")

        target("gles") {
            displayName.set("Android GLES graphics tests")
            activity.set("io.github.libfdx.tests.utils.androidtestactivity.AndroidGlesTestActivity")
            runDescription.set("Installs and launches the Android GLES graphics test app.")
        }
        target("wgpu_jni") {
            displayName.set("Android WGPU JNI graphics tests")
            activity.set("io.github.libfdx.tests.utils.androidtestactivity.AndroidWgpuTestActivity")
            runDescription.set("Installs and launches the Android WGPU JNI graphics test app.")
        }
        target("vulkan") {
            displayName.set("Android Vulkan graphics tests")
            activity.set("io.github.libfdx.tests.utils.androidtestactivity.AndroidVulkanTestActivity")
            runDescription.set("Installs and launches the Android Vulkan graphics test app.")
        }
    }
}
