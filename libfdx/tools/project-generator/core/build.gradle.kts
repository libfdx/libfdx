import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.tasks.Jar

plugins {
    id("java-library")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("project_generator_core")
}

val bundledLibfdxVersion = parent!!.extra["generatorLibfdxVersion"] as String
val bundledChannel = parent!!.extra["generatorChannel"] as String

val samplesDirectory = rootProject.layout.projectDirectory.dir("samples").asFile
val ignoredSampleDirectories = setOf("build", ".gradle", ".git", ".idea", "out", "node_modules")
val defaultSampleId = "base/starter-project"
val knownPlatforms = linkedMapOf(
    "desktop" to "DESKTOP",
    "android" to "ANDROID",
    "web" to "WEB"
)

fun sampleFiles(root: File): List<File> {
    // Authoring projects stay in the checkout. Keep runtime assets, including assets/art.
    val sourceArt = root.resolve("art")
    return root.walkTopDown()
        .onEnter { directory -> directory != sourceArt && directory.name !in ignoredSampleDirectories }
        .filter { file ->
            file.isFile
                && file.name != "local.properties"
                && file.name != ".DS_Store"
        }
        .sortedBy { it.relativeTo(root).path.replace(File.separatorChar, '/') }
        .toList()
}

fun sampleId(sampleRoot: File): String =
    sampleRoot.relativeTo(samplesDirectory).path.replace(File.separatorChar, '/')

val bundledSampleRoots = samplesDirectory.walkTopDown()
    .onEnter { directory -> directory == samplesDirectory || directory.name !in ignoredSampleDirectories }
    .filter { directory -> directory.isDirectory && directory.resolve("core/build.gradle.kts").isFile }
    .sortedWith(compareBy<File>(
        { if (sampleId(it) == defaultSampleId) 0 else 1 },
        { sampleId(it) }
    ))
    .toList()

val filesBySample = bundledSampleRoots.associateWith(::sampleFiles)
val bundledSampleFiles = filesBySample.values.flatten()
val localLibfdxDependency = Regex("""project\("(:libfdx:[\w:-]+)"\)""")
val sampleLibfdxProjects = bundledSampleFiles.asSequence()
    .filter { it.name == "build.gradle.kts" }
    .flatMap { localLibfdxDependency.findAll(it.readText()) }
    .map { it.groupValues[1] }
    .distinct()
    .associateWith { path -> evaluationDependsOn(path) }
val sampleLibfdxModules = providers.provider {
    sampleLibfdxProjects.mapValues { (_, dependencyProject) ->
        val publication = dependencyProject.extensions.getByType<PublishingExtension>()
            .publications.named<MavenPublication>("maven").get()
        "${publication.groupId}:${publication.artifactId}"
    }
}

fun libfdxAlias(module: String): String {
    val parts = module.substringAfter(':').split('_', '-')
    val suffix = parts.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
    return "libfdx-${parts.first()}$suffix"
}

fun javaString(value: String): String {
    val escaped = StringBuilder(value.length + 16)
    value.forEach { character ->
        when (character) {
            '\\' -> escaped.append("\\\\")
            '"' -> escaped.append("\\\"")
            '\n' -> escaped.append("\\n")
            '\r' -> escaped.append("\\r")
            '\t' -> escaped.append("\\t")
            else -> {
                if (character.code < 32 || character.code > 126) {
                    escaped.append(String.format("\\u%04x", character.code))
                } else {
                    escaped.append(character)
                }
            }
        }
    }
    return escaped.toString()
}

fun displayName(sampleRoot: File): String {
    val heading = sampleRoot.resolve("README.md")
        .takeIf(File::isFile)
        ?.useLines { lines -> lines.firstOrNull { it.trim().startsWith("# ") } }
        ?.trim()
        ?.removePrefix("# ")
        ?.trim()
    if (!heading.isNullOrEmpty()) {
        return heading
    }
    return sampleRoot.name
        .split('-', '_')
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
}

fun description(sampleRoot: File): String {
    val readme = sampleRoot.resolve("README.md")
    if (!readme.isFile) {
        return "Bundled libFDX sample."
    }
    val lines = readme.readLines()
    var headingSeen = false
    val paragraph = ArrayList<String>()
    for (rawLine in lines) {
        val line = rawLine.trim()
        if (!headingSeen) {
            headingSeen = line.startsWith("# ")
            continue
        }
        if (line.isEmpty()) {
            if (paragraph.isNotEmpty()) {
                break
            }
            continue
        }
        if (line.startsWith("#") || line.startsWith("- ") || line.startsWith("```")) {
            if (paragraph.isNotEmpty()) {
                break
            }
            continue
        }
        paragraph.add(line)
    }
    return paragraph.joinToString(" ").ifEmpty { "Bundled libFDX sample." }
}

fun zipSample(sampleRoot: File, modules: Map<String, String>, archive: File) {
    ZipOutputStream(archive.outputStream().buffered()).use { zip ->
        filesBySample.getValue(sampleRoot).forEach { file ->
            val path = file.relativeTo(sampleRoot).path.replace(File.separatorChar, '/')
            val entry = ZipEntry(path)
            entry.time = 0L
            zip.putNextEntry(entry)
            if (file.name == "build.gradle.kts") {
                val standaloneScript = localLibfdxDependency.replace(file.readText()) { dependency ->
                    val alias = libfdxAlias(modules.getValue(dependency.groupValues[1]))
                    "libs.${alias.replace('-', '.')}"
                }
                zip.write(standaloneScript.toByteArray(Charsets.UTF_8))
            } else {
                file.inputStream().use { input -> input.copyTo(zip) }
            }
            zip.closeEntry()
        }
    }
}

