package io.github.libfdx.gradle

import org.gradle.api.Action
import org.gradle.api.Named
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty
import org.teavm.gradle.TeaVMPlugin
import org.teavm.gradle.api.OptimizationLevel
import org.teavm.gradle.api.SourceFilePolicy
import org.teavm.gradle.api.TeaVMConfiguration
import org.teavm.gradle.api.TeaVMExtension
import org.teavm.gradle.api.TeaVMJSConfiguration
import org.teavm.gradle.api.TeaVMWasmGCConfiguration
import javax.inject.Inject

open class LibfdxExtension @Inject constructor(
    private val objects: ObjectFactory,
    private val project: Project
) {
    internal val declaredTargets = linkedSetOf<LibfdxTarget>()
    private val teavm: TeaVMExtension by lazy {
        project.pluginManager.apply(TeaVMPlugin::class.java)
        // The upstream plugin registers all targets, even for a web-only build.
        project.tasks.named(TeaVMPlugin.C_TASK_NAME).configure {
            enabled = false
            group = null
        }
        project.extensions.getByType(TeaVMExtension::class.java)
    }

    val assets: ConfigurableFileCollection = project.files()
    internal var uiPreviewDeclared = false
    val uiPreview: LibfdxUiPreviewExtension = LibfdxUiPreviewExtension(project, objects)
    val bitmapFonts: NamedDomainObjectContainer<LibfdxBitmapFontExtension> =
        objects.domainObjectContainer(LibfdxBitmapFontExtension::class.java) { name ->
            objects.newInstance(LibfdxBitmapFontExtension::class.java, name)
        }
    val shaders: LibfdxShadersExtension =
        objects.newInstance(LibfdxShadersExtension::class.java, project, objects)

    val js: LibfdxJsExtension by lazy {
        objects.newInstance(LibfdxJsExtension::class.java, project, teavm.getJs())
    }

    val wasm: LibfdxWasmExtension by lazy {
        objects.newInstance(LibfdxWasmExtension::class.java, project, teavm.getWasmGC())
    }

    val desktopCPP: LibfdxDesktopCppExtension by lazy {
        objects.newInstance(LibfdxDesktopCppExtension::class.java, project, objects)
    }

    val desktopJvm: LibfdxDesktopJvmExtension by lazy {
        objects.newInstance(LibfdxDesktopJvmExtension::class.java, project, objects)
    }

    val android: LibfdxAndroidExtension by lazy {
        objects.newInstance(LibfdxAndroidExtension::class.java, objects)
    }

    fun assets(vararg paths: Any) {
        assets.from(*paths)
    }

    fun uiPreview(action: Action<in LibfdxUiPreviewExtension>) {
        uiPreviewDeclared = true
        action.execute(uiPreview)
    }

    fun bitmapFont(name: String, action: Action<in LibfdxBitmapFontExtension>) {
        bitmapFonts.create(name, action)
    }

    fun bitmapFonts(action: Action<in NamedDomainObjectContainer<LibfdxBitmapFontExtension>>) {
        action.execute(bitmapFonts)
    }

    fun shaders(action: Action<in LibfdxShadersExtension>) {
        action.execute(shaders)
    }

    fun js(action: Action<in LibfdxJsExtension>) {
        declaredTargets.add(LibfdxTarget.JS)
        action.execute(js)
    }

    fun wasm(action: Action<in LibfdxWasmExtension>) {
        declaredTargets.add(LibfdxTarget.WASM)
        action.execute(wasm)
    }

    fun desktopCPP(action: Action<in LibfdxDesktopCppExtension>) {
        declaredTargets.add(LibfdxTarget.DESKTOP_CPP)
        action.execute(desktopCPP)
    }

    fun desktopJvm(action: Action<in LibfdxDesktopJvmExtension>) {
        declaredTargets.add(LibfdxTarget.DESKTOP_JVM)
        action.execute(desktopJvm)
    }

    fun android(action: Action<in LibfdxAndroidExtension>) {
        declaredTargets.add(LibfdxTarget.ANDROID)
        action.execute(android)
    }

    internal fun isDeclared(target: LibfdxTarget): Boolean {
        return declaredTargets.contains(target)
    }
}

