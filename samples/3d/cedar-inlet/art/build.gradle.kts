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
    // The shader baker reads the asset directory directly. Packaging the
    // sample's resources on its classpath would copy the previous bake.
    implementation(project("$samplePath:core")) {
        attributes { attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.CLASSES)) }
    }
    implementation(project(":libfdx:framework:g3d"))
    implementation(project(":libfdx:extensions:graphics:effects"))
    implementation(project(":libfdx:extensions:graphics:water"))
    implementation(project(":libfdx:tools:shader"))
    implementation(project(":libfdx:tools:impostor"))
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

tasks.register<JavaExec>("verifyFirImpostors") {
    group = "verification"
    description = "Verify fir atlas pixels against the shipped assets without exporting models or changing files."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.FirAtlasBaker")
    args(assets.asFile.absolutePath, art.asFile.absolutePath, "verify")
}

tasks.register<JavaExec>("bakeShoreChart") {
    group = "assets"
    description = "Fit continuous gravel coordinates to the relief of the landing and north shore."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.world.ShoreChartBaker")
    val chart = assets.file("terrain/shingle.bin")
    args(chart.asFile.absolutePath)
    outputs.file(chart)
    maxHeapSize = "1g"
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

tasks.register<JavaExec>("bakeShoreMaterials") {
    group = "assets"
    description = "Pack the geology colours and matching terrain, bark and rock normals, roughness and occlusion."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.ShoreMaterialBaker")
    val source = art.dir("materials")
    val target = assets.file("terrain/shore-materials.jpg")
    val geology = assets.file("terrain/shore-geology.jpg")
    inputs.files(source.asFileTree.matching {
        include("fir/bark-*.jpg", "fir/fir-shoot.png", "rock-moss/*.jpg", "terrain/*.jpg")
        exclude("fir/bark-Diffuse.jpg", "rock-moss/*-Diffuse.jpg", "terrain/aerial_grass_rock-Diffuse.jpg", "*/*-diff.jpg")
    })
    outputs.files(target, geology)
    args(source.asFile.absolutePath, target.asFile.absolutePath, geology.asFile.absolutePath)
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
    description = "Bake forest habitat, fit the conifers to the slopes and measure canopy closure."
    dependsOn(exportModels, "bakeShoreStones", "exportDriftwood")
    classpath = tools
    maxHeapSize = "2g"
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
    description = "Bake the surface heights, pebble and timber lighting, sawn ends and pier contact shadows."
    dependsOn(exportModels)
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.SurfaceHeightBaker")
    val scans = art.dir("materials/heights")
    val prototypes = assets.file("prototypes.glb")
    val target = assets.file("terrain/surface-heights.png")
    inputs.dir(scans)
    inputs.files(art.file("materials/fir/fir-shoot.png"), prototypes)
    outputs.file(target)
    args(scans.asFile.absolutePath, target.asFile.absolutePath, prototypes.asFile.absolutePath)
}

tasks.register("bakeForestFloor") {
    group = "assets"
    description = "Regenerate the forest floor appearance and relief together from the same bed of fallen needles."
    dependsOn("bakeShoreMaterials", "bakeSurfaceHeights")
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

tasks.register<JavaExec>("bakePorchLight") {
    group = "assets"
    description = "Trace the walls, railing and stair shadows from the porch lantern."
    dependsOn(exportModels, exportWarehouse)
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.PorchLightBaker")
    inputs.files(assets.file("prototypes.glb"), assets.file("structures/warehouse.glb"))
    outputs.file(assets.file("structures/porch-depth.png"))
    args(assets.asFile.absolutePath)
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

val bakePrintedFittings = tasks.register<JavaExec>("bakePrintedFittings") {
    group = "assets"
    description = "Bake labels, leather and foil, the clock dial and the woven rug for the cabin."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.PrintBaker")
    val target = assets.file("structures/print.png")
    args(target.asFile.absolutePath)
    outputs.file(target)
}

val bakeWindowGlass = tasks.register<JavaExec>("bakeWindowGlass") {
    group = "assets"
    description = "Bake broken panes, hairline cracks and dried rain on the glass."
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.WindowGlassBaker")
    val target = assets.file("structures/window-glass.png")
    args(target.asFile.absolutePath)
    outputs.file(target)
}

tasks.register<JavaExec>("bakeWindowViews") {
    group = "assets"
    description = "Project nearby trees and the basin skyline into the glass on the landing."
    dependsOn("bakeFirImpostors", "bakeBasinCover")
    classpath = tools
    maxHeapSize = "2g"
    mainClass.set("io.github.libfdx.samples.cedarinlet.world.WindowViewBaker")
    val target = assets.file("structures/window-views.png")
    inputs.files(assets.file("forest/fir-needles.png"), assets.file("forest/growth.bin"), assets.file("prototypes.glb"))
    inputs.files(assets.dir("terrain").asFileTree.matching {
        include("elevation.bin", "basin-ridges.bin", "basin-cover.bin", "shore-stones.glb", "driftwood.glb")
    })
    args(assets.asFile.absolutePath, target.asFile.absolutePath)
    outputs.file(target)
}

tasks.register<JavaExec>("bakeWarehouse") {
    group = "assets"
    description = "Export both buildings, trace solar transport and bake sky and fixture lighting."
    dependsOn(exportWarehouse, "bakeSurfaceWear", bakeWindowGlass, bakePrintedFittings)
    classpath = tools
    mainClass.set("io.github.libfdx.samples.cedarinlet.art.WarehouseLightBaker")
    args(assets.dir("structures").asFile.absolutePath)
    inputs.file(assets.file("structures/warehouse.glb"))
    outputs.files(assets.file("structures/warehouse-light.png"), assets.file("structures/warehouse-morning.png"))
    outputs.file(assets.file("structures/warehouse-contact.png"))
    outputs.file(assets.file("structures/fitting-light.bin"))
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

tasks.register("bakeForest") {
    group = "assets"
    description = "Rebuild tree prototypes, crown views, forest floor and dependent forest and ground placement data."
    dependsOn("bakeWindowViews", "bakeMeadowGrass", "bakeForestFloor")
}

tasks.register("bakeModels") {
    group = "assets"
    description = "Rebuild the scene models, their lighting, directional foliage and planting maps."
    dependsOn("bakeWarehouse", "bakeForest", "bakeShoreChart", "bakePorchLight")
}
