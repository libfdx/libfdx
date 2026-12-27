import com.sun.net.httpserver.HttpServer
import io.github.libfdx.gradle.serveWebFile
import java.net.InetSocketAddress

plugins {
    id("io.github.libfdx")
}

val graphicsMatrixRunner = configurations.create("graphicsMatrixRunner") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(org.gradle.api.attributes.Usage.USAGE_ATTRIBUTE, objects.named(org.gradle.api.attributes.Usage.JAVA_RUNTIME))
        attribute(org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}
dependencies {
    add(graphicsMatrixRunner.name, project(":tests:runner"))
}

abstract class WebGraphicsValidation : JavaExec() {
    @get:Internal
    abstract val webDirectory: DirectoryProperty

    @TaskAction
    override fun exec() {
        val root = webDirectory.get().asFile.canonicalFile
        check(root.resolve("index.html").isFile) { "Missing web build: $root" }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/") { exchange ->
                exchange.responseHeaders.set("Cross-Origin-Opener-Policy", "same-origin")
                exchange.responseHeaders.set("Cross-Origin-Embedder-Policy", "require-corp")
                if (exchange.requestURI.path == "/favicon.ico") {
                    exchange.use { it.sendResponseHeaders(204, -1) }
                } else {
                    serveWebFile(root, exchange)
                }
            }
            server.start()
            systemProperty("libfdx.test.autoWebUrl", "http://127.0.0.1:${server.address.port}")
            super.exec()
        } finally {
            server.stop(0)
        }
    }

}

tasks.withType<WebGraphicsValidation>().configureEach {
    group = "verification"
    dependsOn("libfdx_web_tests_webgl_build", "libfdx_web_tests_webgpu_build")
    classpath = graphicsMatrixRunner
    mainClass.set("io.github.libfdx.tests.utils.runner.PlatformMatrixLauncher")
    workingDir(rootProject.projectDir)
    systemProperties(gradle.startParameter.systemPropertiesArgs.filterKeys { it.startsWith("libfdx.test.") })
    systemProperty("libfdx.test.autoPlatform", "web")
    doFirst {
        webDirectory.convention(tasks.named<io.github.libfdx.gradle.LibfdxRunWebTask>("libfdx_web_tests_webgl_run").get().webappDir)
        val temporaryDirectory = layout.buildDirectory.dir("tmp/browser-runner").get().asFile
        temporaryDirectory.mkdirs()
        systemProperty("java.io.tmpdir", temporaryDirectory.absolutePath)
    }
}

tasks.register<WebGraphicsValidation>("validate_web_graphics") {
    description = "Builds and validates all tests with WebGL and WebGPU in isolated browsers."
}

tasks.register<WebGraphicsValidation>("validate_web_graphics_chrome") {
    description = "Runs the complete WebGL and WebGPU test matrix in headless Chrome."
    systemProperty("libfdx.test.autoWebChannel", "chrome")
    systemProperty("libfdx.test.autoWebHeadless", "true")
}

tasks.register<WebGraphicsValidation>("validate_web_assets") {
    description = "Checks direct loading, independent batches, shared scopes and custom assets on WebGL and WebGPU."
    dependsOn(":libfdx:framework:fdx:platform:web:generate_runtime_fdx_web_native")
    systemProperty("libfdx.test.autoTests", "AssetLoadingTest,AssetBatchTest,AssetScopeTest,AssetDependencyTest")
    systemProperty("libfdx.test.autoWebChannel", "chrome")
    systemProperty("libfdx.test.autoWebHeadless", "true")
    systemProperty("libfdx.test.autoCaptureSeconds", "0.25")
}

tasks.register<WebGraphicsValidation>("validate_web_loading") {
    description = "Checks concurrent glTF loading, input responsiveness and worker cleanup in Chrome on WebGL and WebGPU."
    systemProperty("libfdx.test.autoTests", "ConcurrentGltfLoadingTest")
    systemProperty("libfdx.test.autoWebChannel", "chrome")
    systemProperty("libfdx.test.autoWebHeadless", "true")
}

tasks.register<WebGraphicsValidation>("validate_web_workers") {
    description = "Checks automatic asset loading, image preparation, PBR and shader workers on WebGL and WebGPU."
    systemProperty("libfdx.test.autoTests", "GltfLoadingTest,WebAssetPreparationTest,WebPbrSourceTest,WebShaderWorkerTest")
    systemProperty("libfdx.test.autoWebChannel", "chrome")
    systemProperty("libfdx.test.autoWebHeadless", "true")
}

