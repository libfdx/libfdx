# Cedar Inlet source art

Edit the models in [models](models/). Each model has its own folder and a
`<model>.blend` file. Keep its original imports, maps and companion files
together there. [materials](materials/) holds shared scans and texture inputs.
[sky](sky/) holds original HDR panoramas. See the [credits](../assets/TERRAIN-CREDITS.txt)
for the source licenses.

The sample packages [assets](../assets/). This Gradle module only runs the
offline tools. Playing Cedar Inlet requires neither Blender nor the bakers.

## Runtime format

The six model files are binary glTF 2.0 (`.glb`). Blender's bundled glTF
writer serializes the scene and embedded geometry. The sample reads mesh data
through [libFDX's GLB geometry views](../../../../libfdx/framework/g3d/GLTF.md)
to reuse its existing instance batches, lighting and LOD selection. Some meshes
use `KHR_mesh_quantization`. Preserve node scales when inspecting them.

A glTF viewer can show the geometry. Cedar Inlet also uses shared textures,
custom shader attributes and glTF `extras` for material selection, animation,
lightmap charts and collision. A viewer won't reproduce the in-game shading.
The remaining `.bin` files hold terrain, placement, lighting or shader data.

Export from the saved `.blend` files. A generic re-export from a viewer can
drop attributes, change vertex order or separate the lighting from its charts.

## Rebuild the models

Save your edits in Blender, then run this from the repository root.

    ./gradlew :samples:3d:cedar-inlet:art:bakeModels

The task finds Blender via `BLENDER_PATH`, the Windows Steam installation or
the system path. It exports the models and regenerates the building lighting,
foliage views, trimmed rocks and planting data. The original scans and imports
are retained for editing. This task uses the saved Blender geometry and
doesn't reimport the originals. Commit the relevant sources and refreshed
runtime assets together.

For a smaller change, use the task for the affected output.

| Change | Task from the repository root |
| --- | --- |
| Fixed meshes, paddler or animal animations | `./gradlew :samples:3d:cedar-inlet:art:exportModels` |
| Cabin shell, front wall, porch rails, stairs or lantern position | `./gradlew :samples:3d:cedar-inlet:art:bakePorchLight` |
| Building interiors, fixtures, collision or warehouse | `./gradlew :samples:3d:cedar-inlet:art:bakeWarehouse` |
| Printed labels, book covers, clock dial and woven rug | `./gradlew :samples:3d:cedar-inlet:art:bakePrintedFittings` |
| Fallen cedar | `./gradlew :samples:3d:cedar-inlet:art:exportDriftwood` |
| Conifer geometry and the forest below it | `./gradlew :samples:3d:cedar-inlet:art:bakeForest` |
| Foliage atlas only | `./gradlew :samples:3d:cedar-inlet:art:bakeFirImpostors` |
| Compare the three generated foliage images with the shipped pixels without writing files | `./gradlew :samples:3d:cedar-inlet:art:verifyFirImpostors` |
| [Window reflections](../README.md) of surrounding trees and mountain skyline | `./gradlew :samples:3d:cedar-inlet:art:bakeWindowViews` |
| Rock geometry and dependent planting data | `./gradlew :samples:3d:cedar-inlet:art:bakeMeadowGrass` |
| Landing or north shore terrain shape and topology | `./gradlew :samples:3d:cedar-inlet:art:bakeShoreChart` |
| Geology colours or terrain, bark and rock material maps | `./gradlew :samples:3d:cedar-inlet:art:bakeShoreMaterials` |
| Forest floor, including its displacement | `./gradlew :samples:3d:cedar-inlet:art:bakeForestFloor` |

The [warehouse](models/warehouse/warehouse.blend) links the furnished
[cabin](models/cabin/cabin.blend) collections. Edit them in the cabin file.
The warehouse's embedded `Bake freight house` script exports both interiors
to `assets/structures/warehouse.glb` for lighting and collision. The cabin shell
is part of `assets/prototypes.glb`. The porch light task combines the shell
with the cladding and jambs from `warehouse.glb`. It traces the distance to the
first static surface around the lantern and packs four directions per pixel of
`assets/structures/porch-depth.png`. The shader handles the soft shadow of the
mounting shelf separately because it sits so close to the glass.
Run `bakeModels` when changing both shell and interiors. See the
[sample guide](../README.md) for placement, surface codes and material bakes.
The [driftwood](models/driftwood/driftwood.blend) file contains its own
`Export windfall` script.

## Edit a mesh

[export.blend](export.blend) shares its `glTF` text block with the warehouse
and driftwood exporters. Its `Export Cedar Inlet` text block reads the model objects directly, including hidden detail levels. Work
in Blender's Z-up coordinates. Apply geometry modifiers before saving.
Preserve the object properties `cedar_model`, `cedar_format` and `cedar_level`.
Level zero is the close view.

- Fixed meshes are indexed in `assets/prototypes.glb`. Keep the `UVMap`,
  `Shading`, `Rest face`, `Surface` and `Tint` attributes. Birds also use the
  `Perched` shape key and `Feather part` attribute.
- The paddler uses the `Upper arm`, `Forearm` and `Hand` vertex groups and
  exports to `assets/canoe/paddler.glb`.
- Preserve the bear and wolf topology, `Gait index`, and the 24 walk and 24
  idle shape keys with their matching normal attributes. These drive
  `assets/wildlife/shore-mammals.glb` and `assets/wildlife/mammal-gaits.png`.
- The `bakeShoreStones` task trims the rock meshes in Blender and exports
  all three levels of detail directly to `assets/terrain/shore-stones.glb`.
- Keep the rock UVs aligned with the colour and normal scans. The source
  occlusion and roughness atlas starts with the second rock. The material
  baker corrects that order before packing `terrain/shore-materials.jpg`.
- The forest floor covers 2.38 metres per repeat. `bakeForestFloor` uses
  one seeded layout of fallen shoots, loose needles and twigs for the
  colour, normal, roughness, occlusion and height charts. The wrapped
  borders scale with each chart. Run `bakeForest` if the fir shoot changes
  so the crowns and the ground use the same photograph.

The sample still builds terrain, fits vegetation to the ground, places
instances and simulates movement, water and clouds at runtime.