val generatedBundledSamplesDirectory =
    layout.buildDirectory.dir("generated/sources/bundled-samples/java")

val generatedSampleResources = layout.buildDirectory.dir("generated/resources/bundled-samples")

val generateBundledSamples = tasks.register("generate_bundled_project_samples") {
    group = "build"
    description = "Embeds every repository sample and the selected libFDX version into the project generator."
    inputs.files(bundledSampleFiles)
    inputs.file(rootProject.layout.projectDirectory.file("gradle/libs.versions.toml"))
    inputs.property("sampleLibfdxModules", sampleLibfdxModules)
    inputs.property("libfdxVersion", bundledLibfdxVersion)
    inputs.property("generatorChannel", bundledChannel)
    outputs.dir(generatedBundledSamplesDirectory)
    outputs.dir(generatedSampleResources)

    doLast {
        val outputRoot = generatedBundledSamplesDirectory.get().asFile
        delete(outputRoot)
        val packageDirectory = outputRoot.resolve(
            "io/github/libfdx/tools/project/generator")
        packageDirectory.mkdirs()

        val modules = sampleLibfdxModules.get()
        val publishedAliases = modules.values.sorted().joinToString("\n") { module ->
            """${libfdxAlias(module)} = { module = "$module", version.ref = "libfdx" }"""
        }
        val catalogText = rootProject.layout.projectDirectory
            .file("gradle/libs.versions.toml")
            .asFile
            .readLines()
            .filterNot { it.startsWith("junit =") || it.startsWith("junit-") }
            .joinToString("\n", postfix = "\n")
            .replaceFirst("[versions]", "[versions]\nlibfdx = \"$bundledLibfdxVersion\"")
            .replaceFirst("[libraries]", "[libraries]\n$publishedAliases")

        val catalogSource = StringBuilder()
        catalogSource.appendLine("package io.github.libfdx.tools.project.generator;")
        catalogSource.appendLine()
        catalogSource.appendLine("final class BundledSampleCatalogData {")
        catalogSource.appendLine(
            "    static final String LIBFDX_VERSION = \"${javaString(bundledLibfdxVersion)}\";")
        catalogSource.appendLine(
            "    static final String CHANNEL = \"${javaString(bundledChannel)}\";")
        catalogSource.appendLine()
        catalogSource.appendLine("    private BundledSampleCatalogData() {")
        catalogSource.appendLine("    }")
        catalogSource.appendLine()
        catalogSource.appendLine("    static ProjectSample[] samples() {")
        catalogSource.appendLine("        return new ProjectSample[] {")
        bundledSampleRoots.forEachIndexed { index, sampleRoot ->
            val id = sampleId(sampleRoot)
            val comma = if (index + 1 < bundledSampleRoots.size) "," else ""
            val platforms = knownPlatforms
                .filterKeys { directory ->
                    sampleRoot.resolve("platform/$directory/build.gradle.kts").isFile
                }
                .values
                .joinToString(", ") { value -> "ProjectPlatform.$value" }
            catalogSource.appendLine(
                "            new ProjectSample(\"${javaString(id)}\", " +
                    "\"${javaString(displayName(sampleRoot))}\", " +
                    "\"${javaString(description(sampleRoot))}\", " +
                    "new ProjectPlatform[] { $platforms })$comma")
        }
        catalogSource.appendLine("        };")
        catalogSource.appendLine("    }")
        catalogSource.appendLine()
        catalogSource.appendLine("    static String versionCatalog() {")
        catalogSource.appendLine("        return \"${javaString(catalogText)}\";")
        catalogSource.appendLine("    }")
        catalogSource.appendLine()
        catalogSource.appendLine("}")
        packageDirectory.resolve("BundledSampleCatalogData.java")
            .writeText(catalogSource.toString())

        val resources = generatedSampleResources.get().asFile
        delete(resources)
        for (sample in bundledSampleRoots) {
            val archive = resources.resolve("libfdx-assets/project-generator/${sampleId(sample)}.zip")
            archive.parentFile.mkdirs()
            zipSample(sample, modules, archive)
        }
    }
}

sourceSets {
    main {
        java.srcDir(generatedBundledSamplesDirectory)
        resources.srcDir(generatedSampleResources)
    }
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn(generateBundledSamples)
}

tasks.processResources { dependsOn(generateBundledSamples) }

tasks.withType<Jar>().configureEach {
    manifest.attributes(
        "Implementation-Title" to "libFDX Project Generator",
        "Implementation-Version" to bundledLibfdxVersion,
        "Libfdx-Generator-Channel" to bundledChannel
    )
}

tasks.register<JavaExec>("test_generate_project") {
    group = "verification"
    description = "Runs the project generator core smoke checks."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.libfdx.tools.project.generator.ProjectGeneratorSmokeTest")
}

tasks.named<Test>("test") {
    enabled = false
}

tasks.named("check") {
    dependsOn("test_generate_project")
}