tasks.register<WebGraphicsValidation>("validate_web_instancing") {
    description = "Checks displayed pixels for packed and instanced draws in Chrome on WebGL and WebGPU."
    systemProperty("libfdx.test.autoTests", "InstancingBasicTest")
    if ("libfdx.test.autoWebChannel" !in systemProperties && "libfdx.test.autoWebExecutable" !in systemProperties) {
        systemProperty("libfdx.test.autoWebChannel", "chrome")
    }
}

fun WebGraphicsValidation.webVisuals(profile: String, software: Boolean = false) {
    dependsOn(":libfdx:framework:fdx:platform:web:generate_runtime_fdx_web_native")
    systemProperty("libfdx.test.autoTests", "GraphicsRegressionTest")
    systemProperty("libfdx.test.autoWebChannel", "chrome")
    systemProperty("libfdx.test.autoWebHeadless", "true")
    systemProperty("libfdx.test.autoWebSoftware", software)
    systemProperty("libfdx.test.autoReportDirectory", rootProject.layout.buildDirectory.dir("visual-regression/$profile").get().asFile)
}

tasks.register<WebGraphicsValidation>("validate_web_visuals") {
    description = "Compares Chrome WebGL and WebGPU canvases using the system GPU."
    webVisuals("web")
}

tasks.register<WebGraphicsValidation>("validate_web_visuals_software") {
    description = "Compares Chrome WebGL and WebGPU canvases with explicit software graphics for hosted CI."
    webVisuals("web-software", software = true)
}

val sharedWebDirectory = layout.buildDirectory.dir("dist/web-shared/webapp")

tasks.register<WebGraphicsValidation>("validate_web_visuals_shared") {
    description = "Compares the shared-memory WebGPU canvas in Chrome using the system GPU."
    dependsOn("libfdx_web_tests_webgpu_shared_build")
    webDirectory.set(sharedWebDirectory)
    systemProperty("libfdx.test.autoGraphics", "webgpu")
    webVisuals("web-shared")
}

tasks.register<JavaExec>("validate_web_bootstrap") {
    group = "verification"
    description = "Checks web startup, delayed/failed downloads and disposal on WebGL/WebGPU."
    dependsOn("libfdx_web_tests_webgl_build")
    classpath = graphicsMatrixRunner
    mainClass.set("io.github.libfdx.tests.utils.runner.WebBootstrapRunner")
    workingDir(rootProject.projectDir)
    systemProperties(gradle.startParameter.systemPropertiesArgs.filterKeys { it.startsWith("libfdx.test.") })
    doFirst {
        val temporaryDirectory = layout.buildDirectory.dir("tmp/browser-runner").get().asFile
        temporaryDirectory.mkdirs()
        systemProperty("java.io.tmpdir", temporaryDirectory.absolutePath)
        systemProperty("libfdx.test.autoWebDirectory", tasks.named<io.github.libfdx.gradle.LibfdxRunWebTask>("libfdx_web_tests_webgl_run").get().webappDir.get().asFile.absolutePath)
    }
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("tests_web")
}

dependencies {
    implementation(project(":tests:core"))
    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
    implementation(project(":libfdx:backends:web"))
    implementation(project(":libfdx:extensions:audio:web"))
    implementation(project(":libfdx:framework:providers:graphics:gl:platform:web"))
    implementation(project(":libfdx:framework:providers:graphics:wgpu:platform:web"))
}

// Resolve only the native JAR so switching targets leaves the Java classpath intact.
fun webRuntime(name: String): FileCollection {
    val runtime = dependencies.variantOf(libs.jwebgpu.web) { classifier(name) }
    return configurations.detachedConfiguration(dependencies.create(runtime.get())).apply {
        isTransitive = false
        attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
    }
}

val standaloneWebGPU = webRuntime("wasm-standalone")
val sharedWebGPU = webRuntime("wasm-shared")

libfdx {
    assets(rootProject.layout.projectDirectory.dir("tests/assets"))

    web {
        mainClass.set("io.github.libfdx.tests.utils.webtestlauncher.WebTestLauncher")
        htmlTitle.set("libfdx Tests")
        canvasId.set("libfdx-canvas")
        htmlWidth.set(0)
        htmlHeight.set(0)

        target("tests_webgl") {
            buildDescription.set("Builds the tests with WebGL.")
            runDescription.set("Builds and serves the tests with WebGL.")
        }
        target("tests_webgpu") {
            defaultPath.set("/?graphics=webgpu")
            buildDescription.set("Builds the tests with WebGPU.")
            runDescription.set("Builds and serves the tests with WebGPU.")
        }
        target("tests_webgpu_shared") {
            defaultPath.set("/?graphics=webgpu")
            buildDescription.set("Builds the WebGPU tests with shared memory.")
            runDescription.set("Serves the WebGPU tests with shared memory.")
            replaceRuntime(standaloneWebGPU, sharedWebGPU, sharedWebDirectory)
        }
    }
}
