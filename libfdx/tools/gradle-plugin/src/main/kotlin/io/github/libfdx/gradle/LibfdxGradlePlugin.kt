package io.github.libfdx.gradle

import org.gradle.api.artifacts.Configuration
import org.gradle.api.attributes.Bundling
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.file.FileCollection
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.JavaExec
import org.gradle.jvm.tasks.Jar
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.teavm.gradle.TeaVMPlugin

internal fun prioritizedDesktopJvmClasspath(
    targetRuntimeClasspath: FileCollection,
    applicationRuntimeClasspath: FileCollection
): FileCollection = targetRuntimeClasspath + applicationRuntimeClasspath

private data class LibfdxToolClasspaths(
    val bitmapFont: Configuration,
    val shader: Configuration,
    val web: Configuration,
    val desktopCpp: Configuration
)

class LibfdxGradlePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val androidApplicationProject = project.pluginManager.hasPlugin(ANDROID_APPLICATION_PLUGIN_ID)
        if(!androidApplicationProject) {
            project.pluginManager.apply(JavaPlugin::class.java)
            hideTeaVMTasks(project)
        }
        val extension = project.extensions.create<LibfdxExtension>(
            "libfdx",
            project
        )
        if(androidApplicationProject) {
            project.afterEvaluate {
                if(extension.isDeclared(LibfdxTarget.ANDROID)) {
                    registerAndroidTasks(project, extension)
                }
            }
            return
        }

        val toolClasspaths = createToolClasspaths(project)

        project.afterEvaluate {
            if(extension.isDeclared(LibfdxTarget.ANDROID)) {
                throw GradleException(
                    "The libfdx android target requires com.android.application to be applied before io.github.libfdx."
                )
            }
            registerBitmapFontTasks(project, extension, toolClasspaths.bitmapFont)
            registerShaderTasks(project, extension, toolClasspaths.shader)
            if(extension.isDeclared(LibfdxTarget.JS) || extension.isDeclared(LibfdxTarget.WASM)) {
                configureWebAssets(project, extension)
            }
            registerTasks(project, extension, toolClasspaths)
            if (extension.uiPreviewDeclared) {
                val previewClasspath = createToolClasspath(project, "libfdxUiPreviewToolClasspath",
                    ":libfdx:tools:ui-preview", "tools_ui_preview")
                registerUiPreviewTasks(project, extension, previewClasspath)
            }
        }
    }

    private fun createToolClasspaths(project: Project): LibfdxToolClasspaths {
        return LibfdxToolClasspaths(
            createToolClasspath(
                project,
                "libfdxBitmapFontToolClasspath",
                ":libfdx:tools:font",
                "tools_font"
            ),
            createToolClasspath(
                project,
                "libfdxShaderToolClasspath",
                ":libfdx:tools:shader",
                "tools_shader"
            ),
            createToolClasspath(
                project,
                "libfdxWebToolClasspath",
                ":libfdx:backends:web",
                "backend_web"
            ),
            createToolClasspath(
                project,
                "libfdxDesktopCppToolClasspath",
                ":libfdx:backends:desktop_cpp",
                "backend_desktop_cpp"
            )
        )
    }

    private fun createToolClasspath(
        project: Project,
        configurationName: String,
        localProjectPath: String,
        artifactId: String
    ): Configuration {
        val configuration = project.configurations.create(configurationName) {
            description = "Runtime classpath for the libFDX $artifactId build tool."
            isCanBeConsumed = false
            isCanBeResolved = true
            attributes {
                attribute(
                    Usage.USAGE_ATTRIBUTE,
                    project.objects.named(Usage::class.java, Usage.JAVA_RUNTIME)
                )
                attribute(
                    Category.CATEGORY_ATTRIBUTE,
                    project.objects.named(Category::class.java, Category.LIBRARY)
                )
                attribute(
                    LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE,
                    project.objects.named(LibraryElements::class.java, LibraryElements.JAR)
                )
                attribute(
                    Bundling.BUNDLING_ATTRIBUTE,
                    project.objects.named(Bundling::class.java, Bundling.EXTERNAL)
                )
            }
        }
        val localProject = project.rootProject.findProject(localProjectPath)
        if(localProject != null) {
            project.dependencies.add(
                configurationName,
                project.dependencies.project(mapOf("path" to localProject.path))
            )
        }
        else {
            configuration.defaultDependencies {
                val version = project.providers.gradleProperty(TOOLING_VERSION_PROPERTY)
                    .orNull
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
                    ?: LibfdxGradlePlugin::class.java.`package`.implementationVersion
                    ?: throw GradleException(
                        "Cannot determine the libFDX tooling version. "
                                + "Set -P$TOOLING_VERSION_PROPERTY=<version> when using an unpackaged plugin."
                    )
                add(project.dependencies.create("$LIBFDX_GROUP:$artifactId:$version"))
            }
        }
        return configuration
    }

    private fun configureWebAssets(project: Project, extension: LibfdxExtension) {
        // Resolve after generated asset dependencies run, including on a clean build.
        val entries = project.provider {
            val assets = collectLibfdxWebAssets(extension.assets.files)
            buildMap {
                put(WEB_ASSET_COUNT_PROPERTY, assets.size.toString())
                assets.forEachIndexed { index, entry ->
                    put("$WEB_ASSET_ENTRY_PROPERTY_PREFIX$index.path", entry.path)
                    put("$WEB_ASSET_ENTRY_PROPERTY_PREFIX$index.size", entry.size.toString())
                }
            }
        }
        if(extension.isDeclared(LibfdxTarget.JS)) {
            extension.js.teavmConfig.properties.putAll(entries)
            project.tasks.named(TeaVMPlugin.JS_TASK_NAME).configure {
                dependsOn(extension.assets)
                inputs.files(extension.assets).withPropertyName("libfdxAssets").withPathSensitivity(org.gradle.api.tasks.PathSensitivity.RELATIVE)
            }
        }
        if(extension.isDeclared(LibfdxTarget.WASM)) {
            extension.wasm.teavmConfig.properties.putAll(entries)
            project.tasks.named(TeaVMPlugin.WASM_GC_TASK_NAME).configure {
                dependsOn(extension.assets)
                inputs.files(extension.assets).withPropertyName("libfdxAssets").withPathSensitivity(org.gradle.api.tasks.PathSensitivity.RELATIVE)
            }
        }
    }

    private fun registerTasks(
        project: Project,
        extension: LibfdxExtension,
        toolClasspaths: LibfdxToolClasspaths
    ) {
        if(extension.isDeclared(LibfdxTarget.JS)) {
            registerJsTasks(project, extension, toolClasspaths.web)
        }
        if(extension.isDeclared(LibfdxTarget.WASM)) {
            registerWasmTasks(project, extension, toolClasspaths.web)
        }
        if(extension.isDeclared(LibfdxTarget.DESKTOP_JVM)) {
            registerDesktopJvmTasks(project, extension)
        }
        if(extension.isDeclared(LibfdxTarget.DESKTOP_CPP)) {
            registerDesktopCppTasks(project, extension, toolClasspaths.desktopCpp)
        }
    }

    private fun registerBitmapFontTasks(
        project: Project,
        extension: LibfdxExtension,
        toolClasspath: FileCollection
    ) {
        val fontTasks = mutableListOf<TaskProvider<LibfdxBitmapFontTask>>()
        extension.bitmapFonts.forEach { bitmapFont ->
            val safeName = safeTaskName(bitmapFont.name)
            val defaultOutput = project.layout.buildDirectory.dir("generated/libfdx/bitmap-fonts/$safeName")
            fontTasks.add(project.tasks.register<LibfdxBitmapFontTask>("libfdx_bitmap_font_$safeName") {
                group = TASK_GROUP
                description = "Generate the '${bitmapFont.name}' libfdx bitmap font."
                fontName.set(bitmapFont.name)
                sourceFile.set(bitmapFont.sourceFile)
                assetPath.set(bitmapFont.assetPath)
                size.set(bitmapFont.size)
                padding.set(bitmapFont.padding)
                maxTextureSize.set(bitmapFont.maxTextureSize)
                characters.set(bitmapFont.characters)
                outputDir.set(bitmapFont.outputDir.orElse(defaultOutput))
                this.toolClasspath.from(toolClasspath)
            })
        }
        project.tasks.register("libfdx_generate_bitmap_fonts") {
            description = "Generate configured libfdx bitmap fonts."
            dependsOn(fontTasks)
        }
    }

    private fun registerShaderTasks( // TODO check if we need shader validation tasks
        project: Project,
        extension: LibfdxExtension,
        toolClasspath: FileCollection
    ) {
        val validate = project.tasks.register<LibfdxValidateShadersTask>("libfdx_validate_shaders") {
            group = TASK_GROUP
            description = "Validate libfdx WGSL shader profiles under src/main/fdx-shaders."
            sourceDir.set(extension.shaders.sourceDir)
            shaderSources.from(extension.shaders.sourceDir)
            defaultProfile.set(extension.shaders.defaultProfile)
            reportFile.set(extension.shaders.reportFile)
            this.toolClasspath.from(toolClasspath)
        }
        project.tasks.named("check").configure {
            dependsOn(validate)
        }
    }

    private fun registerJsTasks(
        project: Project,
        extension: LibfdxExtension,
        toolClasspath: FileCollection
    ) {
        val runtimeClasspath = project.extensions.getByType<SourceSetContainer>().getByName("main").runtimeClasspath
        val runtimeFdxWeb = project.takeIf { usesLocalLibfdxRuntime(it) }
            ?.rootProject
            ?.findProject(":libfdx:framework:fdx:platform:web")
        val runtimeFdxWebResources = runtimeFdxWeb?.tasks?.matching { it.name == "generate_runtime_fdx_web_native" }
        val runtimeFdxWebResourcesDir = runtimeFdxWeb?.layout?.buildDirectory?.dir("generated/resources/runtimeFdxWeb")
        val hasTargets = extension.js.targets.isNotEmpty()
        val prepare = project.tasks.register<LibfdxWebAppTask>(
            internalTaskName("libfdx_web_js_prepare", hasTargets)
        ) {
            group = if(hasTargets) null else TASK_GROUP
            description = "Generate the libfdx Web JavaScript web application shell."
            dependsOn(project.tasks.named(TeaVMPlugin.JS_TASK_NAME))
            runtimeFdxWebResources?.let { dependsOn(it) }
            webappDir.set(extension.js.webappDir())
            title.set(extension.js.htmlTitle)
            width.set(extension.js.htmlWidth)
            height.set(extension.js.htmlHeight)
            canvasId.set(extension.js.canvasId)
            entryPointName.set(extension.js.entryPointName)
            mainClassArgs.set(extension.js.mainClassArgs)
            targetFileName.set(extension.js.targetFileName)
            wasm.set(false)
            assets.from(extension.assets)
            this.runtimeClasspath.from(runtimeClasspath)
            runtimeFdxWebResourcesDir?.let { this.runtimeClasspath.from(it) }
            this.toolClasspath.from(toolClasspath)
        }
        if(!hasTargets) {
            val build = project.tasks.register("libfdx_web_js_build") {
                group = TASK_GROUP
                description = "Build the libfdx Web JavaScript web application."
                dependsOn(prepare)
            }
            project.tasks.register<LibfdxRunWebTask>("libfdx_web_js_run") {
                group = TASK_GROUP
                description = "Build and serve the libfdx Web JavaScript web application."
                dependsOn(build)
                webappDir.set(extension.js.webappDir())
                port.set(extension.js.serverPort)
                defaultPath.set("/")
            }
        }
        registerWebTargets(project, extension.js, "libfdx_web_js", prepare)
        configureWebRuntimeMetadata(project, extension.js, TeaVMPlugin.JS_TASK_NAME, prepare)
        runtimeFdxWebResources?.let { resources -> project.tasks.named(TeaVMPlugin.JS_TASK_NAME).configure { dependsOn(resources) } }
    }

    private fun registerWasmTasks(
        project: Project,
        extension: LibfdxExtension,
        toolClasspath: FileCollection
    ) {
        val runtimeClasspath = project.extensions.getByType<SourceSetContainer>().getByName("main").runtimeClasspath
        val runtimeFdxWeb = project.takeIf { usesLocalLibfdxRuntime(it) }
            ?.rootProject
            ?.findProject(":libfdx:framework:fdx:platform:web")
        val runtimeFdxWebResources = runtimeFdxWeb?.tasks?.matching { it.name == "generate_runtime_fdx_web_native" }
        val runtimeFdxWebResourcesDir = runtimeFdxWeb?.layout?.buildDirectory?.dir("generated/resources/runtimeFdxWeb")
        val hasTargets = extension.wasm.targets.isNotEmpty()
        val prepare = project.tasks.register<LibfdxWebAppTask>(
            internalTaskName("libfdx_web_wasm_prepare", hasTargets)
        ) {
            group = if(hasTargets) null else TASK_GROUP
            description = "Generate the libfdx Web Wasm web application shell."
            dependsOn(project.tasks.named(TeaVMPlugin.BUILD_WASM_GC_TASK_NAME))
            runtimeFdxWebResources?.let { dependsOn(it) }
            webappDir.set(extension.wasm.webappDir())
            title.set(extension.wasm.htmlTitle)
            width.set(extension.wasm.htmlWidth)
            height.set(extension.wasm.htmlHeight)
            canvasId.set(extension.wasm.canvasId)
            entryPointName.set(extension.wasm.entryPointName)
            mainClassArgs.set(extension.wasm.mainClassArgs)
            targetFileName.set(extension.wasm.targetFileName)
            wasm.set(true)
            assets.from(extension.assets)
            this.runtimeClasspath.from(runtimeClasspath)
            runtimeFdxWebResourcesDir?.let { this.runtimeClasspath.from(it) }
            this.toolClasspath.from(toolClasspath)
        }
        if(!hasTargets) {
            val build = project.tasks.register("libfdx_web_wasm_build") {
                group = TASK_GROUP
                description = "Build the libfdx Web Wasm web application."
                dependsOn(prepare)
            }
            project.tasks.register<LibfdxRunWebTask>("libfdx_web_wasm_run") {
                group = TASK_GROUP
                description = "Build and serve the libfdx Web Wasm web application."
                dependsOn(build)
                webappDir.set(extension.wasm.webappDir())
                port.set(extension.wasm.serverPort)
                defaultPath.set("/")
            }
        }
        registerWebTargets(project, extension.wasm, "libfdx_web_wasm", prepare)
        configureWebRuntimeMetadata(project, extension.wasm, TeaVMPlugin.WASM_GC_TASK_NAME, prepare)
        runtimeFdxWebResources?.let { resources -> project.tasks.named(TeaVMPlugin.WASM_GC_TASK_NAME).configure { dependsOn(resources) } }
    }

    private fun configureWebRuntimeMetadata(
        project: Project,
        web: LibfdxWebExtension,
        compileTask: String,
        prepare: TaskProvider<LibfdxWebAppTask>
    ) {
        // Use packaging's exact classpath without making compilation depend on packaging.
        val runtimeInputs = project.provider { prepare.get().runtimeClasspath }
        web.teavmConfig.properties.putAll(project.provider {
            val paths = runtimeInputs.get().files.toList()
            buildMap {
                put("libfdx.web.outputDirectory", web.webappDir().get().asFile.absolutePath)
                put("libfdx.web.runtimeClasspath.count", paths.size.toString())
                paths.forEachIndexed { index, path -> put("libfdx.web.runtimeClasspath.$index", path.absolutePath) }
            }
        })
        project.tasks.named(compileTask).configure {
            dependsOn(runtimeInputs)
            inputs.files(runtimeInputs).withPropertyName("libfdxWebRuntimeMetadata")
                .withNormalizer(org.gradle.api.tasks.ClasspathNormalizer::class.java)
        }
    }

    private fun registerWebTargets(
        project: Project,
        web: LibfdxWebExtension,
        taskBaseName: String,
        prepare: TaskProvider<LibfdxWebAppTask>
    ) {
        web.targets.forEach { target ->
            val targetTaskBaseName = targetTaskBase(taskBaseName, target.name)
            val app = target.runtime?.register(project, targetTaskBaseName, prepare) ?: prepare
            val build = project.tasks.register("${targetTaskBaseName}_build") {
                group = TASK_GROUP
                description = target.buildDescription.orElse(
                    "Builds the ${target.name} libfdx web application."
                ).get()
                dependsOn(app)
            }
            project.tasks.register<LibfdxRunWebTask>("${targetTaskBaseName}_run") {
                group = TASK_GROUP
                description = target.runDescription.orElse(
                    "Builds and serves the ${target.name} libfdx web application."
                ).get()
                dependsOn(build)
                webappDir.set(app.flatMap { it.webappDir })
                port.set(web.serverPort)
                defaultPath.set(target.defaultPath)
            }
        }
    }

    private fun usesLocalLibfdxRuntime(project: Project, configurationName: String = "runtimeClasspath"): Boolean {
        return hasLocalLibfdxRuntimeDependency(project, mutableSetOf(), configurationName)
    }

    private fun hasLocalLibfdxRuntimeDependency(
        project: Project,
        visited: MutableSet<String>,
        configurationName: String = "runtimeClasspath"
    ): Boolean {
        if(!visited.add(project.path)) {
            return false
        }
        val runtimeClasspath = project.configurations.findByName(configurationName) ?: return false
        return runtimeClasspath.allDependencies
            .withType(ProjectDependency::class.java)
            .any {
                val dependencyProject = project.rootProject.findProject(it.path)
                it.path.startsWith(":libfdx:") ||
                    (dependencyProject != null && hasLocalLibfdxRuntimeDependency(dependencyProject, visited))
            }
    }

    private fun registerDesktopJvmTasks(project: Project, extension: LibfdxExtension) {
        val desktopJvm = extension.desktopJvm
        val sourceSets = project.extensions.getByType<SourceSetContainer>()
        val mainRuntimeClasspath = sourceSets.getByName("main").runtimeClasspath
        val applicationRuntimeClasspath = if(desktopJvm.runtimeClasspath.isEmpty) {
            mainRuntimeClasspath
        }
        else {
            desktopJvm.runtimeClasspath
        }
        val toolchains = project.extensions.getByType<JavaToolchainService>()
        val configuredTargets: List<LibfdxDesktopJvmTargetExtension?> = if(desktopJvm.targets.isEmpty()) {
            listOf(null)
        }
        else {
            desktopJvm.targets.toList()
        }
        configuredTargets.forEach { target ->
            val taskBaseName = target?.let { targetTaskBase("libfdx_desktop_jvm", it.name) }
                ?: "libfdx_desktop_jvm"
            val releaseClasspath = prioritizedDesktopJvmClasspath(
                target?.runtimeClasspath ?: project.files(),
                applicationRuntimeClasspath
            )
            val targetMainClass = target?.mainClass?.orElse(desktopJvm.mainClass) ?: desktopJvm.mainClass
            val launchProperties = desktopJvm.launchProperties.get() + (target?.launchProperties?.get() ?: emptyMap())
            val displayName = target?.displayName?.get() ?: "libfdx desktop JVM"
            val resourceName = desktopJvm.launchPropertiesResourceName.get()
            val launchDefaults = project.layout.buildDirectory.file(
                "generated/desktop-jvm/$taskBaseName/$resourceName"
            )
            val writeLaunchDefaults = if(launchProperties.isNotEmpty()) {
                project.tasks.register("${taskBaseName}_write_launch_defaults") {
                    outputs.file(launchDefaults)
                    doLast {
                        val output = launchDefaults.get().asFile
                        output.parentFile.mkdirs()
                        output.writeText(
                            launchProperties.entries.joinToString(System.lineSeparator()) { (name, value) ->
                                "$name=$value"
                            } + System.lineSeparator(),
                            Charsets.UTF_8
                        )
                    }
                }
            }
            else {
                null
            }
            val buildTask = project.tasks.register<Jar>("${taskBaseName}_build") {
                group = TASK_GROUP
                description = target?.buildDescription?.orElse(
                    "Builds the $displayName desktop JVM release jar."
                )?.get() ?: "Builds the $displayName desktop JVM release jar."
                dependsOn("classes", releaseClasspath)
                writeLaunchDefaults?.let { dependsOn(it) }
                inputs.property("libfdxDesktopJvmClasspathPriority", "target-first")
                archiveFileName.set("$taskBaseName.jar")
                destinationDirectory.set(desktopJvm.outputDir)
                duplicatesStrategy = DuplicatesStrategy.EXCLUDE
                isZip64 = true
                manifest {
                    val manifestAttributes = linkedMapOf<String, String>(
                        "Main-Class" to targetMainClass.get(),
                        "Multi-Release" to "true"
                    )
                    if(desktopJvm.enableNativeAccess.get()) {
                        manifestAttributes["Enable-Native-Access"] = "ALL-UNNAMED"
                    }
                    attributes(manifestAttributes)
                }
                exclude("META-INF/*.DSA", "META-INF/*.RSA", "META-INF/*.SF")
                from({
                    releaseClasspath.files
                        .filter { it.exists() }
                        .map { if(it.isDirectory) it else project.zipTree(it) }
                })
                writeLaunchDefaults?.let {
                    from(launchDefaults.map { file -> file.asFile }) {
                        rename { resourceName }
                    }
                }
            }
            project.tasks.register<JavaExec>("${taskBaseName}_run") {
                group = TASK_GROUP
                description = target?.runDescription?.orElse(
                    "Runs the $displayName desktop JVM application."
                )?.get() ?: "Runs the $displayName desktop JVM application."
                dependsOn(buildTask)
                classpath = releaseClasspath
                mainClass.set(targetMainClass)
                workingDir = desktopJvm.workingDir.get().asFile
                javaLauncher.set(toolchains.launcherFor {
                    languageVersion.set(JavaLanguageVersion.of(desktopJvm.javaLanguageVersion.get()))
                })
                if(desktopJvm.minHeapSize.isPresent) {
                    minHeapSize = desktopJvm.minHeapSize.get()
                }
                if(desktopJvm.maxHeapSize.isPresent) {
                    maxHeapSize = desktopJvm.maxHeapSize.get()
                }
                jvmArgs(desktopJvm.jvmArgs.get())
                if(desktopJvm.enableNativeAccess.get()
                    && desktopJvm.jvmArgs.get().none { it.startsWith("--enable-native-access") }) {
                    jvmArgs("--enable-native-access=ALL-UNNAMED")
                }
                configureDesktopJvmSystemProperties(project, this, desktopJvm, target)
            }
        }
    }

    private fun registerAndroidTasks(project: Project, extension: LibfdxExtension) {
        val android = extension.android
        if(!android.applicationId.isPresent) {
            throw GradleException("libfdx android must declare applicationId.")
        }
        if(!android.adbExecutable.isPresent) {
            throw GradleException("libfdx android must declare adbExecutable.")
        }
        val variantName = android.variantName.get()
        if(variantName.isBlank()) {
            throw GradleException("libfdx android variantName must not be blank.")
        }
        val installTaskName = "install${variantName.replaceFirstChar { character -> character.uppercase() }}"
        val stringExtras = linkedMapOf<String, String>()
        android.forwardedStringSystemProperties.get().forEach { name ->
            configuredSystemProperty(project, name)?.takeIf { value -> value.isNotBlank() }?.let { value ->
                stringExtras[name] = value
            }
        }
        val stringPrefixes = android.forwardedStringSystemPropertyPrefixes.get()
        if(stringPrefixes.isNotEmpty()) {
            val names = linkedSetOf<String>()
            names.addAll(project.gradle.startParameter.systemPropertiesArgs.keys)
            names.addAll(System.getProperties().stringPropertyNames())
            names.asSequence()
                .filter { name -> stringPrefixes.any { prefix -> name.startsWith(prefix) } }
                .sorted()
                .forEach { name ->
                    configuredSystemProperty(project, name)?.takeIf { value -> value.isNotBlank() }?.let { value ->
                        stringExtras[name] = value
                    }
                }
        }
        val booleanExtras = linkedMapOf<String, String>()
        android.forwardedBooleanSystemProperties.get().forEach { name ->
            configuredSystemProperty(project, name)?.takeIf { value -> value.isNotBlank() }?.let { value ->
                booleanExtras[name] = value
            }
        }
        android.targets.forEach { target ->
            if(!target.activity.isPresent) {
                throw GradleException("libfdx android target '${target.name}' must declare activity.")
            }
            val taskBaseName = targetTaskBase("libfdx_android", target.name)
            val displayName = target.displayName.get()
            project.tasks.register<LibfdxAndroidRunTask>("${taskBaseName}_run") {
                group = TASK_GROUP
                description = target.runDescription.orElse(
                    "Installs and launches the $displayName Android application."
                ).get()
                dependsOn(installTaskName)
                adbExecutable.set(android.adbExecutable)
                applicationId.set(android.applicationId)
                activity.set(target.activity)
                this.stringExtras.set(stringExtras)
                this.booleanExtras.set(booleanExtras)
            }
        }
    }

    private fun configureDesktopJvmSystemProperties(
        project: Project,
        task: JavaExec,
        desktopJvm: LibfdxDesktopJvmExtension,
        target: LibfdxDesktopJvmTargetExtension?
    ) {
        val defaults = desktopJvm.defaultSystemProperties.get() + (target?.defaultSystemProperties?.get() ?: emptyMap())
        defaults.forEach { (name, fallback) ->
            task.systemProperty(name, configuredSystemProperty(project, name) ?: fallback)
        }
        val forwardedNames = desktopJvm.forwardedSystemProperties.get() + (target?.forwardedSystemProperties?.get()
            ?: emptySet())
        forwardedNames.forEach { name ->
            configuredSystemProperty(project, name)?.takeIf { it.isNotBlank() }?.let { value ->
                task.systemProperty(name, value)
            }
        }
        val prefixes = desktopJvm.forwardedSystemPropertyPrefixes.get() + (target?.forwardedSystemPropertyPrefixes?.get()
            ?: emptySet())
        if(prefixes.isNotEmpty()) {
            project.gradle.startParameter.systemPropertiesArgs
                .filterKeys { name -> prefixes.any { prefix -> name.startsWith(prefix) } }
                .filterValues { value -> value.isNotBlank() }
                .forEach { (name, value) -> task.systemProperty(name, value) }
        }
        val fixedProperties = desktopJvm.systemProperties.get() + (target?.systemProperties?.get() ?: emptyMap())
        fixedProperties.forEach { (name, value) ->
            task.systemProperty(name, value)
        }
    }

    private fun configuredSystemProperty(project: Project, name: String): String? {
        return project.gradle.startParameter.systemPropertiesArgs[name] ?: System.getProperty(name)
    }

    private fun registerDesktopCppTasks(
        project: Project,
        extension: LibfdxExtension,
        toolClasspath: FileCollection
    ) {
        val desktopCpp = extension.desktopCPP
        val sourceSet = project.extensions.getByType<SourceSetContainer>().getByName(desktopCpp.sourceSet.get())
        val runtimeClasspath = sourceSet.runtimeClasspath
        val runtimeFdx = project.takeIf { usesLocalLibfdxRuntime(it, sourceSet.runtimeClasspathConfigurationName) }
            ?.rootProject?.findProject(":libfdx:framework:fdx:platform:desktop")
            ?.tasks?.matching { it.name == "generate_runtime_fdx_host_native" }
        val targets = if(desktopCpp.targets.isEmpty()) listOf(null) else desktopCpp.targets.toList()
        targets.forEach { target ->
            val main = target?.mainClass?.orElse(desktopCpp.mainClass) ?: desktopCpp.mainClass
            if(!main.isPresent || main.get().isBlank()) {
                throw GradleException("desktopCPP${target?.let { " target '${it.name}'" } ?: ""} must declare mainClass.")
            }
            val taskBase = target?.let { targetTaskBase("libfdx_desktop_cpp", it.name) } ?: "libfdx_desktop_cpp"
            val output = target?.let { named -> desktopCpp.outputDir.map { it.dir(safeTaskName(named.name)) } }
                ?: desktopCpp.outputDir
            val label = target?.displayName?.get() ?: "desktop C++"
            val executableName = target?.targetFileName ?: desktopCpp.targetFileName
            listOf("debug", "release").forEach { variant ->
                val buildRoot = output.map { it.dir(variant) }
                val generate = project.tasks.register<LibfdxDesktopCppGenerateTask>("${taskBase}_generate_$variant") {
                    group = TASK_GROUP
                    description = "Generates the $label $variant C++ project with jNative."
                    runtimeFdx?.let { dependsOn(it) }
                    this.buildRoot.set(buildRoot)
                    mainClass.set(main)
                    targetFileName.set(executableName)
                    buildType.set(variant)
                    debugInformation.set(desktopCpp.debugInformation.orElse(variant == "debug"))
                    sourceLayout.set(desktopCpp.sourceLayout)
                    applicationClasspath.from(runtimeClasspath)
                    this.toolClasspath.from(toolClasspath)
                }
                val build = project.tasks.register<LibfdxDesktopCppBuildTask>("${taskBase}_build_$variant") {
                    group = TASK_GROUP
                    description = "Generates and builds the $label $variant executable with jNative."
                    dependsOn(generate)
                    projectDir.set(generate.flatMap { it.nativeProjectDir })
                    buildType.set(variant)
                    cmakeExecutable.set(desktopCpp.cmakeExecutable)
                    generator.set(desktopCpp.generator)
                    cmakeArguments.set(desktopCpp.cmakeArguments)
                    cmakeBuildArguments.set(desktopCpp.cmakeBuildArguments)
                    buildTimeoutMinutes.set(desktopCpp.buildTimeoutMinutes)
                    this.toolClasspath.from(toolClasspath)
                }
                val assets = project.tasks.register<LibfdxDesktopCppAssetsTask>("${taskBase}_assets_${variant}_internal") {
                    outputDir.set(buildRoot.map { it.dir("native/$variant/assets") })
                    this.assets.from(extension.assets)
                    applicationClasspath.from(runtimeClasspath)
                }
                generate.configure { dependsOn(assets) }
                project.tasks.register<LibfdxDesktopCppRunTask>("${taskBase}_run_$variant") {
                    group = TASK_GROUP
                    description = "Generates, builds, and runs the $label $variant executable."
                    dependsOn(build, assets)
                    releaseDir.set(build.flatMap { it.releaseDir })
                    targetFileName.set(executableName)
                    runArgs.set(project.providers.gradleProperty("libfdx.desktopCPP.runArgs")
                        .map(::parseCommandLineArguments)
                        .orElse(target?.runArgs?.orElse(desktopCpp.runArgs) ?: desktopCpp.runArgs))
                }
            }
        }
    }

    private fun hideTeaVMTasks(project: Project) {
        project.tasks.configureEach {
            if(isTeaVMTask()) {
                group = null
            }
        }
        project.afterEvaluate {
            tasks.configureEach {
                if(isTeaVMTask()) {
                    group = null
                }
            }
        }
    }

    private fun org.gradle.api.Task.isTeaVMTask(): Boolean {
        return group.equals("teavm", ignoreCase = true)
                || name in TEAVM_TASK_NAMES
                || name.contains("teavm", ignoreCase = true)
    }

    private fun safeTaskName(name: String): String {
        val builder = StringBuilder()
        for(character in name) {
            if(character.isLetterOrDigit()) {
                builder.append(character)
            }
            else {
                builder.append('_')
            }
        }
        return builder.toString().ifBlank { "font" }
    }

    private fun targetTaskBase(taskBaseName: String, targetName: String): String {
        return "${taskBaseName}_${safeTaskName(targetName)}"
    }

    private fun internalTaskName(taskName: String, useInternalName: Boolean): String {
        return if(useInternalName) "${taskName}_internal" else taskName
    }

    internal companion object {
        const val TASK_GROUP = "libfdx"
        private const val LIBFDX_GROUP = "io.github.libfdx"
        private const val TOOLING_VERSION_PROPERTY = "libfdx.tooling.version"
        private const val ANDROID_APPLICATION_PLUGIN_ID = "com.android.application"
        private val TEAVM_TASK_NAMES = setOf(
            TeaVMPlugin.BUILD_WASM_GC_TASK_NAME,
            TeaVMPlugin.JS_TASK_NAME,
            "copyWasmGCRuntime",
            "disasmWasmGC",
            "emscriptenStubWasmGC",
            "emscriptenWasmGC",
            "generateWasmGC",
            "javaScriptDevServer",
            "stopJavaScriptDevServer"
        )
    }
}
