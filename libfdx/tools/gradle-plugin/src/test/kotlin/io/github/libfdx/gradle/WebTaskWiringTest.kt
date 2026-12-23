package io.github.libfdx.gradle

import org.gradle.api.internal.project.ProjectInternal
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.teavm.gradle.TeaVMPlugin
import java.nio.file.Files
import java.nio.file.Path

class WebTaskWiringTest {
    @Test
    fun `web targets enable only JavaScript and Wasm generation`() {
        val root = Files.createDirectories(Path.of("build/tmp/web-wiring").toAbsolutePath())
        val project = ProjectBuilder.builder()
            .withProjectDir(Files.createTempDirectory(root, "project-").toFile())
            .build() as ProjectInternal
        project.pluginManager.apply(LibfdxGradlePlugin::class.java)
        val extension = project.extensions.getByType(LibfdxExtension::class.java)
        extension.js { mainClass.set("example.JsMain") }
        extension.wasm { mainClass.set("example.WasmMain") }
        project.evaluate()

        assertTrue(project.tasks.getByName(TeaVMPlugin.JS_TASK_NAME).enabled)
        assertTrue(project.tasks.getByName(TeaVMPlugin.WASM_GC_TASK_NAME).enabled)
        assertFalse(project.tasks.getByName(TeaVMPlugin.C_TASK_NAME).enabled)
    }

    @Test
    fun `web variants share the compiled game and package separate native dependencies`() {
        val root = Files.createDirectories(Path.of("build/tmp/web-wiring").toAbsolutePath())
        val project = ProjectBuilder.builder()
            .withProjectDir(Files.createTempDirectory(root, "variants-").toFile())
            .build() as ProjectInternal
        project.pluginManager.apply(LibfdxGradlePlugin::class.java)
        val standalone = project.files("wasm-standalone.jar")
        val shared = project.files("wasm-shared.jar")
        project.dependencies.add("runtimeOnly", standalone)
        val extension = project.extensions.getByType(LibfdxExtension::class.java)
        extension.wasm {
            mainClass.set("example.WasmMain")
            target("shared") {
                replaceRuntime(standalone, shared, project.layout.buildDirectory.dir("shared"))
            }
        }
        project.evaluate()

        val base = project.tasks.getByName("libfdx_web_wasm_prepare_internal") as LibfdxWebAppTask
        assertFalse("libfdx_web_wasm_shared_compile" in project.tasks.names)
        val prepare = project.tasks.getByName("libfdx_web_wasm_shared_prepare") as LibfdxWebAppTask
        assertTrue(standalone.singleFile in base.runtimeClasspath)
        assertFalse(shared.singleFile in base.runtimeClasspath)
        assertTrue(shared.singleFile in prepare.runtimeClasspath)
        assertFalse(standalone.singleFile in prepare.runtimeClasspath)
    }

}
