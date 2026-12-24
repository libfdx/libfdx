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
    fun `web uses a single compiler and ordinary web task names`() {
        val root = Files.createDirectories(Path.of("build/tmp/web-wiring").toAbsolutePath())
        val project = ProjectBuilder.builder()
            .withProjectDir(Files.createTempDirectory(root, "project-").toFile())
            .build() as ProjectInternal
        project.pluginManager.apply(LibfdxGradlePlugin::class.java)
        val extension = project.extensions.getByType(LibfdxExtension::class.java)
        extension.web { mainClass.set("example.WebMain") }
        project.evaluate()

        assertFalse(project.tasks.getByName(TeaVMPlugin.JS_TASK_NAME).enabled)
        assertFalse(project.tasks.getByName(TeaVMPlugin.JS_DEV_SERVER_TASK_NAME).enabled)
        assertTrue("libfdx_web_build" in project.tasks.names)
        assertTrue("libfdx_web_run" in project.tasks.names)
        assertFalse(project.tasks.names.any { it.startsWith("libfdx_web_js_") || it.startsWith("libfdx_web_wasm_") })
        val prepare = project.tasks.getByName("libfdx_web_prepare") as LibfdxWebAppTask
        assertTrue(prepare.webappDir.get().asFile.toPath() == project.projectDir.toPath().resolve("build/dist/web/webapp"))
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
        extension.web {
            mainClass.set("example.WebMain")
            target("webgl") {}
            target("webgpu") { defaultPath.set("/?graphics=webgpu") }
            target("shared") {
                replaceRuntime(standalone, shared, project.layout.buildDirectory.dir("shared"))
            }
        }
        project.evaluate()

        val base = project.tasks.getByName("libfdx_web_prepare_internal") as LibfdxWebAppTask
        val webgl = project.tasks.getByName("libfdx_web_webgl_build")
        val webgpu = project.tasks.getByName("libfdx_web_webgpu_build")
        assertTrue(base in webgl.taskDependencies.getDependencies(webgl))
        assertTrue(base in webgpu.taskDependencies.getDependencies(webgpu))
        val run = project.tasks.getByName("libfdx_web_webgpu_run") as LibfdxRunWebTask
        assertTrue(run.defaultPath.get() == "/?graphics=webgpu")
        assertFalse("libfdx_web_shared_compile" in project.tasks.names)
        val prepare = project.tasks.getByName("libfdx_web_shared_prepare") as LibfdxWebAppTask
        assertTrue(standalone.singleFile in base.runtimeClasspath)
        assertFalse(shared.singleFile in base.runtimeClasspath)
        assertTrue(shared.singleFile in prepare.runtimeClasspath)
        assertFalse(standalone.singleFile in prepare.runtimeClasspath)
    }

}
