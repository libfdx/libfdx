# Cedar Inlet

Paddle a five-metre canoe from the cabin dock to the forested point or out to the mountain shore. Shallow water, rocks, driftwood and the dock limit where the hull can pass.

[Play Cedar Inlet in your browser](https://libfdx.github.io/samples/3d/cedar-inlet/).

| Control | Action |
| --- | --- |
| W / S or Up / Down | Paddle forward or back. Release to coast. |
| A / D or Left / Right | Steer, including a pivot from rest. |
| Shift | Paddle faster while moving forward. |
| C | Cycle through the chase camera, the bow view and orbit. |
| F | Detach the camera or return to the previous view. In flight, left-drag to look, use W/A/S/D to fly, E/Q to rise or descend, Shift to fly faster, and the wheel to adjust speed. |
| Left-drag / mouse wheel | Look around and zoom. In chase view the camera orbits the moving canoe. In bow view the wheel changes the field of view. |
| R | Return the canoe and camera to the dock. |
| T / L | Switch afternoon and morning light / trigger distant lightning. |
| Space / H | Pause or resume the simulation / toggle the controls hint. |
| Escape | Open the main menu, return from Settings, or resume play. |

The lake, dock and shoreline appear behind the centered loading menu as their geometry arrives. Play and Settings appear once the scene is ready. Choose **Play**, then press a movement key to take the helm. The FPS counter beside the top-right menu button shows the average over the last second. Both stay visible when the controls hint is hidden. The simulation continues behind the menu. On a touchscreen, drag forward or back to paddle and sideways to steer. The View and Dock buttons switch cameras and return to the landing.

## Sample layout

`CedarInletApplication` connects the scene systems. The core packages group canoe physics and animation in `boating`, terrain and vegetation in `world`, animals in `wildlife`, atmosphere in `sky`, render passes in `render`, and graphics settings and the scene debug panel in `ui`. Runtime art is grouped by subject under `assets/`, with shader sources in `assets/shaders/`. The offline asset bakers live in the desktop module's `art` package.

## Run from the libFDX checkout

```shell
./gradlew :samples:3d:cedar-inlet:platform:desktop:libfdx_desktop_jvm_gl_run
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgl_run
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgpu_run
```

Choose **Settings** in the menu or press **G** to see the output and 3D scene dimensions in pixels. **Native** renders one scene pixel per framebuffer pixel, including on high-DPI displays. **75%** and **50%** scale each scene dimension while keeping the interface at the output resolution. **Full** uses full-resolution water reflections and underwater rendering, full foliage detail and filmic lighting without an edge-softening pass. **Balanced** reduces reflection and underwater resolution and adjusts reflection detail under load. **Performance** reduces foliage detail and reflection resolution further and skips bloom. Native and Full are the defaults. Changes apply immediately and are saved locally.

Open **Settings → Scene debug** to switch individual parts of the running scene on or off. The panel shows average FPS and milliseconds per frame over the last second. Changing a switch starts a fresh measurement. Land animals, birds and insects, and fish have separate switches. Hiding a scene object also removes it from reflections and shadow maps. Turning off the lake skips its mirror, lakebed, wake and underwater passes. Enabled fish remain visible in 3D so you can inspect the school directly. With only **Lake reflections** off, the water still reflects the sky. **Sky** controls the visible sky and cloud pass. Materials keep their baked ambient lighting where supported. Navigation and collision stay active so you can repeat the same paddling route. Choices are saved per device and shared between web renderers on the same origin. **Enable all** restores the scene switches while keeping your resolution and quality.

On the web, **Use WebGPU** and **Use WebGL** relaunch the scene with that renderer. A direct link can select WebGPU with `?graphics=webgpu`. Browsers without a working WebGPU device fall back to WebGL. Both renderers respect the same saved graphics settings and reuse validated shader artifacts across visits when browser storage is available.

Near the pier, rocks or driftwood, the paddler checks the grip, shaft and blade against the surrounding surfaces, lifts the blade and draws it forward as space closes. The stroke resumes as the canoe clears the obstruction.

The 18 km mountain basin uses metre-scale measured elevation and aerial imagery from the Swiftcurrent Lake basin in Montana. The forested point uses 10–23 m conifers. On the outer slopes, the registered aerial image guides the conifer stands around scree and bare rock. Slope, elevation and shelter affect their density and height. The desktop task `bakeBasinCover` rebuilds the forest coverage from the bundled orthoimage. Each tree keeps its root, height and orientation. Nearby stands use instanced branch geometry. While paddling, the cabin, dock, nearby ground, rocks and branches render from the current camera position in both the main view and its reflection. Distant scenery can reuse a previous view. As the crowns shrink on screen, a transition anchored to each tree blends to relightable views baked from the same mesh. Sudden zoom or resolution changes spread that blend over several frames. The shader interpolates azimuth and elevation for the camera, reflection and sun. An offline comparison against a 7 m elevation grid identifies dry ridges that need more triangles. Shared edges join them to the surrounding terrain. A separate slope and curvature map lights gullies and cliff faces at a distance. Smoke rises from the chimney through a volume that can be viewed from either bank. The lake reflects the scene from a mirrored camera and reveals the bed through shallow water.

The banks blend scanned cobbles, gravel, forest litter and cliff faces at metre scale. Each scan carries its own normal, roughness and occlusion. A dielectric coat catches light on wet stone and varnished wood. The sheltered landing attenuates wind waves. Swell builds gradually as the canoe leaves the cove, while hull and paddle wakes remain visible beside the dock. Directional surface ripples change with gusts. The moving hull displaces water in a local depth-aware simulation. Its wake curves with the canoe, travels outward after the canoe stops and reflects from the banks. Damped samples at the bow, stern, port and starboard lift and tilt the canoe and bow camera as crests pass. The bow throws spray as it cuts through the surface. The outboard paddle enters, pulls and lifts clear, leaving a spreading ripple and a patch of bubbles at each stroke. Spray inherits the motion of the bow or blade. Droplets that land add foam to the wake, which dissipates in lake coordinates. Rising waves leave foam and spray along the banks and rocks. A seated, skinned paddler grips the T-handle and shaft through the stroke. The local sun shadow follows the same pose as the visible paddler and its reflection. The shoreline uses libFDX’s shared GGX and split-sum PBR lighting with a diffuse irradiance map and a roughness-filtered HDR reflection map for each sky. Devices without filtered HDR probe support sample the sky panorama. A fixed sun shadow covers the entire mountain basin. Two finer shadows follow the canoe and blend into that map. Moving casters update separately from the terrain and trees. The lake-bed surveys follow the viewpoint. The water samples the reflected scene and traces the transmitted ray against two depth maps of the submerged terrain. The renderer selects the highest supported post-processing preset and applies filmic tone mapping before presentation. The HIGH preset uses floating-point scene color for highlights and bloom. [Terrain and material credits](assets/TERRAIN-CREDITS.txt)

Rocks and shoreline vegetation blend between detail levels as their projected size changes. Six scanned boulder shapes retain the original surface coordinates across detail levels. Close rocks use a 4K colour map. Afternoon sun lights the landing through an opening in a low, moving cloud bank. Morning light passes through taller cumulus. Both cloud volumes cast shadows over the lake and terrain. The `bakeCloudVolume` desktop task bakes density, turbulent detail, solar transmittance and empty-space distances. The direct and reflected views integrate rays from their own camera through the moving volume. A separate lower-resolution environment supplies indirect light. Mist density follows the basin elevations and upwind shelter. Two pockets of dense evaporation fog flank the landing. Elsewhere the open water stays clear of these low banks until the sheltered distant shores. Wind moves strands within each bank. Around the cabin, shafts form where sunlight passes through gaps between trees. The renderer samples the actual shadow maps into a volume aligned with the sun and integrates the illuminated air along each camera ray. Distant haze and water mist use separate density fields. The overhead survey records sunlight reflected by terrain, wood and foliage. A height-sliced volume caches this diffuse light and local sky visibility, with separate responses for upward- and downward-facing surfaces. **Lake mist**, **Light shafts** and **Indirect bounce light** have separate controls in Scene debug.

Two resident brown bears forage on the banks. Grey wolves travel in packs, avoid bears and react to an approaching canoe. Thirst, fatigue, terrain and neighbours influence their movement. When a path is blocked, the animal checks nearby routes, turns and eases into its next stride.

Trout school below the surface, steer around shoals and scatter near the hull. As the canoe travels, distant schools fade out before a new school appears. Swallows flock over the inlet. Butterflies visit low vegetation and mosquitoes swarm at wet margins. Each group moves in world space. Underwater swimmers are refracted through the waves, and airborne animals participate in the reflection and local sun shadow.

The desktop foliage task assembles conifer boughs from scanned shoots, packs the grass blades and fern fronds with the bough, and renders distant colour, normal and depth views of the same conifers. Run it after editing the conifer geometry or source foliage.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeFirImpostors

To rebake the lake’s tileable wind-ripple slope and variance texture, run the desktop asset task.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeWindRipples

To rebake the cloud density and light transport after changing the cloud shapes or either sun direction, run the desktop asset task.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeCloudVolume
