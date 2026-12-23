package io.github.libfdx.gradle

import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register

/** A second distribution of the same application, with its own native dependency selection. */
internal class WebRuntimeVariant(
    private val original: FileCollection,
    private val selected: FileCollection,
    private val output: Provider<Directory>
) {
    fun register(
        project: Project,
        name: String,
        source: TaskProvider<LibfdxWebAppTask>
    ): TaskProvider<LibfdxWebAppTask> {
        val copy = project.tasks.register<Sync>(name + "_application") {
            from(source.flatMap { it.webappDir }) {
                val file = source.get().targetFileName.get()
                include(file, "$file-runtime.js", "$file.map")
            }
            into(output)
        }
        return project.tasks.register<LibfdxWebAppTask>(name + "_prepare") {
            dependsOn(copy)
            val app = source.get()
            webappDir.set(output)
            title.set(app.title)
            width.set(app.width)
            height.set(app.height)
            canvasId.set(app.canvasId)
            entryPointName.set(app.entryPointName)
            mainClassArgs.set(app.mainClassArgs)
            targetFileName.set(app.targetFileName)
            wasm.set(app.wasm)
            assets.from(app.assets)
            toolClasspath.from(app.toolClasspath)
            runtimeClasspath.from(app.runtimeClasspath.minus(original), selected)
        }
    }
}
