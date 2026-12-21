package io.github.libfdx.gradle

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.gradle.process.ExecOperations
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.CountDownLatch
import java.util.zip.ZipInputStream
import javax.inject.Inject

internal fun androidStartCommand(
    adbExecutable: String,
    applicationId: String,
    activity: String,
    stringExtras: Map<String, String>,
    booleanExtras: Map<String, String>
): List<String> {
    val command = mutableListOf(
        adbExecutable,
        "shell",
        "am",
        "start",
        "-n",
        "$applicationId/$activity"
    )
    stringExtras.forEach { (name, value) ->
        command.add("--es")
        command.add(name)
        command.add(value)
    }
    booleanExtras.forEach { (name, value) ->
        command.add("--ez")
        command.add(name)
        command.add(value)
    }
    return command
}

@DisableCachingByDefault(because = "Installs and launches an Android application on a connected device")
abstract class LibfdxAndroidRunTask @Inject constructor(
    private val execOperations: ExecOperations
) : DefaultTask() {
    @get:Internal
    abstract val adbExecutable: RegularFileProperty

    @get:Input
    abstract val applicationId: Property<String>

    @get:Input
    abstract val activity: Property<String>

    @get:Input
    abstract val stringExtras: MapProperty<String, String>

    @get:Input
    abstract val booleanExtras: MapProperty<String, String>

    @TaskAction
    fun launch() {
        val command = androidStartCommand(
            adbExecutable.get().asFile.absolutePath,
            applicationId.get(),
            activity.get(),
            stringExtras.get(),
            booleanExtras.get()
        )
        execOperations.exec {
            commandLine(command)
        }.assertNormalExitValue()
    }
}

abstract class LibfdxBitmapFontTask @Inject constructor(
    private val execOperations: ExecOperations
) : DefaultTask() {
    @get:Input
    abstract val fontName: Property<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceFile: RegularFileProperty

    @get:Input
    abstract val assetPath: Property<String>

    @get:Input
    abstract val size: Property<Int>

    @get:Input
    abstract val padding: Property<Int>

    @get:Input
    abstract val maxTextureSize: Property<Int>

    @get:Input
    abstract val characters: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Classpath
    abstract val toolClasspath: ConfigurableFileCollection

    @TaskAction
    fun generate() {
        val request = LibfdxToolRequest().apply {
            value("sourceFile", sourceFile.get().asFile.toPath())
            value("outputDirectory", outputDir.get().asFile.toPath())
            value("name", fontName.get())
            value("assetPath", assetPath.get())
            value("size", size.get())
            value("padding", padding.get())
            value("maxTextureSize", maxTextureSize.get())
            value("characters", characters.get())
        }.write(File(temporaryDir, "bitmap-font.properties"))
        executeLibfdxTool(execOperations, toolClasspath, BITMAP_FONT_TOOL_CLASS, request)
    }
}

abstract class LibfdxWebAppTask @Inject constructor(
    private val execOperations: ExecOperations
) : DefaultTask() {
    @get:OutputDirectory
    abstract val webappDir: DirectoryProperty

    @get:Input
    abstract val title: Property<String>

    @get:Input
    abstract val width: Property<Int>

    @get:Input
    abstract val height: Property<Int>

    @get:Input
    abstract val canvasId: Property<String>

    @get:Input
    abstract val entryPointName: Property<String>

    @get:Input
    abstract val mainClassArgs: Property<String>

    @get:Input
    abstract val targetFileName: Property<String>

    @get:Input
    abstract val wasm: Property<Boolean>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val assets: ConfigurableFileCollection

    @get:Classpath
    abstract val runtimeClasspath: ConfigurableFileCollection

    @get:Classpath
    abstract val toolClasspath: ConfigurableFileCollection

    @TaskAction
    fun writeWebApp() {
        val request = LibfdxToolRequest().apply {
            value("webappDirectory", webappDir.get().asFile.toPath())
            value("title", title.get())
            value("width", width.get())
            value("height", height.get())
            value("canvasId", canvasId.get())
            value("entryPointName", entryPointName.get())
            value("mainClassArgs", mainClassArgs.get())
            value("targetFileName", targetFileName.get())
            value("wasm", wasm.get())
            paths("assets", assets.files.map(File::toPath))
            paths("runtimeClasspath", runtimeClasspath.files.map(File::toPath))
        }.write(File(temporaryDir, "web-app.properties"))
        executeLibfdxTool(execOperations, toolClasspath, WEB_APP_TOOL_CLASS, request)
    }
}

abstract class LibfdxValidateShadersTask @Inject constructor(
    private val execOperations: ExecOperations
) : DefaultTask() {
    @get:Internal
    abstract val sourceDir: DirectoryProperty

    @get:Input
    val sourceDirPath: String
        get() = sourceDir.get().asFile.absolutePath

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val shaderSources: ConfigurableFileCollection

    @get:Input
    abstract val defaultProfile: Property<String>

    @get:OutputFile
    abstract val reportFile: RegularFileProperty

    @get:Classpath
    abstract val toolClasspath: ConfigurableFileCollection

    @TaskAction
    fun validate() {
        val request = LibfdxToolRequest().apply {
            value("sourceDirectory", sourceDir.get().asFile.toPath())
            value("defaultProfile", defaultProfile.get())
            value("reportFile", reportFile.get().asFile.toPath())
        }.write(File(temporaryDir, "shader-validation.properties"))
        executeLibfdxTool(execOperations, toolClasspath, SHADER_VALIDATION_TOOL_CLASS, request)
    }
}

