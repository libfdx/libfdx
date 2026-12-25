# Multi-view impostors

Add `graphics_impostors` to use the atlas layout and transition logic previously
included in G3D. Existing imports under `io.github.libfdx.graphics.g3d.impostor`
stay the same. The extension needs only the Java standard library.

## Baking the atlas

Share one [ImpostorAtlas](src/main/java/io/github/libfdx/graphics/g3d/impostor/ImpostorAtlas.java)
layout between asset generation and runtime. Use
[ImpostorBaker](../../../tools/impostor/src/main/java/io/github/libfdx/tools/impostor/ImpostorBaker.java)
from the build-time `tools_impostor` artifact to generate paired colour/coverage
and normal/depth tiles for each model. The baker includes the extension as an
API dependency. Regenerate the tiles when the model or layout changes. Camera
movement, instance placement and lighting changes can reuse the same tiles.

## Switching representations

Evaluate [ImpostorTransition](src/main/java/io/github/libfdx/graphics/g3d/impostor/ImpostorTransition.java)
independently for each eye. Its visibility tests can admit both the mesh and the
impostor during a transition. Use the matching WGSL weight to fade between
them. The application supplies the geometry, material, texture bindings and
fade technique.

Provide upper bounds on camera travel and zoom between visibility updates.
For selection every frame, use zero travel and a zoom ratio of one.