open class LibfdxAndroidExtension @Inject constructor(
    objects: ObjectFactory
) {
    val applicationId: Property<String> = objects.property(String::class.java)
    val adbExecutable: RegularFileProperty = objects.fileProperty()
    val variantName: Property<String> = objects.property(String::class.java).convention("debug")
    val forwardedStringSystemProperties: SetProperty<String> = objects.setProperty(String::class.java)
        .convention(emptySet())
    val forwardedStringSystemPropertyPrefixes: SetProperty<String> = objects.setProperty(String::class.java)
        .convention(emptySet())
    val forwardedBooleanSystemProperties: SetProperty<String> = objects.setProperty(String::class.java)
        .convention(emptySet())
    val targets: NamedDomainObjectContainer<LibfdxAndroidTargetExtension> =
        objects.domainObjectContainer(LibfdxAndroidTargetExtension::class.java) { name ->
            objects.newInstance(LibfdxAndroidTargetExtension::class.java, name, objects)
        }

    fun target(name: String, action: Action<in LibfdxAndroidTargetExtension>) {
        targets.create(name, action)
    }

    fun forwardStringSystemProperty(name: String) {
        forwardedStringSystemProperties.add(name)
    }

    fun forwardStringSystemPropertyPrefix(prefix: String) {
        forwardedStringSystemPropertyPrefixes.add(prefix)
    }

    fun forwardBooleanSystemProperty(name: String) {
        forwardedBooleanSystemProperties.add(name)
    }
}

open class LibfdxAndroidTargetExtension @Inject constructor(
    private val targetName: String,
    objects: ObjectFactory
) : Named {
    val displayName: Property<String> = objects.property(String::class.java).convention(targetName)
    val activity: Property<String> = objects.property(String::class.java)
    val runDescription: Property<String> = objects.property(String::class.java)

    override fun getName(): String {
        return targetName
    }
}

open class LibfdxDesktopJvmExtension @Inject constructor(
    project: Project,
    objects: ObjectFactory
) {
    val mainClass: Property<String> = objects.property(String::class.java)
    val outputDir: DirectoryProperty = objects.directoryProperty()
        .convention(project.layout.buildDirectory.dir("dist/desktop-jvm"))
    val workingDir: DirectoryProperty = objects.directoryProperty()
        .convention(project.rootProject.layout.projectDirectory)
    val javaLanguageVersion: Property<Int> = objects.property(Int::class.javaObjectType).convention(25)
    val enableNativeAccess: Property<Boolean> = objects.property(Boolean::class.java).convention(true)
    val minHeapSize: Property<String> = objects.property(String::class.java)
    val maxHeapSize: Property<String> = objects.property(String::class.java)
    val runtimeClasspath: ConfigurableFileCollection = project.files()
    val launchPropertiesResourceName: Property<String> = objects.property(String::class.java)
        .convention("libfdx-desktop-launch.properties")
    val jvmArgs: ListProperty<String> = objects.listProperty(String::class.java)
        .convention(listOf("-Dorg.lwjgl.system.stackSize=1024"))
    val systemProperties: MapProperty<String, String> = objects.mapProperty(String::class.java, String::class.java)
        .convention(emptyMap())
    val defaultSystemProperties: MapProperty<String, String> =
        objects.mapProperty(String::class.java, String::class.java).convention(emptyMap())
    val launchProperties: MapProperty<String, String> = objects.mapProperty(String::class.java, String::class.java)
        .convention(emptyMap())
    val forwardedSystemProperties: SetProperty<String> = objects.setProperty(String::class.java)
        .convention(emptySet())
    val forwardedSystemPropertyPrefixes: SetProperty<String> = objects.setProperty(String::class.java)
        .convention(emptySet())
    val targets: NamedDomainObjectContainer<LibfdxDesktopJvmTargetExtension> =
        objects.domainObjectContainer(LibfdxDesktopJvmTargetExtension::class.java) { name ->
            objects.newInstance(LibfdxDesktopJvmTargetExtension::class.java, name, project, objects)
        }

    fun target(name: String, action: Action<in LibfdxDesktopJvmTargetExtension>) {
        targets.create(name, action)
    }

    fun jvmArg(value: String) {
        jvmArgs.add(value)
    }

    fun runtimeClasspath(vararg paths: Any) {
        runtimeClasspath.from(*paths)
    }

    fun systemProperty(name: String, value: String) {
        systemProperties.put(name, value)
    }

    fun defaultSystemProperty(name: String, value: String) {
        defaultSystemProperties.put(name, value)
    }

    fun launchProperty(name: String, value: String) {
        launchProperties.put(name, value)
    }

    fun forwardSystemProperty(name: String) {
        forwardedSystemProperties.add(name)
    }

    fun forwardSystemPropertyPrefix(prefix: String) {
        forwardedSystemPropertyPrefixes.add(prefix)
    }
}

