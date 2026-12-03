# Cedar Inlet

Paddle a five-metre canoe from the cabin dock to the forested point or out to the mountain shore. Shallow water, rocks, driftwood and the dock limit where the hull can pass.

[Play Cedar Inlet in your browser](https://libfdx.github.io/samples/3d/cedar-inlet/).

| Control | Action |
| --- | --- |
| W / S or Up / Down | Paddle forward or back. Release to coast. |
| A / D or Left / Right | Steer, including a pivot from rest. |
| Shift | Paddle faster while moving forward. |
| C | Cycle through the chase camera, the bow view and orbit. |
| V | Cycle through Current (original), Screen-space displacement, Material parallax and Silhouette POM (pebble bank). |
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

Under **Graphics → Surface relief**, select **Inspect dock wood** for a walking-height view along the boards or **Inspect pebble bank** for the adjoining shore. Both enter fly mode and preserve the selected mode. Press **V** to compare from the same angle. A fresh install starts with Screen-space displacement and returning players keep their saved choice.

**Silhouette POM (pebble bank)** is a local trial on the gravel next to the dock. **Inspect pebble bank** places the camera low enough to see the stones in profile. Move sideways to see the gaps open and close. The renderer traces the scanned pebble heights within the shoreline triangles and writes the visible stone's depth for each pixel. Grass, rocks and water can show through the gaps. The trial fades with distance and uses Screen-space displacement elsewhere. Its shader pipeline is prepared on first selection.

Surface relief uses shared height maps for island and basin ground, tree bark, dock boards and the cabin's exterior timber. Screen-space displacement reconstructs the visible surface separately for the main camera and lake reflection. Material parallax traces the height map while shading each material. On the pebble bank, both use the height of each stone to resolve overlapping scans, shade its faces and cast short shadows into gaps as the sun changes direction.

On the dock and gangway, sunlight catches the ridges between the splits in the wood. Individual boards have softened edges and paired recessed fasteners. The porch, steps, walls and shakes use the same grain lighting. Exposed piling and log ends use a scan of sawn end grain. The close-up relief fades with projected size. **Current (original)** restores the original materials. To rebuild the relief atlas from its pinned scans, run `./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeSurfaceHeights`.

```shell
./gradlew :samples:3d:cedar-inlet:platform:desktop:libfdx_desktop_jvm_gl_run
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgl_run
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgpu_run
```

Choose **Settings** in the menu or press **G** to see the output and 3D scene dimensions in pixels. **Native** renders one scene pixel per framebuffer pixel, including on high-DPI displays. **75%** and **50%** scale each scene dimension while keeping the interface at the output resolution. **Full** keeps the primary scene, foliage and wave highlights at the selected resolution. It renders the wider lake reflection at 75% per dimension and the underwater fish at half resolution. The lake reprojects reflections from their capture position while the waves animate every frame. Reflections normally refresh at 30 Hz. When clouds or distant scenery need a fresh capture, a small camera movement can reuse the reflection for up to 52 ms. Larger movements and changes in the field of view refresh it immediately. **Balanced** reduces reflection resolution further and adjusts reflection and foliage detail under load. **Performance** reduces foliage detail and reflection resolution further and skips bloom. Native and Full are the defaults. Changes apply immediately and are saved locally.

Open **Settings → Scene debug** to switch individual parts of the running scene on or off. The panel shows average FPS and milliseconds per frame over the last second. Changing a switch starts a fresh measurement. Land animals, birds and insects, and fish have separate switches. Hiding a scene object also removes it from reflections and shadow maps. Turning off the lake skips its mirror, lakebed, wake and underwater passes. Enabled fish remain visible in 3D so you can inspect the school directly. With only **Lake reflections** off, the water still reflects the sky. **Sky** controls the visible sky and cloud pass. Materials keep their baked ambient lighting where supported. Navigation and collision stay active so you can repeat the same paddling route. Choices are saved per device and shared between web renderers on the same origin. **Enable all** restores the scene switches while keeping your resolution and quality.

On the web, **Use WebGPU** and **Use WebGL** relaunch the scene with that renderer. A direct link can select WebGPU with `?graphics=webgpu`. Browsers without a working WebGPU device fall back to WebGL. Both renderers respect the same saved graphics settings and reuse validated shader artifacts across visits when browser storage is available.

Near the pier, rocks or driftwood, the paddler checks the grip, shaft and blade against the surrounding surfaces, lifts the blade and draws it forward as space closes. The stroke resumes as the canoe clears the obstruction.

The 18 km mountain basin uses metre-scale measured elevation and aerial imagery from the Swiftcurrent Lake basin in Montana. The forested point uses 10–23 m conifers. On the outer slopes, the registered aerial image guides the conifer stands around scree and bare rock. Slope, elevation and shelter affect their density and height. The desktop task `bakeBasinCover` rebuilds the forest coverage from the bundled orthoimage. Each tree keeps its root, height and orientation. Nearby stands use instanced branch geometry. While paddling, the cabin, dock, nearby ground, rocks and branches render from the current camera position in both the main view and its reflection. Distant scenery can reuse a previous view. As the crowns shrink on screen, a transition anchored to each tree blends to relightable views baked from the same mesh. Sudden zoom or resolution changes spread that blend over several frames. The shader interpolates azimuth and elevation for the camera, reflection and sun. An offline comparison against a 7 m elevation grid identifies dry ridges that need more triangles. Shared edges join them to the surrounding terrain. A separate slope and curvature map lights gullies and cliff faces at a distance. Smoke rises from the chimney through a volume that can be viewed from either bank. The lake reflects the scene from a mirrored camera and reveals the bed through shallow water.

The banks blend scanned cobbles, gravel, forest litter and cliff faces at metre scale. Each scan carries its own normal, roughness and occlusion. Exposed wood fibres scatter light on the dry dock, porch and roof shakes. Moisture darkens the pilings and stones at the waterline. Varnish gives the canoe and paddle a separate highlight. Wind drives crossing wave trains throughout the lake, even with the canoe moored. The headland reduces wave height at the landing. On open water, longer crests lift the surface and steeper faces occasionally break in gusts. The water mesh resolves nearby and middle-distance swells, and the reflection retains finer waves until they fall below a pixel. The moving hull displaces water in a local depth-aware simulation. Its wake curves with the canoe, travels outward after the canoe stops and reflects from the banks. Damped samples at the bow, stern, port and starboard lift and tilt the canoe and bow camera as crests pass. The bow throws spray as it cuts through the surface. The outboard paddle enters, pulls and lifts clear, leaving a spreading ripple and a patch of bubbles at each stroke. Spray inherits the motion of the bow or blade. Droplets that land add foam to the wake, which dissipates in lake coordinates. Rising waves leave foam and spray along the banks and rocks. A seated, skinned paddler grips the T-handle and shaft through the stroke. The local sun shadow follows the same pose as the visible paddler and its reflection. The shoreline uses libFDX’s shared GGX and split-sum PBR lighting with a diffuse irradiance map and a roughness-filtered HDR reflection map for each sky. Devices without filtered HDR probe support sample the sky panorama. A fixed sun shadow covers the entire mountain basin. Two finer shadows follow the canoe and blend into that map. Moving casters update separately from the terrain and trees. The lake-bed surveys follow the viewpoint. The water samples the reflected scene and traces the transmitted ray against two depth maps of the submerged terrain. The renderer selects the highest supported post-processing preset and applies filmic tone mapping before presentation. The HIGH preset uses floating-point scene color for highlights and bloom. [Terrain and material credits](assets/TERRAIN-CREDITS.txt)

Rocks and shoreline vegetation blend between detail levels as their projected size changes. Six scanned boulder shapes retain the original surface coordinates across detail levels. Each fallen log and cobble cluster switches between two meshes when its largest vertex displacement projects to about one pixel. The main view and the water reflection choose their levels independently. Close rocks use a 4K colour map. Afternoon sun lights the landing through an opening in a low, moving cloud bank. Morning light passes through taller cumulus. Both cloud volumes cast shadows over the lake and terrain. The `bakeCloudVolume` desktop task bakes density, turbulent detail, solar transmittance and empty-space distances. The direct and reflected views each trace the moving 3D density from their own camera. The sky, water and terrain share the result at the appropriate depth, so a bank can cross a shoreline or partly hide a peak. Each view caches the complete ray at up to one third of scene resolution and samples shorter paths on a coarser grid. A separate lower-resolution environment supplies indirect light. Mist density follows the basin elevations and upwind shelter. Two pockets of dense evaporation fog flank the landing. Elsewhere the open water stays clear of these low banks until the sheltered distant shores. Wind moves strands within each bank. Around the cabin, shafts form where sunlight passes through gaps between trees. The renderer samples the actual shadow maps into a volume aligned with the sun and integrates the illuminated air along each camera ray. Distant haze and water mist use separate density fields. The overhead survey records sunlight reflected by terrain, wood and foliage. A height-sliced volume caches this diffuse light and local sky visibility, with separate responses for upward- and downward-facing surfaces. **Lake mist**, **Light shafts** and **Indirect bounce light** have separate controls in Scene debug.

Grass grows on suitable soil across the starting island, the wooded point and the mountain basin. It thins at the waterline, on steep slopes and near the alpine treeline. The meadow stands use curved, folded blade meshes rooted on the visible terrain. As their size on screen decreases, simpler meshes retain groups of raised sprays at the same roots. The nearby sedges and ferns grow among them. Nearby ground cover streams outward from the camera in small batches. The regional grass catalogue stores the supporting terrain planes so a camera turn can show the same rooted models without surveying the mountains again. Terrain, buildings, the canoe and wildlife also use fewer triangles as their projected detail shrinks. The mountain tiles retain their shared borders and support the planted stands at both detail levels.

Two resident brown bears forage on the banks. Grey wolves travel in packs, avoid bears and react to an approaching canoe. Thirst, fatigue, terrain and neighbours influence their movement. When a path is blocked, the animal checks nearby routes, turns and eases into its next stride.

Barn swallows, belted kingfishers and black-capped chickadees bank and glide over the inlet. They flare to land on exposed fir branches, the cabin ridge, dock posts and dry shoreline rocks. Each bird folds its wings while resting and can depart early when a canoe approaches a low perch. Three mesh detail levels preserve its wing and tail shape as it recedes. Birds cast local sun shadows and appear in the lake reflection.

Trout school below the surface, steer around shoals and scatter near the hull. As the canoe travels, distant schools fade out before a new school appears. Underwater swimmers are refracted through the waves. Butterflies visit low vegetation and mosquitoes swarm at wet margins. Each group moves in world space.

The inlet has slender, broad, open-crowned and wind-pruned conifers. Their branching patterns, crown heights and needle colours vary. Travelling gusts bend grass from its roots and flex trunks, boughs and shoots by different amounts. Birds resting on swaying branches follow their perch. The wind motion fades with distance.

The desktop foliage task assembles conifer boughs from scanned shoots and packs them with sedge sprays and fern fronds. It captures the colour, normals and depth of each crown from eight directions at five elevations. On distant slopes each tree uses three triangles. As a crown becomes smaller than a few pixels, its shade blends into the terrain. Run the task after editing the conifer geometry or source foliage.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeFirImpostors

The mountain faces keep the same world-space rock strata down to walking distance. Fine mineral fractures resolve as they fill more pixels. The aerial survey locates vegetation and snow. On the western ridge, offset survey vertices form a broken crest, a saddle and three descending rock buttresses. These follow the terrain detail levels, shadows, reflections and ground queries.

Scanned boulders and smaller downhill fragments occupy permanent sites on the basin slopes. All three mesh resolutions end at the same contact plane. The shore stone bake trims the buried scan geometry before the meshes ship. The basin bake fits each rock to the uppermost terrain across its footprint and tries a smaller fragment on narrow ledges. Shoreline props and loose pebbles use the same terrain survey at placement time. The fixed boulders beside the landing retain their authored size and position along the bank. Their bases are fitted against the actual scan triangles. Terrain detail levels preserve the faces supporting rocks and vegetation. The meadow stands keep the same rooted blade groups across five mesh resolutions. Rebuild the rock material after changing the cliff artwork. After changing ridge geometry, basin planting or source imagery, run the meadow bake. It rebuilds the canopy first and plants grass around the rocks and tree trunks.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeHeadwall
    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeShoreStones
    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeBasinCover
    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeMeadowGrass

The web builds include pretranslated shoreline shader stages and their binding layout. After changing a shoreline shader or its generated constants, rebuild the stage pack. A source mismatch falls back to runtime compilation. On WebGL devices with parallel driver compilation, the scene opens while material parallax finishes linking. A saved parallax preference uses screen-space displacement during that interval. The game shows the preparation status and applies parallax automatically when ready.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeShoreShaders

To rebake the lake’s tileable wind-ripple slope and variance texture, run the desktop asset task.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeWindRipples

To rebake the cloud density and light transport after changing the cloud shapes or either sun direction, run the desktop asset task.

    ./gradlew :samples:3d:cedar-inlet:platform:desktop:bakeCloudVolume
