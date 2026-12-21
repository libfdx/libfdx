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

}