open class LibfdxDesktopJvmTargetExtension @Inject constructor(
    private val targetName: String,
    project: Project,
    objects: ObjectFactory
) : Named {
    val displayName: Property<String> = objects.property(String::class.java).convention(targetName)
    val mainClass: Property<String> = objects.property(String::class.java)
    val runtimeClasspath: ConfigurableFileCollection = project.files()
    val buildDescription: Property<String> = objects.property(String::class.java)
    val runDescription: Property<String> = objects.property(String::class.java)
    val systemProperties: MapProperty<String, String> = objects.mapProperty(String::class.java, String::class.java)
        .convention(emptyMap())
    val defaultSystemProperties: MapProperty<String, String> =
        objects.mapProperty(String::class.java, String::class.java).convention(emptyMap())
    val launchProperties: MapProperty<String, String> = objects.mapProperty(String::class.java, String::class.java)
        .convention(emptyMap())
    val forwardedSystemProperties: SetProperty<String> = objects.setProperty(String::class.java)
        .convention(emptySet())
    val forwardedSystemPropertyPrefixes: SetProperty<String> = objects.setProperty(String::class.java)
        .convention(emptySet())

    override fun getName(): String {
        return targetName
    }

    fun runtimeClasspath(vararg paths: Any) {
        runtimeClasspath.from(*paths)
    }

    fun systemProperty(name: String, value: String) {
        systemProperties.put(name, value)
    }

    fun defaultSystemProperty(name: String, value: String) {
        defaultSystemProperties.put(name, value)
    }

    fun launchProperty(name: String, value: String) {
        launchProperties.put(name, value)
    }

    fun forwardSystemProperty(name: String) {
        forwardedSystemProperties.add(name)
    }

    fun forwardSystemPropertyPrefix(prefix: String) {
        forwardedSystemPropertyPrefixes.add(prefix)
    }
}

open class LibfdxShadersExtension @Inject constructor(
    project: Project,
    objects: ObjectFactory
) {
    val sourceDir: DirectoryProperty = objects.directoryProperty()
        .convention(project.layout.projectDirectory.dir("src/main/fdx-shaders"))
    val defaultProfile: Property<String> = objects.property(String::class.java)
        .convention("webgpu")
    val reportFile: RegularFileProperty = objects.fileProperty()
        .convention(project.layout.buildDirectory.file("reports/libfdx/shaders/validation.md"))
}

open class LibfdxBitmapFontExtension @Inject constructor(
    private val fontName: String,
    objects: ObjectFactory
) : Named {
    val sourceFile: RegularFileProperty = objects.fileProperty()
    val outputDir: DirectoryProperty = objects.directoryProperty()
    val assetPath: Property<String> = objects.property(String::class.java)
        .convention(DEFAULT_BITMAP_FONT_ASSET_PATH)
    val size: Property<Int> = objects.property(Int::class.javaObjectType).convention(24)
    val padding: Property<Int> = objects.property(Int::class.javaObjectType).convention(2)
    val maxTextureSize: Property<Int> = objects.property(Int::class.javaObjectType).convention(512)
    val characters: Property<String> = objects.property(String::class.java)
        .convention(defaultCharacters())

    override fun getName(): String {
        return fontName
    }

    private fun defaultCharacters(): String {
        val builder = StringBuilder()
        for(code in 32..126) {
            builder.append(code.toChar())
        }
        return builder.toString()
    }
}

@Suppress("UNCHECKED_CAST")
open class LibfdxTargetExtension internal constructor(
    internal val teavmConfig: TeaVMConfiguration
) {
    val outputDir: DirectoryProperty
        get() = teavmConfig.outputDir

    val mainClass: Property<String>
        get() = teavmConfig.mainClass as Property<String>

    val relativePathInOutputDir: Property<String>
        get() = teavmConfig.relativePathInOutputDir as Property<String>

    val optimization: Property<OptimizationLevel>
        get() = teavmConfig.optimization as Property<OptimizationLevel>

    val debugInformation: Property<Boolean>
        get() = teavmConfig.debugInformation as Property<Boolean>

    val fastGlobalAnalysis: Property<Boolean>
        get() = teavmConfig.fastGlobalAnalysis as Property<Boolean>

    val outOfProcess: Property<Boolean>
        get() = teavmConfig.outOfProcess as Property<Boolean>

    val processMemory: Property<Int>
        get() = teavmConfig.processMemory as Property<Int>

    internal fun outputSubDir(): Provider<Directory> {
        return outputDir.flatMap { output ->
            relativePathInOutputDir.map { relativePath ->
                output.dir(relativePath)
            }
        }
    }
}

open class LibfdxWebExtension @Inject constructor(
    private val objects: ObjectFactory,
    project: Project,
    teavmConfig: TeaVMConfiguration
) : LibfdxTargetExtension(teavmConfig) {
    val asyncEnabled: Property<Boolean> = teavmConfig.asyncEnabled.convention(true)
    open val entryPointName: Property<String> = objects.property(String::class.java).convention("main")
    val mainClassArgs: Property<String> = objects.property(String::class.java).convention("")
    val htmlTitle: Property<String> = objects.property(String::class.java).convention("libfdx")
    val htmlWidth: Property<Int> = objects.property(Int::class.javaObjectType).convention(640)
    val htmlHeight: Property<Int> = objects.property(Int::class.javaObjectType).convention(480)
    val canvasId: Property<String> = objects.property(String::class.java).convention("libfdx-canvas")
    val serverPort: Property<Int> = objects.property(Int::class.javaObjectType)
        .convention(project.providers.gradleProperty("libfdx.web.port").map(String::toInt).orElse(8080))
    val targets: NamedDomainObjectContainer<LibfdxWebTargetExtension> =
        objects.domainObjectContainer(LibfdxWebTargetExtension::class.java) { name ->
            objects.newInstance(LibfdxWebTargetExtension::class.java, name, objects)
        }

    fun target(name: String, action: Action<in LibfdxWebTargetExtension>) {
        targets.create(name, action)
    }

    internal fun webappDir(): Provider<Directory> {
        return outputSubDir()
    }
}

