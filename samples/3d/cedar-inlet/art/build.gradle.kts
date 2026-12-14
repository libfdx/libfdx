plugins {
    java
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

val sampleRoot = layout.projectDirectory.dir("..")
val art = layout.projectDirectory
val assets = sampleRoot.dir("assets")
val samplePath = project.path.substringBeforeLast(':')

dependencies {
    implementation(project("$samplePath:core"))
    implementation(project(":libfdx:framework:g3d"))
    implementation(project(":libfdx:backends:desktop"))
    runtimeOnly(project(":libfdx:extensions:graphics:gl:platform:desktop"))
}

// These tools read source files directly. Do not feed the generated resources back into
// their classpath or require the desktop launcher to package the offline bakers.
val tools = sourceSets.main.get().output + sourceSets.main.get().compileClasspath

fun findBlender(): String? = providers.environmentVariable("BLENDER_PATH").orNull
    ?: if (System.getProperty("os.name").startsWith("Windows")) {
        val registry = providers.exec {
            commandLine("reg.exe", "query", "HKCU\\Software\\Valve\\Steam", "/v", "SteamPath")
            isIgnoreExitValue = true
        }.standardOutput.asText.get()
        registry.lineSequence().firstOrNull { it.contains("REG_SZ") }
            ?.substringAfter("REG_SZ")?.trim()
            ?.let { File(it, "steamapps/common/Blender/blender.exe") }
            ?.takeIf { it.isFile }?.absolutePath
    } else null

val exporter = art.file("export.blend")

fun Exec.blender(source: RegularFile, script: String, vararg params: String) {
    inputs.files(source, exporter)
    commandLine(findBlender() ?: "blender", "--background", "--factory-startup", source.asFile.absolutePath,
        "--python-exit-code", "1", "--python-expr", "import bpy; $script", *params)
}

val models = "exec(bpy.data.texts['glTF'].as_string()); exec(bpy.data.texts['Export Cedar Inlet'].as_string())"

val exportModels = tasks.register<Exec>("exportModels") {
    group = "assets"
    description = "Export the indexed glTF prototypes, paddler and mammal meshes and gait atlas from Blender."
    inputs.files(art.asFileTree.matching {
        include("models/*/*.blend")
        exclude("models/warehouse/**", "models/driftwood/**", "models/rock-*/**")
    })
    outputs.files(assets.file("prototypes.glb"), assets.file("canoe/paddler.glb"),
        assets.file("wildlife/shore-mammals.glb"), assets.file("wildlife/mammal-gaits.png"))
    blender(exporter, "$models; models()")
}

tasks.register<JavaExec>("bakeFirImpostors") {
    dependsOn(exportModels)
    group = "assets"
    description = "Assemble the fir bough from scanned shoots and bake the matching relightable crown views."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.FirAtlasBaker")
    args(assets.asFile.absolutePath, art.asFile.absolutePath)
}

tasks.register<JavaExec>("bakeShoreDeposits") {
    group = "assets"
    description = "Bake the wind-rippled sand and snow microstructure and shallow-water caustics."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.ShoreDepositBaker")
    args(assets.file("terrain/shore-deposits.png").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeWindRipples") {
    group = "assets"
    description = "Bake periodic wind-wave slopes, subpixel roughness and beach foam."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.WindRippleBaker")
    args(assets.file("water/wind-ripples.png").asFile.absolutePath)
}

tasks.register<Exec>("bakeShoreStones") {
    group = "assets"
    description = "Trim the scanned rocks to their ground contact at all three levels of detail and export GLB."
    inputs.files(art.asFileTree.matching { include("models/rock-*/*.blend") })
    outputs.file(assets.file("terrain/shore-stones.glb"))
    blender(exporter, "$models; stones()")
}

tasks.register<JavaExec>("bakeBasinCover") {
    group = "assets"
    description = "Bake forest habitat from the orthoimage and canopy closure from the planted trees."
    dependsOn("bakeShoreStones", "exportDriftwood")
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.BasinCoverBaker")
    args(assets.asFile.absolutePath)
}

tasks.register<JavaExec>("bakeMeadowGrass") {
    group = "assets"
    description = "Place scanned talus and rooted grass stands on the surveyed basin around the planted forest."
    dependsOn("bakeBasinCover")
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.world.MeadowGrassBaker")
    args(assets.dir("terrain").asFile.absolutePath)
    maxHeapSize = "2g"
}

tasks.register<JavaExec>("bakeHeadwall") {
    group = "assets"
    description = "Bake the periodic cliff-face gradients and lightness for the alpine basin."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.HeadwallBaker")
    args(art.file("materials/headwall/alpine-headwall.jpg").asFile.absolutePath,
            assets.file("terrain/alpine-headwall.png").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeCloudVolume") {
    group = "assets"
    description = "Bake periodic cumulus density and the two solar transmission fields."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.CloudVolumeBaker")
    args(assets.file("sky/cloud-density.png").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeSurfaceHeights") {
    group = "assets"
    description = "Bake the Cedar Inlet surface heights, pebble and timber lighting, and sawn end grain."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.SurfaceHeightBaker")
    args(art.dir("materials/heights").asFile.absolutePath,
            assets.file("terrain/surface-heights.png").asFile.absolutePath)
}

tasks.register<Exec>("exportDriftwood") {
    group = "assets"
    description = "Export the beached cedar from the editable Blender scene."
    val source = art.file("models/driftwood/driftwood.blend")
    val target = assets.file("terrain/driftwood.glb")
    outputs.file(target)
    blender(source, "exec(bpy.data.texts['Export windfall'].as_string())", "--", target.asFile.absolutePath)
}

val exportWarehouse = tasks.register<Exec>("exportWarehouse") {
    group = "assets"
    description = "Export the Blender freight house, lightmap charts and walking obstacles."
    val source = art.file("models/warehouse/warehouse.blend")
    inputs.file(art.file("models/cabin/cabin.blend"))
    outputs.file(assets.file("structures/warehouse.glb"))
    blender(source, "exec(bpy.data.texts['Bake freight house'].as_string())")
}

tasks.register<JavaExec>("bakeSurfaceWear") {
    group = "assets"
    description = "Bake a seamless mask of patina, nicks, scratches and surface gradients for the two interiors."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.FinishBaker")
    val target = assets.file("structures/finish.png")
    args(target.asFile.absolutePath)
    outputs.file(target)
}

val bakeWindowGlass = tasks.register<JavaExec>("bakeWindowGlass") {
    group = "assets"
    description = "Bake broken panes and hairline cracks for the freight house windows."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.WindowGlassBaker")
    val target = assets.file("structures/window-glass.png")
    args(target.asFile.absolutePath)
    outputs.file(target)
}

tasks.register<JavaExec>("bakeWarehouse") {
    group = "assets"
    description = "Export both buildings, trace solar transport and bake sky and fixture lighting."
    dependsOn(exportWarehouse, "bakeSurfaceWear", bakeWindowGlass)
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.WarehouseLightBaker")
    args(assets.dir("structures").asFile.absolutePath)
    inputs.file(assets.file("structures/warehouse.glb"))
    outputs.files(assets.file("structures/warehouse-light.png"), assets.file("structures/warehouse-morning.png"))
    outputs.file(assets.file("structures/warehouse-contact.png"))
    outputs.file(assets.file("structures/fitting-light.bin"))
    outputs.file(assets.file("structures/warehouse-night.png"))
    outputs.file(assets.file("structures/warehouse-probes.png"))
    outputs.file(assets.file("structures/warehouse-volume.png"))
    outputs.file(assets.file("structures/sun-transfer.png"))
    maxHeapSize = "2g"
    systemProperty("java.util.concurrent.ForkJoinPool.common.parallelism",
        (Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 16))
}

tasks.register<JavaExec>("bakeShoreShaders") {
    group = "assets"
    description = "Compile Cedar Inlet's shoreline stages and shared reflection for web startup."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.ShoreShaderBaker")
    args(assets.asFile.absolutePath)
}

tasks.register("bakeModels") {
    group = "assets"
    description = "Rebuild the scene models, their lighting, directional foliage and planting maps."
    dependsOn("bakeWarehouse", "bakeMeadowGrass", "bakeFirImpostors")
}