@DisableCachingByDefault(because = "Starts a blocking local HTTP server")
abstract class LibfdxRunWebTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val webappDir: DirectoryProperty

    @get:Input
    abstract val port: Property<Int>

    @get:Input
    abstract val defaultPath: Property<String>

    @TaskAction
    fun run() {
        val root = webappDir.get().asFile.canonicalFile
        val server = HttpServer.create(InetSocketAddress(port.get()), 0)
        server.createContext("/") { exchange ->
            serve(root, exchange)
        }
        server.executor = null
        val shutdownHook = Thread {
            server.stop(0)
        }
        Runtime.getRuntime().addShutdownHook(shutdownHook)
        try {
            server.start()
            logger.lifecycle("Serving ${root.absolutePath} at http://localhost:${port.get()}${normalizedDefaultPath()}")
            CountDownLatch(1).await()
        }
        finally {
            server.stop(0)
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook)
            }
            catch(_: IllegalStateException) {
            }
        }
    }

    private fun normalizedDefaultPath(): String {
        val path = defaultPath.get().ifBlank { "/" }
        return if(path.startsWith("/")) path else "/$path"
    }

    private fun serve(root: File, exchange: HttpExchange) {
        serveWebFile(root, exchange)
    }

}

private fun deleteDirectory(path: File) {
    if(!path.exists()) {
        return
    }
    path.walkBottomUp().forEach { file ->
        if(!file.delete() && file.exists()) {
            throw IllegalStateException("Could not delete ${file.absolutePath}")
        }
    }
}

private fun copyDirectoryContents(sourceRoot: File, outputRoot: File) {
    val normalizedSourceRoot = sourceRoot.canonicalFile.toPath()
    val normalizedOutputRoot = outputRoot.canonicalFile.toPath()
    sourceRoot.walkTopDown()
        .filter { it.isFile }
        .forEach { source ->
            val relative = normalizedSourceRoot.relativize(source.canonicalFile.toPath())
            val output = normalizedOutputRoot.resolve(relative).normalize()
            if(!output.startsWith(normalizedOutputRoot)) {
                throw IllegalStateException("Refusing to copy asset outside output directory: ${source.absolutePath}")
            }
            Files.createDirectories(output.parent)
            Files.copy(source.toPath(), output, StandardCopyOption.REPLACE_EXISTING)
        }
}

internal fun copyAssetRoots(assetRoots: Iterable<File>, outputRoot: File) {
    deleteDirectory(outputRoot)
    Files.createDirectories(outputRoot.toPath())
    assetRoots.forEach { asset ->
        when {
            asset.isDirectory -> copyDirectoryContents(asset, outputRoot)
            asset.isFile -> {
                val output = File(outputRoot, asset.name)
                Files.copy(asset.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}

private const val SHARED_ASSET_PREFIX = "libfdx-assets/"

internal fun copySharedAssetResources(classpathEntries: Iterable<File>, outputRoot: File) {
    val normalizedOutputRoot = outputRoot.canonicalFile.toPath()
    Files.createDirectories(normalizedOutputRoot)
    classpathEntries.forEach { entry ->
        when {
            entry.isDirectory -> {
                val sharedRoot = File(entry, SHARED_ASSET_PREFIX).canonicalFile
                if(sharedRoot.isDirectory) {
                    sharedRoot.walkTopDown()
                        .filter(File::isFile)
                        .forEach { source ->
                            val relative = sharedRoot.toPath().relativize(source.canonicalFile.toPath())
                            val output = normalizedOutputRoot.resolve(SHARED_ASSET_PREFIX)
                                .resolve(relative)
                                .normalize()
                            require(output.startsWith(normalizedOutputRoot)) {
                                "Refusing to copy shared asset outside output directory: ${source.absolutePath}"
                            }
                            if(!Files.exists(output)) {
                                Files.createDirectories(output.parent)
                                Files.copy(source.toPath(), output)
                            }
                        }
                }
            }
            entry.isFile && entry.extension.equals("jar", ignoreCase = true) -> {
                ZipInputStream(Files.newInputStream(entry.toPath())).use { input ->
                    while(true) {
                        val zipEntry = input.nextEntry ?: break
                        val resourcePath = zipEntry.name.replace('\\', '/')
                        if(!zipEntry.isDirectory && resourcePath.startsWith(SHARED_ASSET_PREFIX)) {
                            require(resourcePath.split('/').none { segment ->
                                segment.isEmpty() || segment == "." || segment == ".."
                            }) {
                                "Invalid shared asset path: ${entry.absolutePath}!/${zipEntry.name}"
                            }
                            val output = normalizedOutputRoot.resolve(resourcePath).normalize()
                            require(output.startsWith(normalizedOutputRoot)) {
                                "Refusing to copy shared asset outside output directory: " +
                                    "${entry.absolutePath}!/${zipEntry.name}"
                            }
                            if(!Files.exists(output)) {
                                Files.createDirectories(output.parent)
                                Files.copy(input, output)
                            }
                        }
                        input.closeEntry()
                    }
                }
            }
        }
    }
}