open class LibfdxWebTargetExtension @Inject constructor(
    private val targetName: String,
    objects: ObjectFactory
) : Named {
    val defaultPath: Property<String> = objects.property(String::class.java).convention("/")
    val buildDescription: Property<String> = objects.property(String::class.java)
    val runDescription: Property<String> = objects.property(String::class.java)

    internal var runtime: WebRuntimeVariant? = null
        private set

    /** Build this target with a different native runtime without changing the other targets. */
    fun replaceRuntime(original: FileCollection, selected: FileCollection, output: Provider<Directory>) {
        runtime = WebRuntimeVariant(original, selected, output)
    }

    override fun getName(): String {
        return targetName
    }
}

@Suppress("UNCHECKED_CAST")
open class LibfdxJsExtension @Inject constructor(
    objects: ObjectFactory,
    project: Project,
    private val jsConfig: TeaVMJSConfiguration
) : LibfdxWebExtension(objects, project, jsConfig) {
    init {
        outputDir.convention(project.layout.buildDirectory.dir("dist/web-js"))
        relativePathInOutputDir.convention("webapp")
        targetFileName.convention("app.js")
        optimization.convention(OptimizationLevel.BALANCED)
        debugInformation.convention(false)
        fastGlobalAnalysis.convention(false)
        outOfProcess.convention(false)
        processMemory.convention(512)
        obfuscated.convention(true)
        strict.convention(false)
        sourceMap.convention(false)
        sourceFilePolicy.convention(SourceFilePolicy.LINK_LOCAL_FILES)
    }

    override val entryPointName: Property<String>
        get() = jsConfig.entryPointName as Property<String>

    val targetFileName: Property<String>
        get() = jsConfig.targetFileName as Property<String>

    val obfuscated: Property<Boolean>
        get() = jsConfig.obfuscated as Property<Boolean>

    val strict: Property<Boolean>
        get() = jsConfig.strict as Property<Boolean>

    val sourceMap: Property<Boolean>
        get() = jsConfig.sourceMap as Property<Boolean>

    val sourceFilePolicy: Property<SourceFilePolicy>
        get() = jsConfig.sourceFilePolicy as Property<SourceFilePolicy>
}

@Suppress("UNCHECKED_CAST")
open class LibfdxWasmExtension @Inject constructor(
    objects: ObjectFactory,
    project: Project,
    private val wasmConfig: TeaVMWasmGCConfiguration
) : LibfdxWebExtension(objects, project, wasmConfig) {
    init {
        outputDir.convention(project.layout.buildDirectory.dir("dist/web-wasm"))
        relativePathInOutputDir.convention("webapp")
        targetFileName.convention("app.wasm")
        optimization.convention(OptimizationLevel.AGGRESSIVE)
        debugInformation.convention(false)
        fastGlobalAnalysis.convention(false)
        outOfProcess.convention(false)
        processMemory.convention(512)
        obfuscated.convention(true)
        strict.convention(false)
        copyRuntime.convention(true)
        modularRuntime.convention(false)
        sourceMap.convention(false)
        sourceFilePolicy.convention(SourceFilePolicy.LINK_LOCAL_FILES)
    }

    val targetFileName: Property<String>
        get() = wasmConfig.targetFileName as Property<String>

    val obfuscated: Property<Boolean>
        get() = wasmConfig.obfuscated as Property<Boolean>

    val strict: Property<Boolean>
        get() = wasmConfig.strict as Property<Boolean>

    val copyRuntime: Property<Boolean>
        get() = wasmConfig.copyRuntime as Property<Boolean>

    val modularRuntime: Property<Boolean>
        get() = wasmConfig.modularRuntime as Property<Boolean>

    val sourceMap: Property<Boolean>
        get() = wasmConfig.sourceMap as Property<Boolean>

    val sourceFilePolicy: Property<SourceFilePolicy>
        get() = wasmConfig.sourceFilePolicy as Property<SourceFilePolicy>
}

internal enum class LibfdxTarget {
    JS,
    WASM,
    DESKTOP_JVM,
    ANDROID,
    DESKTOP_CPP
}
